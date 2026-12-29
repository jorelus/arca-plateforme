package ht.arca.plateforme.socle;

import static ht.arca.plateforme.socle.domaine.TypeDirection.DIRECTION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Accueil de l'administrateur système : comptes à surveiller, rôles, double authentification. */
class TableauDeBordAdministrationTest extends TestSocleBase {

    Direction direction;
    Utilisateur admin;

    @BeforeEach
    void preparer() {
        direction = creerDirection("ADM", DIRECTION, dg());
        // Administrateur dont la portée se limite à une direction neuve : les chiffres ne dépendent
        // que des comptes créés par ce test.
        admin = compte("admin", false);
        attribuer(admin, "ADMIN_PLATEFORME", direction, LocalDate.now().minusDays(1), null);
    }

    private Utilisateur compte(String prefixe, boolean provisoire) {
        Utilisateur u = creerUtilisateur(identifiantUnique(prefixe), "MotDePasse-2026", provisoire);
        u.setDirection(direction);
        return utilisateurs.save(u);
    }

    @Test
    void lesComptesASurveillerDansLaPortee() throws Exception {
        Utilisateur nouveau = compte("nouveau", true);
        attribuer(nouveau, "AUDITEUR_INTERNE", direction, LocalDate.now().minusDays(1),
                LocalDate.now().plusDays(10));
        Utilisateur bloque = compte("bloque", false);
        bloque.setVerrouilleJusqua(horloge.instant().plus(Duration.ofMinutes(10)));
        bloque.setDerniereConnexion(horloge.instant().minus(Duration.ofDays(200)));
        utilisateurs.save(bloque);
        Utilisateur suspendu = compte("suspendu", false);
        suspendu.setStatut(StatutUtilisateur.SUSPENDU);
        utilisateurs.save(suspendu);
        // Hors portée : n'apparaît nulle part.
        creerUtilisateur(identifiantUnique("ailleurs"), "MotDePasse-2026", true);

        mvc.perform(get("/api/administration/tableau-de-bord").with(en(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actifs").value(3))
                .andExpect(jsonPath("$.suspendus").value(1))
                .andExpect(jsonPath("$.desactives").value(0))
                .andExpect(jsonPath("$.verrouilles.total").value(1))
                .andExpect(jsonPath("$.verrouilles.lignes[0].utilisateurId").value(bloque.getId()))
                .andExpect(jsonPath("$.motsDePasseProvisoires.total").value(1))
                .andExpect(jsonPath("$.motsDePasseProvisoires.lignes[0].utilisateurId").value(nouveau.getId()))
                .andExpect(jsonPath("$.jamaisConnectes.total").value(2))
                .andExpect(jsonPath("$.dormants.total").value(1))
                .andExpect(jsonPath("$.sansRole.total").value(1))
                .andExpect(jsonPath("$.sansRole.lignes[0].utilisateurId").value(bloque.getId()))
                .andExpect(jsonPath("$.rolesAEcheance.total").value(1))
                .andExpect(jsonPath("$.rolesAEcheance.lignes[0].utilisateurId").value(nouveau.getId()))
                .andExpect(jsonPath("$.administrateurs.length()").value(1))
                .andExpect(jsonPath("$.administrateurs[0].utilisateurId").value(admin.getId()))
                .andExpect(jsonPath("$.administrateurs[0].totpActif").value(false))
                .andExpect(jsonPath("$.titulairesParRole.length()").value(2));
    }

    @Test
    void lesRolesARevoirApresUneMutation() throws Exception {
        Utilisateur mute = compte("mute", false);
        attribuer(mute, "AUDITEUR_INTERNE", dg(), LocalDate.now().minusDays(1), null);
        mute.demanderRevueDesRoles(horloge.instant(), dg());
        utilisateurs.save(mute);
        // Sans rôle : rien à revoir.
        Utilisateur sansRole = compte("sansrole", false);
        sansRole.demanderRevueDesRoles(horloge.instant(), dg());
        utilisateurs.save(sansRole);

        mvc.perform(get("/api/administration/tableau-de-bord").with(en(admin)))
                .andExpect(jsonPath("$.rolesARevoir.total").value(1))
                .andExpect(jsonPath("$.rolesARevoir.lignes[0].utilisateurId").value(mute.getId()));
    }

    @Test
    void reserveAuxLecteursDesComptes() throws Exception {
        Utilisateur agent = compte("agent", false);
        mvc.perform(get("/api/administration/tableau-de-bord").with(en(agent)))
                .andExpect(status().isForbidden());
    }
}
