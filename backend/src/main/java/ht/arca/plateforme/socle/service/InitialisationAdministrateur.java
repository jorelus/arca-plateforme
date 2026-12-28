package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.RoleDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Premier compte administrateur. Une base vide n'a aucun compte, et seul un administrateur
 * peut en créer (RG-01) : au premier démarrage, si la variable ARCA_ADMIN_MOT_DE_PASSE_INITIAL
 * est fournie, ce compte est créé avec ce mot de passe provisoire, à changer à la première
 * connexion, puis la double authentification est configurée. Sans effet dès qu'un compte existe.
 */
@Component
@Order(1)
public class InitialisationAdministrateur implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(InitialisationAdministrateur.class);

    private final UtilisateurDepot utilisateurs;
    private final RoleDepot roles;
    private final DirectionDepot directions;
    private final AttributionRoleDepot attributions;
    private final PasswordEncoder encodeur;
    private final DroitsService droits;
    private final JournalAudit audit;
    private final String identifiant;
    private final String motDePasseInitial;

    public InitialisationAdministrateur(UtilisateurDepot utilisateurs, RoleDepot roles, DirectionDepot directions,
                                        AttributionRoleDepot attributions, PasswordEncoder encodeur,
                                        DroitsService droits, JournalAudit audit,
                                        @Value("${arca.admin-initial.identifiant:admin}") String identifiant,
                                        @Value("${arca.admin-initial.mot-de-passe:}") String motDePasseInitial) {
        this.utilisateurs = utilisateurs;
        this.roles = roles;
        this.directions = directions;
        this.attributions = attributions;
        this.encodeur = encodeur;
        this.droits = droits;
        this.audit = audit;
        this.identifiant = identifiant;
        this.motDePasseInitial = motDePasseInitial;
    }

    /** Crée le premier administrateur si la base n'a aucun compte et qu'un mot de passe initial est configuré. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (utilisateurs.count() > 0) {
            return;
        }
        if (motDePasseInitial == null || motDePasseInitial.isBlank()) {
            LOG.warn("Aucun compte n'existe. Définissez ARCA_ADMIN_MOT_DE_PASSE_INITIAL pour créer "
                    + "le premier administrateur « {} » au prochain démarrage.", identifiant);
            return;
        }
        Utilisateur admin = new Utilisateur(identifiant, "Plateforme", "Administrateur");
        admin.setFonction("Administrateur de la plateforme");
        admin.setDirection(directions.findByCode("DG").orElse(null));
        admin.setMotDePasseHash(encodeur.encode(motDePasseInitial));
        admin.setDoitChangerMotDePasse(true);
        utilisateurs.save(admin);

        AttributionRole attribution = new AttributionRole(admin,
                roles.findByCode("ADMIN_PLATEFORME").orElseThrow(), null, droits.aujourdhui());
        attribution.setMotif("Compte initial créé au premier démarrage");
        attributions.save(attribution);

        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.CREATION,
                        "Création du premier administrateur « " + identifiant + " »")
                .entite("utilisateur", admin.getId())
                .apres(Map.of("identifiant", identifiant, "role", "ADMIN_PLATEFORME"))
                .construire());
        LOG.info("Premier administrateur « {} » créé ; mot de passe provisoire à changer à la première connexion.",
                identifiant);
    }
}
