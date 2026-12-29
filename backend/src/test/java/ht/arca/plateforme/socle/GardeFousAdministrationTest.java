package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Garde-fous de l'administration (Orelus, 10 déc. 2026) : personne ne modifie ses propres rôles,
 * et la Direction générale et l'auditeur interne sont prévenus de chaque création de compte et de
 * chaque attribution ou prolongation de rôle.
 */
class GardeFousAdministrationTest extends TestSocleBase {

    @Autowired tools.jackson.databind.json.JsonMapper json;

    Utilisateur admin, autreAdmin, dgCompte, auditeur;
    Direction daf;

    @BeforeEach
    void preparer() {
        admin = administrateur();
        autreAdmin = administrateur();
        dgCompte = creerUtilisateur(identifiantUnique("dg"), "MotDePasse-2026", false);
        attribuer(dgCompte, "DIRECTION_GENERALE", null, LocalDate.now().minusDays(1), null);
        auditeur = creerUtilisateur(identifiantUnique("audit"), "MotDePasse-2026", false);
        attribuer(auditeur, "AUDITEUR_INTERNE", null, LocalDate.now().minusDays(1), null);
        daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder r, Utilisateur auteur, Object corps) throws Exception {
        return mvc.perform(r.with(en(auteur)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(corps)));
    }

    private long idRole(String code) {
        return roles.findByCode(code).map(Role::getId).orElseThrow();
    }

