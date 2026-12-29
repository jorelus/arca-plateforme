package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.RoleDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comptes et attributions de rôles (processus 4.1 et 4.3 ; SOC-01, SOC-05, SOC-07 ;
 * RG-01, RG-04, RG-06 ; D-06, D-13, D-14). Rien ne se supprime : un compte est suspendu ou
 * désactivé, une attribution reçoit une date de fin ou est retirée.
 */
@Service
public class CompteService {

    private final UtilisateurDepot utilisateurs;
    private final DirectionDepot directions;
    private final RoleDepot roles;
    private final AttributionRoleDepot attributions;
    private final PasswordEncoder encodeur;
    private final PolitiqueMotDePasse politique;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final NotificationService notifications;
    private final Clock horloge;

    private final List<FicheTenueAilleurs> fichesTenuesAilleurs;
    private final PorteEntreeAgents porteEntree;

    public CompteService(UtilisateurDepot utilisateurs, DirectionDepot directions, RoleDepot roles,
                         AttributionRoleDepot attributions, PasswordEncoder encodeur, PolitiqueMotDePasse politique,
                         CloisonnementService cloisonnement, DroitsService droits, JournalAudit audit,
                         NotificationService notifications, Clock horloge, List<FicheTenueAilleurs> fichesTenuesAilleurs,
                         PorteEntreeAgents porteEntree) {
        this.porteEntree = porteEntree;
        this.fichesTenuesAilleurs = fichesTenuesAilleurs;
        this.utilisateurs = utilisateurs;
        this.directions = directions;
        this.roles = roles;
        this.attributions = attributions;
        this.encodeur = encodeur;
        this.politique = politique;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.audit = audit;
        this.notifications = notifications;
        this.horloge = horloge;
    }

    public record Fiche(String identifiant, String nom, String prenom, String courriel, String telephone,
                        String fonction, Long directionId) {
    }

    public record SaisieAttribution(Long roleId, Long directionId, Boolean inclutSousDirections,
                                    LocalDate dateDebut, LocalDate dateFin, String motif) {
    }

    /** Compte créé et son mot de passe provisoire, affiché une seule fois à l'administrateur. */
    public record CompteCree(Utilisateur utilisateur, String motDePasseProvisoire) {
    }

    // ---- Consultation (cloisonnée par la direction de rattachement) --------------------------

