package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.RoleDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comptes de démonstration, un par rôle, pour essayer chaque module « dans la peau » de chaque
 * profil. Chargé seulement avec le profil {@code demo} (Render, Neon) ; jamais en production :
 * refusé si un profil {@code prod} ou {@code production} est aussi actif.
 *
 * <p>Au démarrage, crée ce qui manque : quelques entités marquées « (démo) » dans l'organigramme,
 * puis les comptes {@code demo.*}, chacun avec un seul rôle. Le mot de passe provisoire commun vient
 * de {@code ARCA_DEMO_MOT_DE_PASSE} et doit être changé à la première connexion. Un compte qui existe
 * déjà n'est jamais modifié : mot de passe, rôles et statut restent ceux qu'on lui a donnés depuis.
 * Un rôle encore absent de la base (module pas encore livré) est ignoré ; son compte sera créé au
 * démarrage qui suit l'arrivée du module. Le compte administrateur ne reçoit aucun rôle métier.
 */
@Component
@Profile("demo")
public class ComptesDemonstration {

    private static final Logger LOG = LoggerFactory.getLogger(ComptesDemonstration.class);

    /** Entité de l'organigramme de démonstration ; parent vide = rattachée à la DG. */
    record EntiteDemo(String code, String libelle, TypeDirection type, String parent, String responsable) {
    }

    /**
     * Compte de démonstration ; portée vide = toute l'ARCA. Le module figure dans le nom affiché
     * (« Gestionnaire de stock (démo Stock) »…) pour savoir d'un coup d'œil à quoi sert le compte.
     */
    record CompteDemo(String identifiant, String module, String prenom, String rattachement, String role, String portee) {
        String nom() {
            return "(démo " + module + ")";
        }

        String fonction(String libelleRole) {
            return "Compte de démonstration – " + module + " : " + libelleRole;
        }
    }

    static final List<EntiteDemo> ENTITES = List.of(
            new EntiteDemo("DEMO-DA", "Direction administrative (démo)", TypeDirection.DIRECTION, null, "demo.directeur"),
            new EntiteDemo("DEMO-DA-LOG", "Service logistique (démo)", TypeDirection.SERVICE, "DEMO-DA", "demo.magasinier"),
            new EntiteDemo("DEMO-DA-CPT", "Service comptabilité (démo)", TypeDirection.SERVICE, "DEMO-DA", "demo.chef"),
            new EntiteDemo("DEMO-DA-INF", "Service informatique (démo)", TypeDirection.SERVICE, "DEMO-DA", "demo.informatique"),
            new EntiteDemo("DEMO-AGR", "Direction des agréments (démo)", TypeDirection.DIRECTION, null, "demo.resp-agrement"),
            new EntiteDemo("DEMO-DRH", "Direction des ressources humaines (démo)", TypeDirection.DIRECTION, null, "demo.rh"));

