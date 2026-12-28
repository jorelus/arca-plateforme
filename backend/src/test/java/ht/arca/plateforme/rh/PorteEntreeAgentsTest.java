package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/** Le dossier du personnel est la porte d'entrée de tout agent (Orelus, 28 déc. 2026). */
class PorteEntreeAgentsTest extends TestRhBase {

    Utilisateur rh;
    Utilisateur admin;

    @BeforeEach
    void preparer() {
        organigramme();
        rh = avecRole("rh", "DIRECTEUR_RH", null);
        admin = avecRole("adm", "ADMIN_PLATEFORME", null);
    }

    private long idRole(String code) {
        return roles.findByCode(code).orElseThrow().getId();
    }

    private Map<String, Object> compteALaMain(String identifiant) {
        return Map.of("identifiant", identifiant, "nom", "Pierre", "prenom", "Marie", "directionId", drh.getId());
    }

    private Map<String, Object> entite(Direction d, Long responsableId) {
        Direction aJour = directions.findById(d.getId()).orElseThrow();
        Map<String, Object> m = new HashMap<>();
        m.put("code", aJour.getCode());
        m.put("libelle", aJour.getLibelle());
        m.put("type", aJour.getType().name());
        m.put("parentId", dg().getId());
        m.put("responsableId", responsableId);
        m.put("version", aJour.getVersion());
        return m;
    }

    @Test
    void aucun_compte_ne_s_ouvre_sans_dossier() throws Exception {
        String identifiant = identifiantUnique("direct");
        envoyer(admin, "/api/utilisateurs", compteALaMain(identifiant))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DOSSIER_REQUIS"));
        assertThat(utilisateurs.trouverParIdentifiant(identifiant)).isEmpty();
        mvc.perform(get("/api/utilisateurs/mise-en-service").with(en(admin)))
                .andExpect(jsonPath("$.sansDossierPermis").value(false));
    }

    @Test
    void un_ancien_compte_sans_dossier_garde_ses_roles_mais_n_en_recoit_plus_avant_d_etre_relie() throws Exception {
        Utilisateur ancien = avecRole("ancien", "AUDITEUR_INTERNE", null);
        mvc.perform(get("/api/utilisateurs").with(en(ancien))).andExpect(status().isOk());

        Map<String, Object> role = Map.of("roleId", idRole("CHEF_SERVICE"), "directionId", comptabilite.getId());
        envoyer(admin, "/api/utilisateurs/" + ancien.getId() + "/roles", role)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DOSSIER_REQUIS"));

        long dossier = creerDossier(rh, comptabilite);
        remplacer(rh, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", ancien.getId()))
                .andExpect(status().isOk());
        envoyer(admin, "/api/utilisateurs/" + ancien.getId() + "/roles", role).andExpect(status().isCreated());
    }

    @Test
    void un_nouveau_responsable_a_un_dossier_celui_en_place_reste() throws Exception {
        Utilisateur sansDossier = agent("chef", da);
        String url = "/api/directions/" + da.getId();
        remplacer(admin, url, entite(da, sansDossier.getId()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DOSSIER_REQUIS"));

        // Désigné avant la règle : modifier l'entité ne le remet pas en cause.
        jdbc.sql("UPDATE socle.direction SET responsable_id = ? WHERE id = ?")
                .params(sansDossier.getId(), da.getId()).update();
        remplacer(admin, url, entite(da, sansDossier.getId())).andExpect(status().isOk());

        remplacer(admin, url, entite(da, avecDossier(agent("dir", da)).getId())).andExpect(status().isOk());
    }

    @Test
    void les_comptes_a_regulariser_sont_listes_sans_les_comptes_techniques() throws Exception {
        Utilisateur local = avecRole("rh-local", "DIRECTEUR_RH", comptabilite);
        Utilisateur ancien = agent("ancien", comptabilite);
        avecDossier(agent("relie", comptabilite));
        Utilisateur demo = creerUtilisateur("demo." + identifiantUnique("x"), "MotDePasse-2026", false);
        demo.setDirection(comptabilite);
        utilisateurs.save(demo);

        // Le gestionnaire local n'a pas de dossier non plus : lui et l'ancien compte, personne d'autre.
        mvc.perform(get("/api/rh/tableau-de-bord").with(en(local))).andExpect(status().isOk())
                .andExpect(jsonPath("$.comptesSansDossier.total").value(2))
                .andExpect(jsonPath("$.comptesSansDossier.lignes[?(@.detail == '" + ancien.getIdentifiant() + "')]").isNotEmpty());
        // Un compte de démonstration reçoit un rôle sans dossier.
        envoyer(admin, "/api/utilisateurs/" + demo.getId() + "/roles", Map.of("roleId", idRole("CHEF_SERVICE"),
                "directionId", comptabilite.getId())).andExpect(status().isCreated());
    }

    /** Base neuve : l'administrateur ouvre le compte de la RH, puis la règle s'applique à tous. */
    @Test
    @Transactional
    void a_la_mise_en_service_le_premier_compte_rh_s_ouvre_sans_dossier() throws Exception {
        // Vide les dossiers le temps du test (annulé à la fin), sans déclencheurs ni clés étrangères.
        jdbc.sql("SET LOCAL session_replication_role = replica").update();
        jdbc.sql("DELETE FROM rh.agent").update();
        jdbc.sql("SET LOCAL session_replication_role = origin").update();
        jdbc.sql("""
                UPDATE socle.utilisateur_role SET retiree_le = now() WHERE retiree_le IS NULL AND role_id IN (
                    SELECT rp.role_id FROM socle.role_permission rp JOIN socle.permission p ON p.id = rp.permission_id
                    WHERE p.code = 'RH_DOSSIER_GERER')""").update();
        mvc.perform(get("/api/utilisateurs/mise-en-service").with(en(admin)))
                .andExpect(jsonPath("$.sansDossierPermis").value(true));

        String premier = identifiantUnique("drh");
        envoyer(admin, "/api/utilisateurs", compteALaMain(premier)).andExpect(status().isCreated());
        Long id = utilisateurs.trouverParIdentifiant(premier).orElseThrow().getId();
        envoyer(admin, "/api/utilisateurs/" + id + "/roles", Map.of("roleId", idRole("DIRECTEUR_RH")))
                .andExpect(status().isCreated());

        // La RH peut désormais enregistrer les dossiers : plus aucun compte sans dossier.
        envoyer(admin, "/api/utilisateurs", compteALaMain(identifiantUnique("suivant")))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DOSSIER_REQUIS"));
    }
}
