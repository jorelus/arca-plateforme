package ht.arca.plateforme.patrimoine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Affectations (INF-02, RG-22, RG-25) et biens à rendre au départ (INF-08, RG-26). */
class AffectationsTest extends TestPatrimoineBase {

    Utilisateur rh;
    Utilisateur employe;
    long dossier;

    @BeforeEach
    void preparer() throws Exception {
        organigrammePatrimoine();
        rh = avecRole("rh", "GESTIONNAIRE_RH", null);
        employe = agent("employe", comptabilite);
        dossier = creerDossier(rh, comptabilite);
        remplacer(rh, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", employe.getId()))
                .andExpect(status().isOk());
    }

    @Test
    void unBienNaQuUneAffectationEnCoursEtGardeSonHistorique() throws Exception {
        long ordinateur = creerBien(parcInfo, "INF");
        long premiere = affecterAgent(parcInfo, ordinateur, dossier);
        envoyer(parcInfo, "/api/patrimoine/biens/" + ordinateur + "/affectations",
                Map.of("type", "DIRECTION", "beneficiaireId", comptabilite.getId()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_AFFECTE"));

        envoyer(parcInfo, "/api/patrimoine/affectations/" + premiere + "/restitution", Map.of("observations", "Rendu en bon état"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dateFin").exists());
        envoyer(parcInfo, "/api/patrimoine/affectations/" + premiere + "/restitution", Map.of())
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_RESTITUE"));
        envoyer(parcInfo, "/api/patrimoine/biens/" + ordinateur + "/affectations",
                Map.of("type", "DIRECTION", "beneficiaireId", comptabilite.getId()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.beneficiaire").value(comptabilite.getLibelle()));

        mvc.perform(get("/api/patrimoine/biens/" + ordinateur).with(en(parcInfo)))
                .andExpect(jsonPath("$.historique.length()").value(2))
                .andExpect(jsonPath("$.affectationEnCours.type").value("DIRECTION"));
    }

    @Test
    void lAgentVoitSesBiensEtEstPrevenu() throws Exception {
        long ordinateur = creerBien(parcInfo, "INF");
        long bureau = creerBien(patrimoine, "MOB");
        affecterAgent(parcInfo, ordinateur, dossier);
        affecterAgent(patrimoine, bureau, dossier);

        mvc.perform(get("/api/patrimoine/mes-biens").with(en(employe)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/patrimoine/mes-biens").with(en(agent("autre", comptabilite))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertThat(jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'BIEN_AFFECTE'")
                .params(employe.getId()).query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void unBienSAffecteAussiAUnLieu() throws Exception {
        String r = envoyer(patrimoine, "/api/patrimoine/lieux",
                Map.of("libelle", "Salle de réunion " + System.nanoTime(), "batiment", "Siège", "etage", "2e"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long salle = ((Number) JsonPath.read(r, "$.id")).longValue();
        long table = creerBien(patrimoine, "MOB");
        envoyer(patrimoine, "/api/patrimoine/biens/" + table + "/affectations", Map.of("type", "LIEU", "beneficiaireId", salle))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.type").value("LIEU"));
    }

    @Test
    void leDepartNeSeClotQuApresLaRestitutionDesBiens() throws Exception {
        long ordinateur = creerBien(parcInfo, "INF");
        long affectation = affecterAgent(parcInfo, ordinateur, dossier);
        envoyer(rh, "/api/rh/agents/" + dossier + "/depart", Map.of("date", "2026-12-31", "motif", "RETRAITE"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/rh/agents/" + dossier + "/depart/biens").with(en(rh)))
                .andExpect(jsonPath("$[0].module").value("PATRIMOINE"))
                .andExpect(jsonPath("$[0].libelle").value("Ordinateur portable Dell Latitude 5440"));
        envoyer(rh, "/api/rh/agents/" + dossier + "/depart/cloture", Map.of())
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("BIENS_NON_RESTITUES"));
        // Un agent en partance ne reçoit plus de bien.
        envoyer(patrimoine, "/api/patrimoine/biens/" + creerBien(patrimoine, "MOB") + "/affectations",
                Map.of("type", "AGENT", "beneficiaireId", dossier))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("AGENT_EN_DEPART"));

        envoyer(parcInfo, "/api/patrimoine/affectations/" + affectation + "/restitution", Map.of()).andExpect(status().isOk());
        envoyer(rh, "/api/rh/agents/" + dossier + "/depart/cloture", Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.agent.statut").value("SORTI"));
    }

    @Test
    void leGestionnaireChercheLAgentAQuiConfierUnBien() throws Exception {
        mvc.perform(get("/api/patrimoine/agents").param("q", "Pierre").with(en(parcInfo)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].matricule").exists())
                .andExpect(jsonPath("$[0].nomComplet").exists());
    }
}
