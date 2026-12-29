package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.AutorisationDgaDepot;
import ht.arca.plateforme.socle.depot.PermissionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.AutorisationDga;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Permission;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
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
 * Pouvoirs du DGA (Orelus, 29 déc. 2026) : il ne décide que ce que le DG l'autorise à décider, par type de décision, à
 * partir d'une date, avec ou sans date de fin, et le DG retire l'autorisation quand il veut. Décret du 17 mai 2005 portant
 * organisation de l'administration centrale de l'État, art. 162 à 165 : la délégation est expresse, dit son objet et ses
 * limites, dure tant qu'elle n'est pas rapportée et vise la fonction ; le délégataire agit en son nom, sous le contrôle du
 * DG, qui peut donc toujours décider lui-même et revenir sur une décision du DGA.
 *
 * <p>{@link DroitsService} applique ces autorisations aux droits du DGA.
 */
@Service
public class AutorisationDgaService {

    private static final String LIEN = "/pouvoirs-dga";
    private static final int HISTORIQUE_MAX = 50;
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final AutorisationDgaDepot autorisations;
    private final PermissionDepot permissions;
    private final AttributionRoleDepot attributions;
    private final UtilisateurDepot utilisateurs;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public AutorisationDgaService(AutorisationDgaDepot autorisations, PermissionDepot permissions,
                                  AttributionRoleDepot attributions, UtilisateurDepot utilisateurs, DroitsService droits,
                                  NotificationService notifications, JournalAudit audit, Clock horloge) {
        this.autorisations = autorisations;
        this.permissions = permissions;
        this.attributions = attributions;
        this.utilisateurs = utilisateurs;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** {@code du} vide : dès aujourd'hui ; {@code au} vide : jusqu'au retrait. */
    public record Saisie(Set<String> pouvoirs, LocalDate du, LocalDate au, String limites) {
    }

    /** {@code enVigueur} faux : retirée, échue ou pas encore commencée. */
    public record AutorisationVue(Long id, String pouvoir, LocalDate du, LocalDate au, String limites, boolean enVigueur,
                                  String accordeePar, Instant accordeeLe, String retireePar, Instant retireeLe) {
    }

    /** {@code autorisation} vide : le DG décide seul. */
    public record PouvoirVue(String code, String nom, AutorisationVue autorisation) {
    }

    /** {@code dga} : qui a le rôle aujourd'hui ; {@code historique} : autorisations retirées ou échues. */
    public record Vue(List<String> dga, boolean peutAutoriser, List<PouvoirVue> pouvoirs, List<AutorisationVue> historique) {
    }

    /** Pouvoirs que le DG peut donner, avec l'autorisation ouverte de chacun. */
    @Transactional(readOnly = true)
    public Vue consulter() {
        LocalDate jour = droits.aujourdhui();
        List<AutorisationDga> toutes = autorisations.historique();
        List<Long> dga = attributions.titulairesActifs(Permissions.ROLE_DGA, jour);
        Map<Long, String> noms = utilisateurs.findAllById(Stream.concat(dga.stream(),
                        toutes.stream().flatMap(a -> Stream.of(a.getAccordeePar(), a.getRetireePar())))
                .filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Utilisateur::getNomComplet));
        List<PouvoirVue> pouvoirs = permissions.findByAutorisationDgNotNullOrderByAutorisationDg().stream()
                .map(p -> new PouvoirVue(p.getCode(), p.getAutorisationDg(), toutes.stream()
                        .filter(a -> a.getPermission().getId().equals(p.getId()) && a.ouverte(jour)).findFirst()
                        .map(a -> vue(a, jour, noms)).orElse(null)))
                .toList();
        return new Vue(dga.stream().map(noms::get).sorted().toList(), peutAutoriser(CloisonnementService.utilisateurCourant()),
                pouvoirs, toutes.stream().filter(a -> !a.ouverte(jour)).limit(HISTORIQUE_MAX).map(a -> vue(a, jour, noms)).toList());
    }