    /** Recherche de comptes, limitée aux entités que l'agent connecté peut consulter. */
    @Transactional(readOnly = true)
    public Page<Utilisateur> rechercher(String texte, Long directionId, StatutUtilisateur statut, Pageable page) {
        Perimetre perimetre = cloisonnement.perimetre(Permissions.UTILISATEUR_LIRE);
        if (perimetre.estVide()) {
            return Page.empty(page);
        }
        Specification<Utilisateur> spec = (racine, requete, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (!perimetre.touteLArca()) {
                conditions.add(racine.get("direction").get("id").in(perimetre.directions()));
            }
            if (texte != null && !texte.isBlank()) {
                String motif = "%" + texte.trim().toLowerCase() + "%";
                conditions.add(cb.or(
                        cb.like(cb.lower(racine.get("identifiant")), motif),
                        cb.like(cb.lower(racine.get("nom")), motif),
                        cb.like(cb.lower(racine.get("prenom")), motif),
                        cb.like(cb.lower(racine.get("fonction")), motif)));
            }
            if (directionId != null) {
                conditions.add(cb.equal(racine.get("direction").get("id"), directionId));
            }
            if (statut != null) {
                conditions.add(cb.equal(racine.get("statut"), statut));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        return utilisateurs.findAll(spec, page);
    }

    @Transactional(readOnly = true)
    public Utilisateur consulter(Long id) {
        Utilisateur u = charger(id);
        cloisonnement.exigerAcces(Permissions.UTILISATEUR_LIRE, directionDe(u));
        return u;
    }

    @Transactional(readOnly = true)
    public List<AttributionRole> historiqueRoles(Long utilisateurId) {
        consulter(utilisateurId);
        return attributions.historique(utilisateurId);
    }

    // ---- Création et modification -------------------------------------------------------------

    /**
     * Compte saisi à la main, sans dossier du personnel : possible seulement à la mise en service, pour ouvrir le
     * premier compte de la RH (Orelus, 28 déc. : le dossier est la porte d'entrée de tout agent).
     */
    @Transactional
    public CompteCree creer(Fiche f, List<SaisieAttribution> rolesInitiaux) {
        return creer(f, rolesInitiaux, false);
    }

    /** Compte ouvert depuis un dossier du personnel ; l'appelant relie ensuite le dossier au compte. */
    @Transactional
    public CompteCree creerDepuisDossier(Fiche f) {
        return creer(f, List.of(), true);
    }

    /** RG-01 : seul un administrateur crée un compte, avec un mot de passe provisoire (SOC-02). */
    private CompteCree creer(Fiche f, List<SaisieAttribution> rolesInitiaux, boolean depuisDossier) {
        String identifiant = f.identifiant() == null ? "" : f.identifiant().trim();
        if (!identifiant.matches("[A-Za-z0-9._-]{2,50}")) {
            throw new ErreurMetier("IDENTIFIANT_INVALIDE",
                    "L'identifiant contient de 2 à 50 caractères : lettres sans accent, chiffres, point, tiret.");
        }
        if (utilisateurs.trouverParIdentifiant(identifiant).isPresent()) {
            throw new ErreurMetier("IDENTIFIANT_PRIS", "L'identifiant « " + identifiant + " » est déjà utilisé.");
        }
        cloisonnement.exigerAcces(Permissions.UTILISATEUR_GERER, f.directionId());
        Utilisateur u = new Utilisateur(identifiant, f.nom().trim(), f.prenom().trim());
        appliquerFiche(u, f);
        if (!depuisDossier) {
            porteEntree.exigerOuvertureDepuisDossier();
        }
        String provisoire = politique.genererProvisoire();
        u.setMotDePasseHash(encodeur.encode(provisoire));
        u.setDoitChangerMotDePasse(true);
        utilisateurs.save(u);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.CREATION,
                        "Création du compte « " + identifiant + " » (" + u.getNomComplet() + ")")
                .entite("utilisateur", u.getId())
                .apres(instantane(u))
                .construire());
        alerterControle(u, "CONTROLE_COMPTE_CREE", "Compte créé : " + u.getIdentifiant(),
                parQui() + " a créé le compte « " + identifiant + " » (" + u.getNomComplet() + ", "
                        + u.getDirection().getLibelle() + ").");
        if (rolesInitiaux != null) {
            rolesInitiaux.forEach(r -> attribuer(u, r));
        }
        return new CompteCree(u, provisoire);
    }