    private List<Map<String, Object>> notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT titre, message, lien FROM socle.notification WHERE destinataire_id = ? AND type = ? ORDER BY id")
                .params(u.getId(), type).query().listOfRows();
    }

    // ---- 1. Personne ne modifie ses propres rôles ------------------------------------------------

    @Test
    void unAdministrateurNeSAttribuePasDeRole() throws Exception {
        envoyer(post("/api/utilisateurs/" + admin.getId() + "/roles"), admin,
                Map.of("roleId", idRole("GESTIONNAIRE_STOCK"), "directionId", daf.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOI_MEME"));
        assertThat(attributions.historique(admin.getId())).extracting(a -> a.getRole().getCode())
                .containsExactly("ADMIN_PLATEFORME");

        avecDossier(admin);
        // Un autre administrateur le peut (et l'opération est alors visible du contrôle).
        envoyer(post("/api/utilisateurs/" + admin.getId() + "/roles"), autreAdmin,
                Map.of("roleId", idRole("AUDITEUR_INTERNE")))
                .andExpect(status().isCreated());
    }

    @Test
    void unAdministrateurNeProlongeNiNeRetireSesPropresRoles() throws Exception {
        AttributionRole interim = attribuer(admin, "AUDITEUR_INTERNE", null, LocalDate.now().minusDays(1),
                LocalDate.now().plusDays(5));
        String base = "/api/utilisateurs/" + admin.getId() + "/roles/" + interim.getId();

        envoyer(put(base + "/date-fin"), admin, Map.of("dateFin", LocalDate.now().plusYears(1).toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOI_MEME"));
        envoyer(post(base + "/retrait"), admin, Map.of("motif", "essai"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOI_MEME"));
        AttributionRole recharge = attributions.findById(interim.getId()).orElseThrow();
        assertThat(recharge.getDateFin()).isEqualTo(LocalDate.now().plusDays(5));
        assertThat(recharge.estRetiree()).isFalse();

        envoyer(post(base + "/retrait"), autreAdmin, Map.of("motif", "Fin de l'intérim"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retiree").value(true));
    }

    @Test
    void onNeModifiePasLesPermissionsDUnRoleQuOnDetient() throws Exception {
        // Rôle personnalisé, détenu par un administrateur (cas à éviter, mais possible).
        String corps = envoyer(post("/api/roles"), autreAdmin, Map.of("code", "TEST_" + System.nanoTime(),
                "libelle", "Rôle d'essai", "module", "SOCLE"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long roleId = ((Number) JsonPath.read(corps, "$.id")).longValue();
        String code = JsonPath.read(corps, "$.code");
        attribuer(admin, code, null, LocalDate.now().minusDays(1), null);
        long lireJournal = jdbc.sql("SELECT id FROM socle.permission WHERE code = 'SOCLE_AUDIT_LIRE'")
                .query(Long.class).single();

        envoyer(put("/api/roles/" + roleId), admin, Map.of("libelle", "Rôle d'essai", "permissionIds", List.of(lireJournal),
                "version", 0))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOI_MEME"));
        // Le libellé seul peut changer ; un administrateur qui ne détient pas le rôle peut tout changer.
        envoyer(put("/api/roles/" + roleId), admin, Map.of("libelle", "Rôle d'essai renommé", "version", 0))
                .andExpect(status().isOk());
        envoyer(put("/api/roles/" + roleId), autreAdmin, Map.of("libelle", "Rôle d'essai renommé",
                "permissionIds", List.of(lireJournal), "version", 1))
                .andExpect(status().isOk());
    }

    // ---- 2. Alerte à la Direction générale et à l'auditeur interne -------------------------------

    @Test
    void laCreationDUnCompteEtSesRolesPreviennentLaDGEtLAuditeur() throws Exception {
        String identifiant = identifiantUnique("mpierre");
        envoyer(post("/api/rh/comptes/agents/" + dossierSansCompte("Pierre", "Marie", daf)), admin,
                Map.of("identifiant", identifiant)).andExpect(status().isCreated());
        long id = utilisateurs.trouverParIdentifiant(identifiant).orElseThrow().getId();
        envoyer(post("/api/utilisateurs/" + id + "/roles"), admin,
                Map.of("roleId", idRole("CHEF_SERVICE"), "directionId", daf.getId())).andExpect(status().isCreated());

        for (Utilisateur controle : List.of(dgCompte, auditeur)) {
            List<Map<String, Object>> creation = notifications(controle, "CONTROLE_COMPTE_CREE");
            assertThat(creation).hasSize(1);
            assertThat((String) creation.get(0).get("message"))
                    .contains(admin.getIdentifiant()).contains(identifiant).contains(daf.getLibelle());
            List<Map<String, Object>> role = notifications(controle, "CONTROLE_ROLE_ATTRIBUE");
            assertThat(role).hasSize(1);
            assertThat((String) role.get(0).get("message")).contains("Chef de service").contains(identifiant);
        }
        // L'auditeur peut ouvrir la fiche ; la Direction générale, sans droit sur les comptes, n'a pas de lien.
        assertThat(notifications(auditeur, "CONTROLE_COMPTE_CREE").get(0).get("lien"))
                .isEqualTo("/administration/comptes/" + id);
        assertThat(notifications(dgCompte, "CONTROLE_COMPTE_CREE").get(0).get("lien")).isNull();
        // L'auteur ne se prévient pas lui-même ; le journal garde la trace, comme avant.
        assertThat(notifications(admin, "CONTROLE_COMPTE_CREE")).isEmpty();
        assertThat(compterAudit(admin.getIdentifiant(), "CREATION", "SUCCES")).isEqualTo(1);
        assertThat(compterAudit(admin.getIdentifiant(), "ATTRIBUTION_ROLE", "SUCCES")).isEqualTo(1);
    }

    @Test
    void lAttributionEtLaProlongationDUnRolePreviennentLaDGEtLAuditeur() throws Exception {
        Utilisateur agent = avecDossier(creerUtilisateur(identifiantUnique("agent"), "MotDePasse-2026", false));
        String corps = envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles"), admin,
                Map.of("roleId", idRole("DIRECTEUR"), "directionId", daf.getId(),
                        "dateFin", LocalDate.now().plusDays(10).toString(), "motif", "Intérim"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long attribution = ((Number) JsonPath.read(corps, "$.id")).longValue();
        assertThat(notifications(dgCompte, "CONTROLE_ROLE_ATTRIBUE")).hasSize(1);
        assertThat(notifications(auditeur, "CONTROLE_ROLE_ATTRIBUE")).hasSize(1);

        String url = "/api/utilisateurs/" + agent.getId() + "/roles/" + attribution + "/date-fin";
        // Raccourcir n'alerte pas : on retire du pouvoir.
        envoyer(put(url), admin, Map.of("dateFin", LocalDate.now().plusDays(3).toString())).andExpect(status().isOk());
        assertThat(notifications(auditeur, "CONTROLE_ROLE_PROLONGE")).isEmpty();
        // Prolonger, ou supprimer la date de fin, alerte.
        envoyer(put(url), admin, Map.of("dateFin", LocalDate.now().plusMonths(6).toString())).andExpect(status().isOk());
        assertThat(notifications(dgCompte, "CONTROLE_ROLE_PROLONGE")).hasSize(1);
        assertThat(notifications(auditeur, "CONTROLE_ROLE_PROLONGE")).hasSize(1);
        assertThat(notifications(admin, "CONTROLE_ROLE_PROLONGE")).isEmpty();
    }

    @Test
    void unDGOuUnAuditeurSuspenduNEstPasPrevenu() throws Exception {
        jdbc.sql("UPDATE socle.utilisateur SET statut = 'SUSPENDU' WHERE id = ?").param(auditeur.getId()).update();
        Utilisateur agent = avecDossier(creerUtilisateur(identifiantUnique("agent"), "MotDePasse-2026", false));
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles"), admin,
                Map.of("roleId", idRole("DEMANDEUR_FOURNITURES"), "directionId", daf.getId()))
                .andExpect(status().isCreated());
        assertThat(notifications(auditeur, "CONTROLE_ROLE_ATTRIBUE")).isEmpty();
        assertThat(notifications(dgCompte, "CONTROLE_ROLE_ATTRIBUE")).hasSize(1);
    }
}