    /** Le DG autorise un ou plusieurs pouvoirs, sur la même période et avec les mêmes limites. */
    @Transactional
    public void autoriser(Saisie s) {
        UtilisateurConnecte moi = exigerDg();
        LocalDate jour = droits.aujourdhui();
        LocalDate du = s.du() == null ? jour : s.du();
        if (du.isBefore(jour)) {
            throw new ErreurMetier("PERIODE_INVALIDE", "L'autorisation commence au plus tôt aujourd'hui.");
        }
        if (s.au() != null && s.au().isBefore(du)) {
            throw new ErreurMetier("PERIODE_INVALIDE", "La date de fin vient après la date de début.");
        }
        // Art. 163.3 : l'instruction qui délègue des pouvoirs doit préciser ses limites.
        if (s.limites() == null || s.limites().isBlank()) {
            throw new ErreurMetier("LIMITES_OBLIGATOIRES",
                    "Écrivez les limites de l'autorisation (décret du 17 mai 2005, art. 163.3), ou « Aucune ».");
        }
        String limites = s.limites().trim();
        if (limites.length() > 500) {
            throw new ErreurMetier("LIMITES_TROP_LONGUES", "Écrivez les limites en 500 caractères au plus.");
        }
        Set<String> codes = s.pouvoirs() == null ? Set.of() : new HashSet<>(s.pouvoirs());
        List<Permission> choisis = codes.isEmpty() ? List.of() : permissions.verrouillerPouvoirs(codes);
        if (choisis.isEmpty() || choisis.size() != codes.size()) {
            throw new ErreurMetier("POUVOIRS_INVALIDES", "Choisissez au moins un pouvoir de la liste.");
        }
        List<AutorisationDga> ouvertes = autorisations.historique().stream().filter(a -> a.ouverte(jour)).toList();
        for (Permission p : choisis) {
            if (ouvertes.stream().anyMatch(a -> a.getPermission().getId().equals(p.getId()))) {
                throw new ErreurMetier("DEJA_AUTORISE", "« " + p.getAutorisationDg()
                        + " » est déjà autorisé : retirez d'abord cette autorisation pour en changer.");
            }
        }
        String periode = periode(du, s.au());
        for (Permission p : choisis) {
            AutorisationDga a = autorisations.save(new AutorisationDga(p, du, s.au(), limites, moi.id(), horloge.instant()));
            tracer(a, ActionAudit.CREATION, "Le DG autorise le DGA à décider : " + p.getAutorisationDg() + ", " + periode
                    + ". Limites : " + limites);
        }
        prevenirDga(moi, "DGA_AUTORISE", "Le DG vous autorise à décider",
                noms(choisis) + ", " + periode + ". Limites : " + limites);
    }

    /** Le DG retire l'autorisation : le DGA ne décide plus aussitôt ; ce qu'il a déjà décidé reste valable. */
    @Transactional
    public void retirer(Long id) {
        UtilisateurConnecte moi = exigerDg();
        AutorisationDga a = autorisations.findById(id)
                .orElseThrow(() -> ErreurMetier.introuvable("Autorisation introuvable."));
        permissions.verrouillerPouvoirs(List.of(a.getPermission().getCode()));
        if (!a.ouverte(droits.aujourdhui())) {
            throw new ErreurMetier("AUTORISATION_FERMEE", "Cette autorisation est déjà terminée.");
        }
        a.retirer(moi.id(), horloge.instant());
        String nom = a.getPermission().getAutorisationDg();
        tracer(a, ActionAudit.ANNULATION, "Le DG retire au DGA le pouvoir de décider : " + nom);
        prevenirDga(moi, "DGA_AUTORISATION_RETIREE", "Autorisation retirée par le DG",
                nom + " : le DG décide seul de nouveau. Vos décisions déjà prises restent valables.");
    }

    /**
     * Seul un DG autorise, jamais quelqu'un qui a aussi le rôle DGA : un DGA qui assure l'intérim du DG ne se donne pas de
     * pouvoirs pour après.
     */
    private static boolean peutAutoriser(UtilisateurConnecte moi) {
        return moi != null && moi.aPermission(Permissions.DGA_AUTORISER)
                && aLeRole(moi, Permissions.ROLE_DIRECTION_GENERALE) && !aLeRole(moi, Permissions.ROLE_DGA);
    }

    private static UtilisateurConnecte exigerDg() {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (!peutAutoriser(moi)) {
            throw ErreurMetier.interdit("Seul le DG autorise le DGA ou retire son autorisation.");
        }
        return moi;
    }

    private static boolean aLeRole(UtilisateurConnecte moi, String role) {
        return moi.attributions().stream().anyMatch(p -> role.equals(p.roleCode()));
    }

    private void prevenirDga(UtilisateurConnecte moi, String type, String titre, String message) {
        Collection<Long> dga = attributions.titulairesActifs(Permissions.ROLE_DGA, droits.aujourdhui());
        notifications.notifierTous(dga.stream().filter(i -> !i.equals(moi.id())).toList(), Module.SOCLE, type, titre, message, LIEN);
    }

    private void tracer(AutorisationDga a, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, action, resume).entite("autorisation_dga", a.getId()).construire());
    }

    private static String noms(List<Permission> pouvoirs) {
        return pouvoirs.stream().map(Permission::getAutorisationDg).sorted().collect(Collectors.joining(", "));
    }

    private static String periode(LocalDate du, LocalDate au) {
        return au == null ? "à partir du " + du.format(JOUR) + ", jusqu'à son retrait"
                : "du " + du.format(JOUR) + " au " + au.format(JOUR);
    }

    private static AutorisationVue vue(AutorisationDga a, LocalDate jour, Map<Long, String> noms) {
        return new AutorisationVue(a.getId(), a.getPermission().getAutorisationDg(), a.getDateDebut(), a.getDateFin(),
                a.getLimites(), a.ouverte(jour) && !a.getDateDebut().isAfter(jour), noms.get(a.getAccordeePar()),
                a.getAccordeeLe(), noms.get(a.getRetireePar()), a.getRetireeLe());
    }
}