    static final List<CompteDemo> COMPTES = List.of(
            // Socle : lecture seule et contrôle.
            new CompteDemo("demo.dg", "Direction", "Direction générale", "DG", "DIRECTION_GENERALE", null),
            new CompteDemo("demo.auditeur", "Contrôle", "Auditeur interne", "DG", "AUDITEUR_INTERNE", null),
            // Stock : le circuit complet d'une demande de fournitures.
            new CompteDemo("demo.demandeur", "Stock", "Demandeur de fournitures", "DEMO-DA-CPT", "DEMANDEUR_FOURNITURES", "DEMO-DA-CPT"),
            new CompteDemo("demo.chef", "Stock, Congés et Véhicules", "Chef de service", "DEMO-DA-CPT", "CHEF_SERVICE", "DEMO-DA-CPT"),
            new CompteDemo("demo.directeur", "Stock, Congés et Véhicules", "Directeur", "DEMO-DA", "DIRECTEUR", "DEMO-DA"),
            new CompteDemo("demo.magasinier", "Stock", "Gestionnaire de stock", "DEMO-DA-LOG", "GESTIONNAIRE_STOCK", "DEMO-DA-LOG"),
            // Certificats d'agrément (créés dès que le module est en base).
            new CompteDemo("demo.guichet", "Certificats", "Agent au guichet", "DEMO-AGR", "AGENT_GUICHET_AGREMENT", "DEMO-AGR"),
            new CompteDemo("demo.agent-certificats", "Certificats", "Agent Certificats", "DEMO-AGR", "AGENT_CERTIFICATS", "DEMO-AGR"),
            new CompteDemo("demo.resp-agrement", "Certificats", "Responsable des agréments", "DEMO-AGR", "RESPONSABLE_AGREMENT", "DEMO-AGR"),
            // Ressources humaines : la DRH tient les dossiers de toute l'ARCA.
            // Trois niveaux : le DRH seul supprime, le chef de service modifie, le gestionnaire demande.
            new CompteDemo("demo.rh", "RH", "Gestionnaire RH", "DEMO-DRH", "GESTIONNAIRE_RH", null),
            new CompteDemo("demo.chef-rh", "RH", "Chef de service RH", "DEMO-DRH", "CHEF_SERVICE_RH", null),
            new CompteDemo("demo.drh", "RH", "Directeur des ressources humaines", "DEMO-DRH", "DIRECTEUR_RH", null),
            new CompteDemo("demo.dga", "Congés", "Directeur général adjoint", "DG", "DGA", null),
            // Patrimoine et équipements (D-25) : l'informatique gère son matériel, la logistique le reste.
            new CompteDemo("demo.informatique", "Patrimoine", "Gestionnaire du parc informatique", "DEMO-DA-INF",
                    "GESTIONNAIRE_PARC_INFORMATIQUE", "DEMO-DA-INF"),
            new CompteDemo("demo.patrimoine", "Patrimoine", "Gestionnaire du patrimoine", "DEMO-DA-LOG",
                    "GESTIONNAIRE_PATRIMOINE", "DEMO-DA-LOG"),
            // Véhicules : la logistique gère le parc ; demo.chef et demo.adjoint demandent, demo.directeur voit tout.
            new CompteDemo("demo.parc", "Véhicules", "Gestionnaire du parc de véhicules", "DEMO-DA-LOG",
                    "GESTIONNAIRE_PARC", "DEMO-DA-LOG"),
            new CompteDemo("demo.adjoint", "Véhicules", "Directeur adjoint", "DEMO-AGR", "DIRECTEUR_ADJOINT", "DEMO-AGR"),
            new CompteDemo("demo.secretaire", "Véhicules", "Secrétaire", "DEMO-AGR", "SECRETAIRE", "DEMO-AGR"));

    private final UtilisateurDepot utilisateurs;
    private final DirectionDepot directions;
    private final RoleDepot roles;
    private final AttributionRoleDepot attributions;
    private final PasswordEncoder encodeur;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final Environment environnement;
    private final String motDePasse;

    public ComptesDemonstration(UtilisateurDepot utilisateurs, DirectionDepot directions, RoleDepot roles,
                                AttributionRoleDepot attributions, PasswordEncoder encodeur, DroitsService droits,
                                JournalAudit audit, Environment environnement,
                                @Value("${arca.demo.mot-de-passe:}") String motDePasse) {
        this.utilisateurs = utilisateurs;
        this.directions = directions;
        this.roles = roles;
        this.attributions = attributions;
        this.encodeur = encodeur;
        this.droits = droits;
        this.audit = audit;
        this.environnement = environnement;
        this.motDePasse = motDePasse;
    }

