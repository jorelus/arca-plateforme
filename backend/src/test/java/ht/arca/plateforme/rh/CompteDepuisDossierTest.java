package ht.arca.plateforme.rh;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Saisie unique (Orelus, 14 déc.) : le compte reprend la fiche du dossier du personnel, qui reste la référence. */
class CompteDepuisDossierTest extends TestRhBase {

    Utilisateur rh;
    Utilisateur admin;

    @BeforeEach
    void preparer() {
        organigramme();
        rh = avecRole("rh", "DIRECTEUR_RH", null);
        admin = avecRole("adm", "ADMIN_PLATEFORME", null);
    }

    @Test
    void l_administrateur_ouvre_le_compte_depuis_le_dossier_et_la_rh_le_tient_a_jour() throws Exception {
        long agentId = creerDossier(rh, comptabilite);
        String matricule = JsonPath.read(mvc.perform(get("/api/rh/agents/" + agentId).with(en(rh)))
                .andReturn().getResponse().getContentAsString(), "$.agent.matricule");

        mvc.perform(get("/api/rh/comptes/agents-sans-compte").with(en(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + agentId + ")].poste").value("Comptable"));
        mvc.perform(get("/api/rh/comptes/agents-sans-compte").with(en(rh))).andExpect(status().isForbidden());

        String identifiant = "a" + UUID.randomUUID().toString().substring(0, 8);
        String r = envoyer(admin, "/api/rh/comptes/agents/" + agentId, Map.of("identifiant", identifiant))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.motDePasseProvisoire").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        long utilisateurId = ((Number) JsonPath.read(r, "$.utilisateurId")).longValue();
        envoyer(admin, "/api/rh/comptes/agents/" + agentId, Map.of("identifiant", identifiant + "b"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("COMPTE_DEJA_RELIE"));

        String compte = mvc.perform(get("/api/utilisateurs/" + utilisateurId).with(en(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.nom").value("Pierre"))
                .andExpect(jsonPath("$.utilisateur.fonction").value("Comptable"))
                .andExpect(jsonPath("$.utilisateur.directionId").value(comptabilite.getId().intValue()))
                .andExpect(jsonPath("$.utilisateur.dossierPersonnel").value(matricule))
                .andReturn().getResponse().getContentAsString();

        // L'administrateur ne retouche pas ce que tient le dossier.
        Map<String, Object> fiche = new HashMap<>();
        fiche.put("nom", "Pierre");
        fiche.put("prenom", "Marie");
        fiche.put("fonction", "Autre fonction");
        fiche.put("telephone", JsonPath.read(compte, "$.utilisateur.telephone"));
        fiche.put("directionId", comptabilite.getId());
        fiche.put("version", JsonPath.read(compte, "$.utilisateur.version"));
        remplacer(admin, "/api/utilisateurs/" + utilisateurId, fiche)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("FICHE_DU_DOSSIER"));

        // La RH change le poste et le rattachement : le compte suit.
        String dossier = mvc.perform(get("/api/rh/agents/" + agentId).with(en(rh))).andReturn().getResponse().getContentAsString();
        Map<String, Object> s = saisieAgent(da);
        s.remove("matricule");
        s.put("poste", "Chef comptable");
        remplacer(rh, "/api/rh/agents/" + agentId + "?version=" + JsonPath.read(dossier, "$.agent.version"), s)
                .andExpect(status().isOk());
        mvc.perform(get("/api/utilisateurs/" + utilisateurId).with(en(admin)))
                .andExpect(jsonPath("$.utilisateur.fonction").value("Chef comptable"))
                .andExpect(jsonPath("$.utilisateur.directionId").value(da.getId().intValue()));

        mvc.perform(get("/api/rh/comptes/agents-sans-compte").with(en(admin)))
                .andExpect(jsonPath("$[?(@.id == " + agentId + ")].id").isEmpty());
    }

    @Test
    void l_administrateur_change_le_poste_et_le_dossier_suit() throws Exception {
        long agentId = creerDossier(rh, comptabilite);
        String identifiant = "a" + UUID.randomUUID().toString().substring(0, 8);
        String r = envoyer(admin, "/api/rh/comptes/agents/" + agentId, Map.of("identifiant", identifiant))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long utilisateurId = ((Number) JsonPath.read(r, "$.utilisateurId")).longValue();
        String compte = mvc.perform(get("/api/utilisateurs/" + utilisateurId).with(en(admin)))
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> d = new HashMap<>();
        d.put("fonction", "Chef comptable");
        d.put("version", JsonPath.read(compte, "$.utilisateur.version"));
        remplacer(rh, "/api/utilisateurs/" + utilisateurId + "/fonction", d).andExpect(status().isForbidden());
        remplacer(admin, "/api/utilisateurs/" + utilisateurId + "/fonction", d)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fonction").value("Chef comptable"))
                .andExpect(jsonPath("$.dossierPersonnel").isNotEmpty());

        // Le dossier du personnel porte le nouveau poste : les deux restent d'accord.
        mvc.perform(get("/api/rh/agents/" + agentId).with(en(rh)))
                .andExpect(jsonPath("$.agent.poste").value("Chef comptable"));

        d.put("fonction", " ");
        remplacer(admin, "/api/utilisateurs/" + utilisateurId + "/fonction", d)
                .andExpect(status().isBadRequest());
    }

    @Test
    void l_administrateur_change_son_propre_poste() throws Exception {
        Map<String, Object> d = new HashMap<>();
        d.put("fonction", "Administrateur système");
        String moi = mvc.perform(get("/api/utilisateurs/" + admin.getId()).with(en(admin)))
                .andReturn().getResponse().getContentAsString();
        d.put("version", JsonPath.read(moi, "$.utilisateur.version"));
        remplacer(admin, "/api/utilisateurs/" + admin.getId() + "/fonction", d)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fonction").value("Administrateur système"));
    }

    @Test
    void la_photo_du_dossier_est_celle_du_compte() throws Exception {
        long agentId = creerDossier(rh, comptabilite);
        mvc.perform(multipart("/api/rh/agents/" + agentId + "/photo")
                        .file(new MockMultipartFile("fichier", "photo.png", "image/png", DossierCompletTest.PNG))
                        .with(en(rh)).with(csrf()))
                .andExpect(status().isNoContent());
        String r = envoyer(admin, "/api/rh/comptes/agents/" + agentId,
                Map.of("identifiant", "p" + UUID.randomUUID().toString().substring(0, 8)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long utilisateurId = ((Number) JsonPath.read(r, "$.utilisateurId")).longValue();
        mvc.perform(get("/api/utilisateurs/" + utilisateurId + "/photo").with(en(admin)))
                .andExpect(status().isOk()).andExpect(content().bytes(DossierCompletTest.PNG));

        // La RH change ou retire la photo : le compte suit.
        byte[] autre = DossierCompletTest.PNG.clone();
        autre[autre.length - 1] = 7;
        mvc.perform(multipart("/api/rh/agents/" + agentId + "/photo")
                        .file(new MockMultipartFile("fichier", "photo.png", "image/png", autre))
                        .with(en(rh)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/utilisateurs/" + utilisateurId + "/photo").with(en(admin)))
                .andExpect(content().bytes(autre));
        mvc.perform(delete("/api/rh/agents/" + agentId + "/photo").with(en(rh)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/utilisateurs/" + utilisateurId + "/photo").with(en(admin)))
                .andExpect(status().isNotFound());
    }
}
