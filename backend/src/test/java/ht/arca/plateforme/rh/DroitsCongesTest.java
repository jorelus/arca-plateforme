package ht.arca.plateforme.rh;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Droits à congé selon le statut et l'ancienneté, plafonds et imputations (décret de 2005, art. 107 à 126). */
class DroitsCongesTest extends TestRhBase {

    Utilisateur rh;

    @BeforeEach
    void preparer() throws Exception {
        fixerLeJourDesConges();
        organigramme();
        rh = avecRole("rh", "DIRECTEUR_RH", null);
    }

    private long type(String code) {
        return jdbc.sql("SELECT id FROM rh.type_conge WHERE code = ?").params(code).query(Long.class).single();
    }

    private long agent(String statut, String entree) throws Exception {
        Map<String, Object> m = saisieAgent(comptabilite);
        m.put("statutEmploi", statut);
        m.put("dateEntree", entree);
        String r = envoyer(rh, "/api/rh/agents", m).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(r, "$.agent.id")).longValue();
    }

    private ResultActions simuler(long agent, String code, String debut, String fin) throws Exception {
        return envoyer(rh, "/api/rh/conges/simulation",
                Map.of("agentId", agent, "typeId", type(code), "dateDebut", debut, "dateFin", fin));
    }

    private ResultActions demander(long agent, String code, String debut, String fin) throws Exception {
        Map<String, Object> m = new HashMap<>(Map.of("agentId", agent, "typeId", type(code), "dateDebut", debut,
                "dateFin", fin));
        m.put("pieceJointeId", justificatif(rh, agent));
        m.put("signature", "MotDePasse-2026");
        return envoyer(rh, "/api/rh/conges", m);
    }

    @Test
    void le_conge_annuel_depend_du_statut_et_des_annees_de_service() throws Exception {
        // Exercice 2026-2027, ouvert le 1er octobre 2026 : années accomplies à cette date.
        simuler(agent("FONCTIONNAIRE", "2024-10-01"), "ANNUEL", "2027-03-01", "2027-03-05")
                .andExpect(status().isOk()).andExpect(jsonPath("$.solde.acquis").value(15));
        simuler(agent("FONCTIONNAIRE", "2020-10-01"), "ANNUEL", "2027-03-01", "2027-03-05")
                .andExpect(jsonPath("$.solde.acquis").value(20));
        simuler(agent("FONCTIONNAIRE", "2015-10-01"), "ANNUEL", "2027-03-01", "2027-03-05")
                .andExpect(jsonPath("$.solde.acquis").value(25));
        // Même échelle pour les contractuels.
        simuler(agent("CONTRACTUEL", "2018-10-01"), "ANNUEL", "2027-03-01", "2027-03-05")
                .andExpect(jsonPath("$.solde.acquis").value(20));
        // Le stagiaire n'a pas de congé annuel, mais garde le congé de maladie.
        long stagiaire = agent("STAGIAIRE", "2026-09-01");
        simuler(stagiaire, "ANNUEL", "2027-03-01", "2027-03-05").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SANS_DROIT"));
        simuler(stagiaire, "MALADIE", "2027-03-01", "2027-03-05").andExpect(status().isOk());
    }

    @Test
    void la_drh_modifie_l_echelle_dans_les_parametres() throws Exception {
        // Statut et seuil propres au test : l'échelle est partagée par toute la base de test.
        long agent = agent("AUTRE", "2018-10-01");
        String r = remplacer(rh, "/api/rh/conges/droits", Map.of("typeId", type("ANNUEL"), "statutEmploi", "AUTRE",
                "anneesMin", 7, "jours", 18)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long ligne = ((Number) JsonPath.read(r, "$.id")).longValue();
        try {
            simuler(agent, "ANNUEL", "2027-03-01", "2027-03-05").andExpect(jsonPath("$.solde.acquis").value(18));
            Utilisateur chef = avecRole("chef", "CHEF_SERVICE", comptabilite);
            remplacer(chef, "/api/rh/conges/droits", Map.of("typeId", type("ANNUEL"), "statutEmploi", "AUTRE",
                    "anneesMin", 7, "jours", 30)).andExpect(status().isForbidden());
            // La ligne se modifie en place : seuil et jours.
            remplacer(rh, "/api/rh/conges/droits/" + ligne, Map.of("typeId", type("ANNUEL"), "statutEmploi", "AUTRE",
                    "anneesMin", 6, "jours", 19)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(ligne)).andExpect(jsonPath("$.anneesMin").value(6));
            simuler(agent, "ANNUEL", "2027-03-01", "2027-03-05").andExpect(jsonPath("$.solde.acquis").value(19));
            remplacer(chef, "/api/rh/conges/droits/" + ligne, Map.of("typeId", type("ANNUEL"), "statutEmploi", "AUTRE",
                    "anneesMin", 6, "jours", 30)).andExpect(status().isForbidden());
        } finally {
            mvc.perform(delete("/api/rh/conges/droits/" + ligne).with(en(rh)).with(csrf()))
                    .andExpect(status().isNoContent());
        }
        simuler(agent, "ANNUEL", "2027-03-01", "2027-03-05").andExpect(jsonPath("$.solde.acquis").value(15));
    }

    @Test
    void un_conge_a_cheval_sur_deux_exercices_est_signale() throws Exception {
        long agent = agent("FONCTIONNAIRE", "2015-10-01");
        // Du lundi 27 sept. au mardi 5 oct. 2027 : 4 jours sur 2026-2027, 3 sur 2027-2028.
        simuler(agent, "ANNUEL", "2027-09-27", "2027-10-05").andExpect(status().isOk())
                .andExpect(jsonPath("$.exercice").value(2026))
                .andExpect(jsonPath("$.joursOuvrables").value(7))
                .andExpect(jsonPath("$.chevauchement.exerciceDebut").value("2026-2027"))
                .andExpect(jsonPath("$.chevauchement.joursExerciceDebut").value(4))
                .andExpect(jsonPath("$.chevauchement.exerciceSuivant").value("2027-2028"))
                .andExpect(jsonPath("$.chevauchement.joursExerciceSuivant").value(3));
        simuler(agent, "ANNUEL", "2027-03-01", "2027-03-05").andExpect(jsonPath("$.chevauchement").doesNotExist());

        // La demande déduit 4 jours de 2026-2027 et 3 de 2027-2028.
        demander(agent, "ANNUEL", "2027-09-27", "2027-10-05").andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.chevauchement.joursExerciceSuivant").value(3));
        mvc.perform(get("/api/rh/agents/" + agent + "/soldes").param("exercice", "2026").with(en(rh)))
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].enAttente").value(4));
        mvc.perform(get("/api/rh/agents/" + agent + "/soldes").param("exercice", "2027").with(en(rh)))
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].enAttente").value(3));
    }

    @Test
    void sans_jours_sur_l_exercice_qui_finit_la_difference_est_prise_sur_le_suivant() throws Exception {
        long agent = agent("FONCTIONNAIRE", "2015-10-01");
        // La DRH ne lui laisse que 2 jours sur 2026-2027.
        remplacer(rh, "/api/rh/agents/" + agent + "/soldes", Map.of("typeId", type("ANNUEL"), "exercice", 2026,
                "joursAcquis", 2, "joursReport", 0)).andExpect(status().isOk());
        // 4 jours tombent en 2026-2027 mais 2 seulement y restent : 2 + 3 = 5 jours sur 2027-2028.
        simuler(agent, "ANNUEL", "2027-09-27", "2027-10-05").andExpect(status().isOk())
                .andExpect(jsonPath("$.chevauchement.joursExerciceDebut").value(2))
                .andExpect(jsonPath("$.chevauchement.joursExerciceSuivant").value(5));
    }

    @Test
    void la_drh_reprend_les_soldes_avec_les_jours_pris_hors_siga() throws Exception {
        long agent = agent("FONCTIONNAIRE", "2015-10-01");
        // Avant SIGA, l'agent a pris tout 2025-2026 et 5 jours de 2026-2027.
        remplacer(rh, "/api/rh/soldes/reprise", Map.of("exercice", 2026, "lignes", List.of(Map.of("agentId", agent,
                "joursAcquis", 25, "joursReport", 0, "joursPrisHorsSiga", 5)))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.agentId == " + agent + ")].saisi").value(true));
        mvc.perform(get("/api/rh/agents/" + agent + "/soldes").param("exercice", "2026").with(en(rh)))
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].prisHorsSiga").value(5))
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].pris").value(5))
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].restant").value(20));
        // Les 20 jours non pris se reportent sur 2027-2028.
        mvc.perform(get("/api/rh/agents/" + agent + "/soldes").param("exercice", "2027").with(en(rh)))
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].report").value(20));
        mvc.perform(get("/api/rh/soldes/reprise").param("exercice", "2026").with(en(rh))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.agentId == " + agent + ")].solde.restant").value(20));
        Utilisateur chef = avecRole("chef", "CHEF_SERVICE", comptabilite);
        mvc.perform(get("/api/rh/soldes/reprise").with(en(chef))).andExpect(status().isForbidden());
    }

    @Test
    void la_drh_modifie_un_jour_ferie() throws Exception {
        String r = envoyer(rh, "/api/rh/conges/jours-feries", Map.of("date", "2031-06-10", "libelle", "Fête à corriger"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(r, "$.id")).longValue();
        try {
            remplacer(rh, "/api/rh/conges/jours-feries/" + id, Map.of("date", "2031-06-11", "libelle", "Fête corrigée"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.date").value("2031-06-11"))
                    .andExpect(jsonPath("$.libelle").value("Fête corrigée"));
            // Le 1er janvier est déjà férié.
            remplacer(rh, "/api/rh/conges/jours-feries/" + id, Map.of("date", "2027-01-01", "libelle", "Doublon"))
                    .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_FERIE"));
        } finally {
            mvc.perform(delete("/api/rh/conges/jours-feries/" + id).with(en(rh)).with(csrf()))
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    void les_conges_plafonnes_par_demande_et_par_exercice() throws Exception {
        long agent = agent("FONCTIONNAIRE", "2024-10-01");
        // Paternité : 5 jours ouvrables (art. 122.1).
        simuler(agent, "PATERNITE", "2027-03-01", "2027-03-08").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PLAFOND_DEPASSE"));
        simuler(agent, "PATERNITE", "2027-03-01", "2027-03-05").andExpect(status().isOk());
        // Maladie : 22 jours ouvrables par exercice (art. 120), demandes en cours comprises.
        demander(agent, "MALADIE", "2027-04-05", "2027-04-23").andExpect(status().isCreated());
        demander(agent, "MALADIE", "2027-05-03", "2027-05-14").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PLAFOND_DEPASSE"));
    }

    @Test
    void l_autorisation_d_absence_se_deduit_du_conge_annuel() throws Exception {
        long agent = agent("FONCTIONNAIRE", "2024-10-01");
        demander(agent, "EXCEPTIONNEL", "2027-03-01", "2027-03-02").andExpect(status().isCreated())
                .andExpect(jsonPath("$.solde.type").value("Congé annuel"))
                .andExpect(jsonPath("$.solde.enAttente").value(2));
        simuler(agent, "ANNUEL", "2027-03-08", "2027-03-12").andExpect(jsonPath("$.solde.enAttente").value(2));
    }
}