    /** Appelé au démarrage par {@link LancementComptesDemonstration}, qui en rattrape les erreurs. */
    @Transactional
    public void run(ApplicationArguments args) {
        if (Arrays.stream(environnement.getActiveProfiles())
                .anyMatch(p -> p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("production"))) {
            LOG.error("Comptes de démonstration refusés : un profil de production est actif.");
            return;
        }
        if (motDePasse == null || motDePasse.isBlank()) {
            LOG.warn("Comptes de démonstration non créés : définissez ARCA_DEMO_MOT_DE_PASSE (mot de passe "
                    + "provisoire commun, à changer à la première connexion).");
            return;
        }
        Map<String, Direction> entites = new LinkedHashMap<>();
        Direction dg = directions.findByCode("DG")
                .or(() -> directions.toutes().stream()
                        .filter(d -> d.getType() == TypeDirection.DIRECTION_GENERALE).findFirst())
                .orElseThrow(() -> new IllegalStateException("aucune Direction générale dans l'organigramme"));
        entites.put("DG", dg);
        for (EntiteDemo e : ENTITES) {
            entites.put(e.code(), directions.findByCode(e.code()).orElseGet(() -> creerEntite(e, entites, dg)));
        }
        int crees = 0;
        for (CompteDemo c : COMPTES) {
            Optional<Utilisateur> existant = utilisateurs.trouverParIdentifiant(c.identifiant());
            if (existant.isPresent()) {
                mettreAJourLibelles(existant.get(), c);
                continue;
            }
            Optional<Role> role = roles.findByCode(c.role()).filter(Role::isActif);
            if (role.isEmpty()) {
                LOG.info("Compte de démonstration « {} » non créé : le rôle {} n'existe pas encore.", c.identifiant(), c.role());
                continue;
            }
            creerCompte(c, role.get(), entites);
            crees++;
        }
        for (EntiteDemo e : ENTITES) {
            Direction d = entites.get(e.code());
            if (d.getResponsableId() == null) {
                utilisateurs.trouverParIdentifiant(e.responsable()).ifPresent(u -> {
                    d.setResponsableId(u.getId());
                    directions.save(d);
                });
            }
        }
        long presents = COMPTES.stream()
                .filter(c -> utilisateurs.trouverParIdentifiant(c.identifiant()).isPresent()).count();
        LOG.info("Comptes de démonstration : {} créé(s) à ce démarrage, {} présent(s) sur {} prévus "
                + "(mot de passe provisoire : ARCA_DEMO_MOT_DE_PASSE).", crees, presents, COMPTES.size());
    }

    /** Crée une entité de démonstration ; sans parent indiqué, elle est rattachée à la Direction générale. */
    private Direction creerEntite(EntiteDemo e, Map<String, Direction> entites, Direction dg) {
        Direction parent = e.parent() == null ? dg : entites.get(e.parent());
        Direction d = directions.save(new Direction(e.code(), e.libelle(), e.type(), parent));
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.CREATION,
                        "Création de l'entité de démonstration « " + e.libelle() + " »")
                .entite("direction", d.getId())
                .apres(Map.of("code", e.code(), "type", e.type().name()))
                .construire());
        return d;
    }

    /** Crée un compte de démonstration avec son rôle ; le mot de passe est à changer à la première connexion. */
    private void creerCompte(CompteDemo c, Role role, Map<String, Direction> entites) {
        Utilisateur u = new Utilisateur(c.identifiant(), c.nom(), c.prenom());
        u.setFonction(c.fonction(role.getLibelle()));
        u.setDirection(entites.get(c.rattachement()));
        u.setMotDePasseHash(encodeur.encode(motDePasse));
        u.setDoitChangerMotDePasse(true);
        utilisateurs.save(u);
        Direction portee = c.portee() == null ? null : entites.get(c.portee());
        AttributionRole a = new AttributionRole(u, role, portee, droits.aujourdhui());
        a.setMotif("Compte de démonstration (profil demo)");
        attributions.save(a);
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.CREATION,
                        "Création du compte de démonstration « " + c.identifiant() + " » (" + role.getLibelle() + ")")
                .entite("utilisateur", u.getId())
                .apres(Map.of("identifiant", c.identifiant(), "role", role.getCode(),
                        "portee", portee == null ? "toute l'ARCA" : portee.getCode()))
                .construire());
    }

    /**
     * Compte déjà créé : seuls le nom et la fonction affichés sont remis à jour (module dans le nom).
     * Mot de passe, rôles et rattachement ne sont jamais touchés.
     */
    private void mettreAJourLibelles(Utilisateur u, CompteDemo c) {
        String nom = c.nom();
        String fonction = roles.findByCode(c.role()).map(r -> c.fonction(r.getLibelle())).orElse(u.getFonction());
        if (nom.equals(u.getNom()) && Objects.equals(fonction, u.getFonction())) {
            return;
        }
        u.setNom(nom);
        u.setFonction(fonction);
        utilisateurs.save(u);
    }
}