    /** Modification de la fiche ; un changement de direction est une mutation (processus 4.3). */
    @Transactional
    public Utilisateur modifier(Long id, Fiche f, Integer version) {
        Utilisateur u = chargerGere(id, Permissions.UTILISATEUR_GERER);
        OrganigrammeService.verifierVersion(u.getVersion(), version);
        Map<String, Object> avant = instantane(u);
        Direction quittee = u.getDirection();
        cloisonnement.exigerAcces(Permissions.UTILISATEUR_GERER, f.directionId());
        Optional<String> tenue = ficheTenueAilleurs(id);
        if (tenue.isPresent() && changeLaFiche(u, f)) {
            throw new ErreurMetier("FICHE_DU_DOSSIER", "Le nom, le prénom, la fonction, le rattachement, le courriel et le "
                    + "téléphone viennent du dossier du personnel " + tenue.get() + " : c'est la RH qui les modifie.");
        }
        u.setNom(f.nom().trim());
        u.setPrenom(f.prenom().trim());
        appliquerFiche(u, f);
        Long ancienneDirection = (Long) avant.get("direction_id");
        boolean mutation = ancienneDirection != null && !ancienneDirection.equals(directionDe(u));
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        (mutation ? "Mutation de « " : "Modification du compte « ") + u.getIdentifiant() + " »")
                .entite("utilisateur", u.getId())
                .avant(avant)
                .apres(instantane(u))
                .construire());
        if (mutation) {
            demanderRevueDesRoles(u, quittee);
        }
        return u;
    }

    /**
     * L'administrateur change la fonction (poste) d'un compte, le sien compris (Orelus, 15 déc.). Si la fiche est
     * tenue par le dossier du personnel, le poste y est écrit aussi : les deux restent d'accord.
     */
    @Transactional
    public Utilisateur changerFonction(Long id, String fonction, Integer version) {
        Utilisateur u = chargerGere(id, Permissions.UTILISATEUR_GERER);
        OrganigrammeService.verifierVersion(u.getVersion(), version);
        if (u.getStatut() == StatutUtilisateur.DESACTIVE) {
            throw new ErreurMetier("DESACTIVE", "Ce compte est désactivé.");
        }
        String nouvelle = net(fonction);
        if (nouvelle == null) {
            throw new ErreurMetier("FONCTION_OBLIGATOIRE", "Indiquez la fonction (poste).");
        }
        if (nouvelle.length() > 150) {
            throw new ErreurMetier("FONCTION_TROP_LONGUE", "La fonction tient en 150 caractères au plus.");
        }
        if (nouvelle.equals(u.getFonction())) {
            return u;
        }
        Map<String, Object> avant = instantane(u);
        fichesTenuesAilleurs.forEach(x -> x.changerFonction(id, nouvelle));
        u.setFonction(nouvelle);
        String dossier = ficheTenueAilleurs(id).map(r -> " (reporté dans le dossier du personnel " + r + ")").orElse("");
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Changement de poste du compte « " + u.getIdentifiant() + " »" + dossier)
                .entite("utilisateur", u.getId())
                .avant(avant)
                .apres(instantane(u))
                .construire());
        return u;
    }

    /** Référence du dossier qui tient la fiche de ce compte (matricule RH), ou vide. */
    @Transactional(readOnly = true)
    public Optional<String> ficheTenueAilleurs(Long utilisateurId) {
        return fichesTenuesAilleurs.stream().map(x -> x.referenceDe(utilisateurId))
                .flatMap(Optional::stream).findFirst();
    }

    /**
     * Recopie dans le compte la fiche tenue par un module (dossier du personnel), après les contrôles de ce module.
     * Un champ vide dans le dossier n'efface pas celui du compte.
     */
    @Transactional
    public Utilisateur synchroniserFiche(Long utilisateurId, Fiche f, String reference) {
        Utilisateur u = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ErreurMetier("COMPTE_INCONNU", "Compte inconnu."));
        Fiche complete = new Fiche(u.getIdentifiant(), f.nom(), f.prenom(),
                vide(f.courriel()) ? u.getCourriel() : f.courriel(),
                vide(f.telephone()) ? u.getTelephone() : f.telephone(),
                vide(f.fonction()) ? u.getFonction() : f.fonction(),
                f.directionId() == null ? directionDe(u) : f.directionId());
        if (!changeLaFiche(u, complete)) {
            return u;
        }
        Map<String, Object> avant = instantane(u);
        Direction quittee = u.getDirection();
        u.setNom(complete.nom().trim());
        u.setPrenom(complete.prenom().trim());
        appliquerFiche(u, complete);
        boolean mutation = avant.get("direction_id") != null && !avant.get("direction_id").equals(directionDe(u));
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        (mutation ? "Mutation de « " : "Mise à jour du compte « ") + u.getIdentifiant()
                                + " » depuis le dossier du personnel " + reference)
                .entite("utilisateur", u.getId())
                .avant(avant)
                .apres(instantane(u))
                .construire());
        if (mutation) {
            demanderRevueDesRoles(u, quittee);
        }
        return u;
    }

    private static boolean vide(String s) {
        return s == null || s.isBlank();
    }

    private static String net(String s) {
        return vide(s) ? null : s.trim();
    }

    /** Vrai si la saisie change une donnée de la fiche (nom, contact, fonction ou rattachement). */
    private boolean changeLaFiche(Utilisateur u, Fiche f) {
        String courriel = net(f.courriel()) == null ? null : f.courriel().trim().toLowerCase();
        return !java.util.Objects.equals(net(f.nom()), u.getNom())
                || !java.util.Objects.equals(net(f.prenom()), u.getPrenom())
                || !java.util.Objects.equals(courriel, u.getCourriel())
                || !java.util.Objects.equals(net(f.telephone()), u.getTelephone())
                || !java.util.Objects.equals(net(f.fonction()), u.getFonction())
                || !java.util.Objects.equals(f.directionId(), directionDe(u));
    }

    /**
     * Remplace le mot de passe par un provisoire, à changer à la prochaine connexion, et débloque le compte.
     * Impossible pour un compte Active Directory.
     */
    @Transactional
    public String reinitialiserMotDePasse(Long id) {
        Utilisateur u = chargerGere(id, Permissions.UTILISATEUR_GERER);
        if (u.getSourceAuth() != ht.arca.plateforme.socle.domaine.SourceAuth.LOCAL) {
            throw new ErreurMetier("COMPTE_AD", "Le mot de passe de ce compte se gère dans Active Directory.");
        }
        String provisoire = politique.genererProvisoire();
        u.setMotDePasseHash(encodeur.encode(provisoire));
        u.setDoitChangerMotDePasse(true);
        u.setTentativesEchouees(0);
        u.setVerrouilleJusqua(null);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Réinitialisation du mot de passe de « " + u.getIdentifiant() + " »")
                .entite("utilisateur", u.getId())
                .construire());
        return provisoire;
    }

    /** Débloque un compte verrouillé après trop d'échecs de connexion. */
    @Transactional
    public Utilisateur deverrouiller(Long id) {
        Utilisateur u = chargerGere(id, Permissions.UTILISATEUR_GERER);
        u.setTentativesEchouees(0);
        u.setVerrouilleJusqua(null);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Déblocage du compte « " + u.getIdentifiant() + " »")
                .entite("utilisateur", u.getId())
                .construire());
        return u;
    }

    /** Téléphone perdu ou changé : l'application sera réenregistrée à la prochaine connexion. */
    @Transactional
    public Utilisateur reinitialiserDoubleAuthentification(Long id) {
        Utilisateur u = chargerGere(id, Permissions.UTILISATEUR_GERER);
        u.setTotpActif(false);
        u.setTotpSecretChiffre(null);
        u.setTotpDernierPas(null);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Réinitialisation de la double authentification de « " + u.getIdentifiant() + " »")
                .entite("utilisateur", u.getId())
                .apres(Map.of("totp_actif", false))
                .construire());
        return u;
    }

    /** SOC-05 : suspension (temporaire), réactivation ou désactivation (départ). */
    @Transactional
    public Utilisateur changerStatut(Long id, StatutUtilisateur nouveau, String motif) {
        Utilisateur u = chargerGere(id, Permissions.UTILISATEUR_GERER);
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (moi != null && moi.id().equals(id) && nouveau != StatutUtilisateur.ACTIF) {
            throw new ErreurMetier("SOI_MEME", "Vous ne pouvez pas suspendre ou désactiver votre propre compte.");
        }
        if (u.getStatut() == StatutUtilisateur.DESACTIVE && nouveau != StatutUtilisateur.DESACTIVE) {
            throw new ErreurMetier("DESACTIVE",
                    "Un compte désactivé ne se réactive pas : il correspond à un départ. Créez un nouveau compte.");
        }
        if (u.getStatut() == nouveau) {
            return u;
        }
        StatutUtilisateur ancien = u.getStatut();
        u.setStatut(nouveau);
        if (nouveau == StatutUtilisateur.DESACTIVE) {
            // La désactivation est définitive (départ) : les rôles encore ouverts sont retirés avec elle.
            rolesOuverts(id).forEach(a -> retirerRole(a, "compte désactivé"));
            u.rolesRevus();
        }
        utilisateurs.flush();
        exigerUnAdministrateurActif();
        String verbe = switch (nouveau) {
            case ACTIF -> "Réactivation";
            case SUSPENDU -> "Suspension";
            case DESACTIVE -> "Désactivation";
        };
        audit.enregistrer(EvenementAudit.de(Module.SOCLE,
                        nouveau == StatutUtilisateur.DESACTIVE ? ActionAudit.DESACTIVATION : ActionAudit.MODIFICATION,
                        verbe + " du compte « " + u.getIdentifiant() + " »" + (motif == null || motif.isBlank() ? "" : " : " + motif))
                .entite("utilisateur", u.getId())
                .avant(Map.of("statut", ancien.name()))
                .apres(Map.of("statut", nouveau.name()))
                .construire());
        return u;
    }

    // ---- Attributions de rôles (D-14 : par l'administrateur) ------------------------------------

    @Transactional
    public AttributionRole attribuer(Long utilisateurId, SaisieAttribution s) {
        exigerAutreCompteQueLeSien(utilisateurId);
        return attribuer(chargerGere(utilisateurId, Permissions.ROLE_ATTRIBUER), s);
    }

    /** Attribue un rôle actif à un compte non désactivé, sur l'entité demandée ou, sans entité, sur toute l'ARCA. */
    private AttributionRole attribuer(Utilisateur u, SaisieAttribution s) {
        if (u.getStatut() == StatutUtilisateur.DESACTIVE) {
            throw new ErreurMetier("DESACTIVE", "On n'attribue pas de rôle à un compte désactivé.");
        }
        Role role = roles.findById(s.roleId())
                .orElseThrow(() -> new ErreurMetier("ROLE_INCONNU", "Rôle introuvable."));
        if (!role.isActif()) {
            throw new ErreurMetier("ROLE_INACTIF", "Le rôle « " + role.getLibelle() + " » est désactivé.");
        }
        Direction portee = null;
        if (s.directionId() != null) {
            portee = directions.findById(s.directionId())
                    .orElseThrow(() -> new ErreurMetier("DIRECTION_INCONNUE", "Direction introuvable."));
            if (!portee.isActif()) {
                throw new ErreurMetier("DIRECTION_RETIREE", "Cette direction est retirée de l'organigramme.");
            }
            if (!portee.getType().accueilleDesComptes()) {
                throw new ErreurMetier("SANS_COMPTE", "Aucun rôle ne porte sur le Conseil d'administration : "
                        + "choisissez la Direction générale ou une autre entité.");
            }
        }
        porteEntree.exigerDossier(u);
        LocalDate debut = s.dateDebut() == null ? droits.aujourdhui() : s.dateDebut();
        if (s.dateFin() != null && s.dateFin().isBefore(debut)) {
            throw new ErreurMetier("DATES", "La date de fin ne peut pas précéder la date de début.");
        }
        AttributionRole a = new AttributionRole(u, role, portee, debut);
        a.setDateFin(s.dateFin());
        a.setInclutSousDirections(s.inclutSousDirections() == null || s.inclutSousDirections());
        a.setMotif(s.motif() == null || s.motif().isBlank() ? null : s.motif().trim());
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        a.setAttribuePar(moi == null ? null : moi.id());
        try {
            attributions.saveAndFlush(a);
        } catch (DataIntegrityViolationException e) {
            // RG-04 : contrainte d'exclusion sur la période.
            throw new ErreurMetier("CHEVAUCHEMENT", "« " + u.getIdentifiant() + " » a déjà le rôle « "
                    + role.getLibelle() + " » sur cette portée pour une période qui chevauche celle-ci.");
        }
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.ATTRIBUTION_ROLE,
                        "Attribution du rôle « " + role.getLibelle() + " » à « " + u.getIdentifiant() + " » ("
                                + (portee == null ? "toute l'ARCA" : portee.getCode()) + ", du " + jour(debut)
                                + (s.dateFin() == null ? "" : " au " + jour(s.dateFin())) + ")")
                .entite("utilisateur_role", a.getId())
                .apres(instantane(a))
                .construire());
        notifications.notifier(u.getId(), Module.SOCLE, "ROLE_ATTRIBUE",
                "Nouveau rôle : " + role.getLibelle(),
                "Portée : " + (portee == null ? "toute l'ARCA" : portee.getLibelle())
                        + (s.dateFin() == null ? "" : ", jusqu'au " + jour(s.dateFin())) + ".",
                "/profil");
        alerterControle(u, "CONTROLE_ROLE_ATTRIBUE", "Rôle attribué : " + role.getLibelle(),
                parQui() + " a attribué le rôle « " + role.getLibelle() + " » à « " + u.getIdentifiant() + " » ("
                        + u.getNomComplet() + ") ; portée : "
                        + (portee == null ? "toute l'ARCA" : portee.getLibelle()) + ", du " + jour(debut)
                        + (s.dateFin() == null ? ", sans fin" : " au " + jour(s.dateFin())) + ".");
        return a;
    }

    /** Raccourcir ou prolonger un intérim. */
    @Transactional
    public AttributionRole modifierDateFin(Long utilisateurId, Long attributionId, LocalDate dateFin) {
        AttributionRole a = attributionDe(utilisateurId, attributionId);
        if (dateFin != null && dateFin.isBefore(a.getDateDebut())) {
            throw new ErreurMetier("DATES", "La date de fin ne peut pas précéder la date de début.");
        }
        Map<String, Object> avant = instantane(a);
        LocalDate ancienneFin = a.getDateFin();
        a.setDateFin(dateFin);
        try {
            attributions.saveAndFlush(a);
        } catch (DataIntegrityViolationException e) {
            throw new ErreurMetier("CHEVAUCHEMENT", "Cette période chevauche une autre attribution du même rôle.");
        }
        exigerUnAdministrateurActif();
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Fin du rôle « " + a.getRole().getLibelle() + " » de « " + a.getUtilisateur().getIdentifiant()
                                + " » fixée au " + (dateFin == null ? "(sans fin)" : jour(dateFin)))
                .entite("utilisateur_role", a.getId())
                .avant(avant)
                .apres(instantane(a))
                .construire());
        boolean prolongation = ancienneFin != null && (dateFin == null || dateFin.isAfter(ancienneFin));
        if (prolongation) {
            alerterControle(a.getUtilisateur(), "CONTROLE_ROLE_PROLONGE", "Rôle prolongé : " + a.getRole().getLibelle(),
                    parQui() + " a prolongé le rôle « " + a.getRole().getLibelle() + " » de « "
                            + a.getUtilisateur().getIdentifiant() + " » jusqu'au "
                            + (dateFin == null ? "(sans fin)" : jour(dateFin)) + " (fin prévue : " + jour(ancienneFin) + ").");
        }
        return a;
    }

    /** Retrait immédiat : l'attribution reste dans l'historique, marquée retirée. */
    @Transactional
    public AttributionRole retirer(Long utilisateurId, Long attributionId, String motif) {
        AttributionRole a = attributionDe(utilisateurId, attributionId);
        if (a.estRetiree()) {
            return a;
        }
        retirerRole(a, motif);
        exigerUnAdministrateurActif();
        if (rolesOuverts(utilisateurId).isEmpty()) {
            a.getUtilisateur().rolesRevus(); // plus rien à revoir
        }
        return a;
    }

    /**
     * Retire les rôles ouverts pour un intérim qui s'arrête ou dont le congé n'aura pas lieu. Appelé par le module RH,
     * qui a vérifié le droit d'y mettre fin : ce n'est pas forcément un administrateur (la DG annule un congé).
     */
    @Transactional
    public void retirerFinInterim(java.util.Collection<Long> attributionIds, String motif) {
        attributions.findAllById(attributionIds).stream().filter(a -> !a.estRetiree()).forEach(a -> retirerRole(a, motif));
    }

    /** Marque l'attribution retirée et l'inscrit au journal ; les contrôles sont faits par l'appelant. */
    private void retirerRole(AttributionRole a, String motif) {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        a.retirer(horloge.instant(), moi == null ? null : moi.id());
        attributions.flush();
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.RETRAIT_ROLE,
                        "Retrait du rôle « " + a.getRole().getLibelle() + " » à « " + a.getUtilisateur().getIdentifiant()
                                + " »" + (motif == null || motif.isBlank() ? "" : " : " + motif))
                .entite("utilisateur_role", a.getId())
                .avant(instantane(a))
                .construire());
    }

    // ---- Revue des rôles après une mutation ------------------------------------------------------

    /**
     * L'administrateur a vérifié les rôles d'un agent muté : ceux qu'il n'a pas retirés sont gardés. Comme pour les
     * autres opérations sur les rôles, personne ne le fait pour son propre compte.
     */
    @Transactional
    public Utilisateur confirmerRoles(Long id) {
        exigerAutreCompteQueLeSien(id);
        Utilisateur u = chargerGere(id, Permissions.ROLE_ATTRIBUER);
        if (u.getRolesARevoirDepuis() == null) {
            return u;
        }
        u.rolesRevus();
        String gardes = rolesOuverts(id).stream().map(a -> a.getRole().getLibelle()).distinct()
                .collect(java.util.stream.Collectors.joining(", "));
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Rôles de « " + u.getIdentifiant() + " » vérifiés après sa mutation ; gardés : "
                                + (gardes.isEmpty() ? "aucun" : gardes))
                .entite("utilisateur", u.getId())
                .construire());
        return u;
    }

    /** Entités dont ce compte est encore le responsable dans l'organigramme. */
    @Transactional(readOnly = true)
    public List<String> entitesDirigees(Long id) {
        return directions.findByResponsableIdAndActifTrue(id).stream().map(Direction::getLibelle).sorted().toList();
    }

    /**
     * Après une mutation, les rôles ne changent pas tout seuls (D-14 : l'administrateur seul les donne et les
     * retire), mais ils sont signalés aux administrateurs jusqu'à leur vérification. Rien à signaler si l'agent n'a
     * pas de rôle, ou si tous portent déjà sur sa nouvelle entité.
     */
    private void demanderRevueDesRoles(Utilisateur u, Direction quittee) {
        List<AttributionRole> ouverts = rolesOuverts(u.getId());
        if (ouverts.stream().allMatch(a -> a.getDirection() != null
                && a.getDirection().getId().equals(directionDe(u)))) {
            return;
        }
        u.demanderRevueDesRoles(horloge.instant(), quittee);
        List<String> dirigees = entitesDirigees(u.getId());
        String message = u.getNomComplet() + " passe de " + quittee.getLibelle() + " à " + u.getDirection().getLibelle()
                + " et garde ses rôles : " + ouverts.stream().map(a -> a.getRole().getLibelle()).distinct()
                        .collect(java.util.stream.Collectors.joining(", "))
                + "." + (dirigees.isEmpty() ? "" : " Toujours responsable dans l'organigramme : "
                        + String.join(", ", dirigees) + ".")
                + " Retirez ceux qui ne servent plus, puis confirmez les autres.";
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        for (Long admin : attributions.titulairesActifs(Permissions.ROLE_ADMIN, droits.aujourdhui())) {
            // Ni l'auteur de la mutation, ni l'agent muté, qui ne peut pas revoir ses propres rôles.
            if (!admin.equals(u.getId()) && (moi == null || !admin.equals(moi.id()))) {
                notifications.notifier(admin, Module.SOCLE, "ROLES_A_REVOIR", "Rôles à revoir : " + u.getNomComplet(),
                        message, "/administration/comptes/" + u.getId());
            }
        }
    }

    /** Attributions en vigueur ou à venir du compte (ni retirées, ni échues). */
    private List<AttributionRole> rolesOuverts(Long id) {
        LocalDate aujourdhui = droits.aujourdhui();
        return attributions.historique(id).stream()
                .filter(a -> !a.estRetiree() && (a.getDateFin() == null || !a.getDateFin().isBefore(aujourdhui)))
                .toList();
    }

    // ---- Outils -----------------------------------------------------------------------------------

    /**
     * Séparation des tâches : personne ne modifie ses propres rôles (attribution, prolongation,
     * retrait). Un administrateur qui veut un rôle le demande à un autre administrateur.
     */
    private static void exigerAutreCompteQueLeSien(Long utilisateurId) {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        if (moi != null && moi.id().equals(utilisateurId)) {
            throw new ErreurMetier("SOI_MEME",
                    "Vous ne pouvez pas modifier vos propres rôles : demandez-le à un autre administrateur.",
                    HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Contrôle des comptes : la Direction générale et l'auditeur interne sont prévenus de chaque
     * création de compte et de chaque attribution ou prolongation de rôle, en plus du journal
     * d'audit. Ni l'auteur de l'opération ni l'agent concerné ne reçoivent cette alerte. Le lien
     * vers la fiche n'est donné qu'à qui peut consulter les comptes (l'auditeur, pas la DG).
     */
    private void alerterControle(Utilisateur concerne, String type, String titre, String message) {
        LocalDate aujourdhui = droits.aujourdhui();
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        Long auteur = moi == null ? null : moi.id();
        java.util.Set<Long> destinataires = new java.util.LinkedHashSet<>();
        destinataires.addAll(attributions.titulairesActifs(Permissions.ROLE_DIRECTION_GENERALE, aujourdhui));
        destinataires.addAll(attributions.titulairesActifs(Permissions.ROLE_AUDITEUR_INTERNE, aujourdhui));
        if (auteur != null) {
            destinataires.remove(auteur);
        }
        destinataires.remove(concerne.getId()); // l'agent concerné reçoit déjà sa propre notification
        String lien = "/administration/comptes/" + concerne.getId();
        for (Long d : destinataires) {
            boolean peutOuvrir = attributions.trouverActives(d, aujourdhui).stream()
                    .anyMatch(x -> x.getRole().getPermissions().stream()
                            .anyMatch(p -> Permissions.UTILISATEUR_LIRE.equals(p.getCode())));
            notifications.notifier(d, Module.SOCLE, type, titre, message, peutOuvrir ? lien : null);
        }
    }

    private static String parQui() {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        return moi == null ? "La plateforme" : "« " + moi.identifiant() + " »";
    }

    /** On ne doit jamais se retrouver sans administrateur actif : personne ne pourrait plus rien gérer. */
    private void exigerUnAdministrateurActif() {
        if (attributions.compterTitulairesActifs(Permissions.ROLE_ADMIN, droits.aujourdhui()) == 0) {
            throw new ErreurMetier("DERNIER_ADMIN",
                    "Cette opération laisserait la plateforme sans administrateur actif.");
        }
    }

    /** Contrôle puis reporte la fiche saisie sur le compte (courriel unique, rattachement obligatoire). */
    private void appliquerFiche(Utilisateur u, Fiche f) {
        String courriel = f.courriel() == null || f.courriel().isBlank() ? null : f.courriel().trim().toLowerCase();
        if (courriel != null && utilisateurs.courrielPris(courriel, u.getId())) {
            throw new ErreurMetier("COURRIEL_PRIS", "Ce courriel est déjà utilisé par un autre compte.");
        }
        u.setCourriel(courriel);
        u.setTelephone(f.telephone() == null || f.telephone().isBlank() ? null : f.telephone().trim());
        u.setFonction(f.fonction() == null || f.fonction().isBlank() ? null : f.fonction().trim());
        if (f.directionId() == null) {
            throw new ErreurMetier("DIRECTION_OBLIGATOIRE", "Indiquez la direction ou le service de rattachement.");
        }
        Direction d = directions.findById(f.directionId())
                .orElseThrow(() -> new ErreurMetier("DIRECTION_INCONNUE", "Direction introuvable."));
        if (!d.isActif() && (u.getDirection() == null || !d.getId().equals(u.getDirection().getId()))) {
            throw new ErreurMetier("DIRECTION_RETIREE", "Cette direction est retirée de l'organigramme.");
        }
        if (!d.getType().accueilleDesComptes()) {
            throw new ErreurMetier("SANS_COMPTE", "Les membres du Conseil d'administration n'ont pas de compte : "
                    + "rattachez l'agent à la Direction générale ou à une autre entité.");
        }
        u.setDirection(d);
    }

    /**
     * L'attribution demandée, si elle appartient bien à ce compte et que l'agent connecté peut la gérer. Personne ne
     * touche à ses propres rôles.
     */
    private AttributionRole attributionDe(Long utilisateurId, Long attributionId) {
        exigerAutreCompteQueLeSien(utilisateurId);
        chargerGere(utilisateurId, Permissions.ROLE_ATTRIBUER);
        AttributionRole a = attributions.findById(attributionId)
                .orElseThrow(() -> ErreurMetier.introuvable("Attribution introuvable."));
        if (!a.getUtilisateur().getId().equals(utilisateurId)) {
            throw ErreurMetier.introuvable("Attribution introuvable.");
        }
        return a;
    }

    /** Compte que l'utilisateur connecté a le droit de gérer avec cette permission (cloisonnement). */
    private Utilisateur chargerGere(Long id, String permission) {
        Utilisateur u = charger(id);
        cloisonnement.exigerAcces(permission, directionDe(u));
        return u;
    }

    private Utilisateur charger(Long id) {
        return utilisateurs.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Compte introuvable."));
    }

    /** Date au format français pour les résumés du journal et les notifications. */
    static String jour(LocalDate d) {
        return d.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    private static Long directionDe(Utilisateur u) {
        return u.getDirection() == null ? null : u.getDirection().getId();
    }

    /** État du compte gardé dans le journal d'audit (avant et après une modification). */
    private static Map<String, Object> instantane(Utilisateur u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("identifiant", u.getIdentifiant());
        m.put("nom", u.getNom());
        m.put("prenom", u.getPrenom());
        m.put("courriel", u.getCourriel());
        m.put("telephone", u.getTelephone());
        m.put("fonction", u.getFonction());
        m.put("direction_id", directionDe(u));
        m.put("statut", u.getStatut().name());
        return m;
    }

    /** État de l'attribution gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(AttributionRole a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("utilisateur_id", a.getUtilisateur().getId());
        m.put("role", a.getRole().getCode());
        m.put("direction_id", a.getDirection() == null ? null : a.getDirection().getId());
        m.put("inclut_sous_directions", a.isInclutSousDirections());
        m.put("date_debut", String.valueOf(a.getDateDebut()));
        m.put("date_fin", a.getDateFin() == null ? null : String.valueOf(a.getDateFin()));
        m.put("motif", a.getMotif());
        m.put("retiree", a.estRetiree());
        return m;
    }
}
