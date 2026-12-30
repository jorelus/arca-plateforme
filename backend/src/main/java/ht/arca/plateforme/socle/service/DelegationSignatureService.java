package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DelegationSignatureDepot;
import ht.arca.plateforme.socle.depot.PermissionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.DelegationSignature;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Permission;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Délégation de signature du DG au DGA (Orelus, 29 déc. 2026 : « on suit le décret du 17 mai 2005 »). Aucun texte ne donne de
 * pouvoirs au DGA : il ne décide rien en son nom. Le DG peut seulement lui faire signer, pendant une absence, des affaires
 * courantes (art. 167). La délégation est écrite, avec son objet et sa durée (art. 169), personnelle et retirable à tout
 * moment (art. 169.1), publiée au Journal officiel (art. 169.2) ; le DG signe toujours lui-même quand il veut (art. 168).
 *
 * <p>{@link DroitsService} applique ces délégations aux droits du DGA.
 */
@Service
public class DelegationSignatureService {

    private static final String LIEN = "/delegation-signature";
    private static final int HISTORIQUE_MAX = 50;
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DelegationSignatureDepot delegations;
    private final PermissionDepot permissions;
    private final AttributionRoleDepot attributions;
    private final UtilisateurDepot utilisateurs;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public DelegationSignatureService(DelegationSignatureDepot delegations, PermissionDepot permissions,
                                      AttributionRoleDepot attributions, UtilisateurDepot utilisateurs, DroitsService droits,
                                      NotificationService notifications, JournalAudit audit, Clock horloge) {
        this.delegations = delegations;
        this.permissions = permissions;
        this.attributions = attributions;
        this.utilisateurs = utilisateurs;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** {@code objets} : codes des affaires courantes ; {@code precisions} facultatives, le reste obligatoire. */
    public record Saisie(Long beneficiaireId, Set<String> objets, LocalDate du, LocalDate au, String absence,
                         String publication, String precisions) {
    }

    /** {@code enVigueur} faux : retirée, échue ou pas encore commencée. */
    public record DelegationVue(Long id, String objet, String beneficiaire, LocalDate du, LocalDate au, String absence,
                                String publication, String precisions, boolean enVigueur, String accordeePar,
                                Instant accordeeLe, String retireePar, Instant retireeLe) {
    }

    /** {@code delegation} vide : le DG signe seul. */
    public record ObjetVue(String code, String nom, DelegationVue delegation) {
    }

    public record Personne(Long id, String nom) {
    }

    /** {@code dga} : qui a le rôle aujourd'hui ; {@code historique} : délégations retirées ou échues. */
    public record Vue(List<Personne> dga, boolean peutDeleguer, List<ObjetVue> objets, List<DelegationVue> historique) {
    }

    /** Affaires courantes que le DG peut faire signer, avec la délégation ouverte de chacune. */
    @Transactional(readOnly = true)
    public Vue consulter() {
        LocalDate jour = droits.aujourdhui();
        List<DelegationSignature> toutes = delegations.historique();
        List<Long> dga = attributions.titulairesActifs(Permissions.ROLE_DGA, jour);
        Map<Long, String> noms = utilisateurs.findAllById(Stream.concat(dga.stream(), toutes.stream()
                        .flatMap(s -> Stream.of(s.getAccordeePar(), s.getRetireePar(), s.getBeneficiaireId())))
                .filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Utilisateur::getNomComplet));
        List<ObjetVue> objets = permissions.findBySignatureDelegueeNotNullOrderBySignatureDeleguee().stream()
                .map(p -> new ObjetVue(p.getCode(), p.getSignatureDeleguee(), toutes.stream()
                        .filter(s -> s.getPermission().getId().equals(p.getId()) && s.ouverte(jour)).findFirst()
                        .map(s -> vue(s, jour, noms)).orElse(null)))
                .toList();
        return new Vue(dga.stream().map(i -> new Personne(i, noms.get(i))).sorted(Comparator.comparing(Personne::nom)).toList(),
                peutDeleguer(CloisonnementService.utilisateurCourant()), objets,
                toutes.stream().filter(s -> !s.ouverte(jour)).limit(HISTORIQUE_MAX).map(s -> vue(s, jour, noms)).toList());
    }

