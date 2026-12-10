package ht.arca.plateforme.agrement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Registre des compagnies : CER-03, RG-08, RG-09, D-26, cloisonnement et traçabilité. */
class CompagniesTest extends TestAgrementBase {

    @Test
    void lAgentEnregistreUneCompagnieApprouveeAvecSaDecision() throws Exception {
        long id = enregistrer("Alliance " + suffixe + " S.A.", "ASSUREUR");
        lire(mvc.perform(get("/api/agrement/compagnies/" + id).with(en(agent))));
        mvc.perform(get("/api/agrement/compagnies/" + id).with(en(agent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compagnie.nomNormalise").value("ALLIANCE " + suffixe))
                .andExpect(jsonPath("$.compagnie.statut").value("AGREEE"))
                .andExpect(jsonPath("$.compagnie.directionId").value(dca.getId()))
                .andExpect(jsonPath("$.approbationEnVigueur.reference").value("DEC-" + suffixe))
                .andExpect(jsonPath("$.actions[0]").value("MODIFIER"));
    }

    @Test
    void sansDecisionDApprobationRienNEstEnregistre() throws Exception {
        envoyer(agent, "/api/agrement/compagnies", Map.of("compagnie", compagnie("Sans décision " + suffixe, "COURTIER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unNomDejaPrisEstRefuseMemeEcritAutrement_RG08() throws Exception {
        long id = enregistrer("Étoile " + suffixe + " Assurances", "ASSUREUR");
        envoyer(agent, "/api/agrement/compagnies", Map.of(
                "compagnie", compagnie("ETOILE " + suffixe + " ASSURANCES, SARL", "COURTIER"),
                "approbation", approbation("DEC-2")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOUBLON"))
                .andExpect(jsonPath("$.doublons[0].id").value(id));
    }

    @Test
    void unIdentifiantLegalDejaPrisEstRefuse() throws Exception {
        Map<String, Object> c = compagnie("Premier " + suffixe, "ASSUREUR");
        c.put("identifiantLegal", "NIF-" + suffixe);
        envoyer(agent, "/api/agrement/compagnies", Map.of("compagnie", c, "approbation", approbation("D1")))
                .andExpect(status().isCreated());
        Map<String, Object> d = compagnie("Second " + suffixe, "ASSUREUR");
        d.put("identifiantLegal", "nif-" + suffixe.toLowerCase());
        envoyer(agent, "/api/agrement/compagnies", Map.of("compagnie", d, "approbation", approbation("D2")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.doublons[0].motif").value("MEME_IDENTIFIANT"));
    }

    @Test
    void suspensionLeveeEtRetrait_D26_leNomResteIndisponible() throws Exception {
        long id = enregistrer("Horizon " + suffixe, "COURTIER");
        String url = "/api/agrement/compagnies/" + id + "/decisions";
        String hier = LocalDate.now().minusDays(1).toString();

        envoyer(agent, url, Map.of("nature", "LEVEE_SUSPENSION", "reference", "L0", "dateDecision", hier))
                .andExpect(status().isUnprocessableContent());
        envoyer(agent, url, Map.of("nature", "SUSPENSION", "reference", "S1", "dateDecision", hier))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.compagnie.statut").value("SUSPENDUE"));
        envoyer(agent, url, Map.of("nature", "LEVEE_SUSPENSION", "reference", "L1", "dateDecision", hier))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.compagnie.statut").value("AGREEE"));
        envoyer(agent, url, Map.of("nature", "APPROBATION", "reference", "A2", "dateDecision", hier))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_AGREEE"));
        envoyer(agent, url, Map.of("nature", "RETRAIT", "reference", "R1", "dateDecision", hier))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.compagnie.statut").value("RETIREE"))
                .andExpect(jsonPath("$.approbationEnVigueur").doesNotExist())
                .andExpect(jsonPath("$.decisions.length()").value(4));

        envoyer(agent, "/api/agrement/compagnies", Map.of(
                "compagnie", compagnie("Horizon " + suffixe, "ASSUREUR"), "approbation", approbation("D9")))
                .andExpect(status().isConflict());

        // Un nouvel agrément après retrait est possible sur la même fiche.
        envoyer(agent, url, Map.of("nature", "APPROBATION", "reference", "A3", "dateDecision", hier))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.compagnie.statut").value("AGREEE"));
    }

    @Test
    void uneDecisionDatéeDansLeFuturEstRefusee() throws Exception {
        long id = enregistrer("Futur " + suffixe, "COURTIER");
        envoyer(agent, "/api/agrement/compagnies/" + id + "/decisions", Map.of("nature", "SUSPENSION",
                "reference", "S1", "dateDecision", LocalDate.now().plusDays(5).toString()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DATE_FUTURE"));
    }

    @Test
    void lesDecisionsNeSeModifientPasEnBase() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        jdbc.sql("UPDATE agrement.decision_agrement SET reference = 'x'").update())
                .hasMessageContaining("ne se modifie");
    }

    @Test
    void uneFicheAnnuleeLibereLeNom() throws Exception {
        long id = enregistrer("Erreur " + suffixe, "ASSUREUR");
        envoyer(agent, "/api/agrement/compagnies/" + id + "/annulation", Map.of())
                .andExpect(status().isBadRequest());
        envoyer(agent, "/api/agrement/compagnies/" + id + "/annulation", Map.of("motif", "Saisie en double"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.compagnie.statut").value("ANNULEE"))
                .andExpect(jsonPath("$.actions").isEmpty());
        enregistrer("Erreur " + suffixe, "ASSUREUR");
    }

    @Test
    void laConsultationDUneFicheEstTracee_D16() throws Exception {
        long id = enregistrer("Trace " + suffixe, "ASSUREUR");
        Utilisateur guichet = avecRole("gui", "AGENT_GUICHET_AGREMENT", dca);
        mvc.perform(get("/api/agrement/compagnies/" + id).with(en(guichet))).andExpect(status().isOk())
                .andExpect(jsonPath("$.actions").isEmpty());
        long traces = jdbc.sql("""
                        SELECT count(*) FROM socle.journal_audit WHERE utilisateur_id = ? AND action = 'CONSULTATION_SENSIBLE'
                          AND module = 'AGREMENT' AND entite_type = 'compagnie' AND entite_id = ?""")
                .params(guichet.getId(), String.valueOf(id)).query(Long.class).single();
        assertThat(traces).isEqualTo(1);
    }

    @Test
    void unAgentDUneAutreDirectionNeVoitPasLaFiche_RG05() throws Exception {
        long id = enregistrer("Cloison " + suffixe, "ASSUREUR");
        Utilisateur ailleurs = avecRole("aut", "AGENT_CERTIFICATS", autreDirection);
        mvc.perform(get("/api/agrement/compagnies/" + id).with(en(ailleurs))).andExpect(status().isNotFound());
        envoyer(ailleurs, "/api/agrement/compagnies/" + id + "/decisions", Map.of("nature", "SUSPENSION",
                "reference", "S", "dateDecision", LocalDate.now().minusDays(1).toString()))
                .andExpect(status().isNotFound());
        Utilisateur auditeur = avecRole("audi", "AUDITEUR_INTERNE", null);
        mvc.perform(get("/api/agrement/compagnies/" + id).with(en(auditeur))).andExpect(status().isOk());
        envoyer(auditeur, "/api/agrement/compagnies/" + id + "/decisions", Map.of("nature", "SUSPENSION",
                "reference", "S", "dateDecision", LocalDate.now().minusDays(1).toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void laRechercheDuRegistreIgnoreAccentsEtFormes() throws Exception {
        long id = enregistrer("Caraïbes " + suffixe + " Réassurance S.A.", "REASSUREUR");
        mvc.perform(get("/api/agrement/compagnies").param("q", "caraibes " + suffixe.toLowerCase()).with(en(agent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.elements[0].id").value(id));
    }
}