    /** Le DG délègue sa signature pour une ou plusieurs affaires courantes, pendant une même absence. */
    @Transactional
    public void deleguer(Saisie s) {
        UtilisateurConnecte moi = exigerDg();
        LocalDate jour = droits.aujourdhui();
        if (s.du() == null || s.au() == null || s.du().isBefore(jour) || s.au().isBefore(s.du())) {
            throw new ErreurMetier("PERIODE_INVALIDE",
                    "Indiquez le premier et le dernier jour de la délégation, à partir d'aujourd'hui (décret, art. 169).");
        }
        if (s.beneficiaireId() == null
                || !attributions.titulairesActifs(Permissions.ROLE_DGA, jour).contains(s.beneficiaireId())) {
            throw new ErreurMetier("BENEFICIAIRE_INVALIDE", "La signature se délègue à une personne qui a le rôle de DGA.");
        }
        String absence = obligatoire(s.absence(), "ABSENCE_OBLIGATOIRE",
                "Indiquez votre absence ou empêchement : la signature ne se délègue que dans ce cas (décret, art. 167).");
        String publication = obligatoire(s.publication(), "PUBLICATION_OBLIGATOIRE",
                "Indiquez le numéro et la date du Journal officiel : la délégation doit y être publiée (décret, art. 169.2).");
        String precisions = s.precisions() == null || s.precisions().isBlank() ? null : s.precisions().trim();
        if (precisions != null && precisions.length() > 500) {
            throw new ErreurMetier("TEXTE_TROP_LONG", "Écrivez les précisions en 500 caractères au plus.");
        }
        Set<String> codes = s.objets() == null ? Set.of() : new HashSet<>(s.objets());
        List<Permission> choisis = codes.isEmpty() ? List.of() : permissions.verrouillerDelegables(codes);
        if (choisis.isEmpty() || choisis.size() != codes.size()) {
            throw new ErreurMetier("OBJET_INVALIDE", "Choisissez au moins une affaire courante de la liste.");
        }
        List<DelegationSignature> ouvertes = delegations.historique().stream().filter(d -> d.ouverte(jour)).toList();
        for (Permission p : choisis) {
            if (ouvertes.stream().anyMatch(d -> d.getPermission().getId().equals(p.getId()))) {
                throw new ErreurMetier("DEJA_DELEGUEE", "« " + p.getSignatureDeleguee()
                        + " » a déjà une délégation : retirez-la d'abord pour en changer.");
            }
        }
        String periode = "du " + s.du().format(JOUR) + " au " + s.au().format(JOUR);
        for (Permission p : choisis) {
            DelegationSignature d = delegations.save(new DelegationSignature(p, s.beneficiaireId(), s.du(), s.au(), absence,
                    publication, precisions, moi.id(), horloge.instant()));
            tracer(d, ActionAudit.CREATION, "Le DG délègue sa signature au DGA : " + p.getSignatureDeleguee() + ", " + periode
                    + ". Absence : " + absence + ". Journal officiel : " + publication);
        }
        notifications.notifier(s.beneficiaireId(), Module.SOCLE, "SIGNATURE_DELEGUEE", "Le DG vous délègue sa signature",
                choisis.stream().map(Permission::getSignatureDeleguee).sorted().collect(Collectors.joining(", ")) + ", " + periode
                        + "." + (precisions == null ? "" : " Précisions : " + precisions), LIEN);
    }

    /** Le DG retire la délégation : le DGA ne signe plus aussitôt ; ce qu'il a déjà signé reste valable. */
    @Transactional
    public void retirer(Long id) {
        UtilisateurConnecte moi = exigerDg();
        DelegationSignature d = delegations.findById(id)
                .orElseThrow(() -> ErreurMetier.introuvable("Délégation introuvable."));
        permissions.verrouillerDelegables(List.of(d.getPermission().getCode()));
        if (!d.ouverte(droits.aujourdhui())) {
            throw new ErreurMetier("DELEGATION_FERMEE", "Cette délégation est déjà terminée.");
        }
        d.retirer(moi.id(), horloge.instant());
        String nom = d.getPermission().getSignatureDeleguee();
        tracer(d, ActionAudit.ANNULATION, "Le DG retire sa délégation de signature : " + nom);
        notifications.notifier(d.getBeneficiaireId(), Module.SOCLE, "SIGNATURE_RETIREE", "Délégation de signature retirée par le DG",
                nom + " : le DG signe seul de nouveau. Ce que vous avez déjà signé reste valable.", LIEN);
    }

    /** Seul un DG délègue sa signature, jamais quelqu'un qui a aussi le rôle DGA : il se la donnerait à lui-même. */
    private static boolean peutDeleguer(UtilisateurConnecte moi) {
        return moi != null && moi.aPermission(Permissions.SIGNATURE_DELEGUER)
                && aLeRole(moi, Permissions.ROLE_DIRECTION_GENERALE) && !aLeRole(moi, Permissions.ROLE_DGA);
    }

    private static UtilisateurConnecte exigerDg() {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (!peutDeleguer(moi)) {
            throw ErreurMetier.interdit("Seul le DG délègue sa signature ou la retire.");
        }
        return moi;
    }

    private static boolean aLeRole(UtilisateurConnecte moi, String role) {
        return moi.attributions().stream().anyMatch(p -> role.equals(p.roleCode()));
    }

    private static String obligatoire(String saisi, String code, String message) {
        if (saisi == null || saisi.isBlank()) {
            throw new ErreurMetier(code, message);
        }
        if (saisi.trim().length() > 200) {
            throw new ErreurMetier("TEXTE_TROP_LONG", "Écrivez l'absence et la publication en 200 caractères au plus.");
        }
        return saisi.trim();
    }

    private void tracer(DelegationSignature d, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, action, resume).entite("delegation_signature", d.getId()).construire());
    }

    private static DelegationVue vue(DelegationSignature d, LocalDate jour, Map<Long, String> noms) {
        return new DelegationVue(d.getId(), d.getPermission().getSignatureDeleguee(), noms.get(d.getBeneficiaireId()),
                d.getDateDebut(), d.getDateFin(), d.getAbsence(), d.getPublication(), d.getPrecisions(),
                d.ouverte(jour) && !d.getDateDebut().isAfter(jour), noms.get(d.getAccordeePar()), d.getAccordeeLe(),
                noms.get(d.getRetireePar()), d.getRetireeLe());
    }
}
