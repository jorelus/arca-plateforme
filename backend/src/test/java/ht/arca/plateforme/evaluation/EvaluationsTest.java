package ht.arca.plateforme.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Campagne, circuit d'une évaluation et confidentialité (décret du 17 mai 2005, art. 71 à 75). */
class EvaluationsTest extends TestEvaluationBase {

    @BeforeEach
    void preparer() {
        personnel();
    }

    private Long evaluateur(Agent a) {
        return jdbc.sql("SELECT evaluateur_id FROM evaluation.evaluation WHERE agent_id = ?").params(a.getId())
                .query((rs, n) -> (Long) rs.getObject(1)).list().getFirst();
    }

    private String statut(long evaluation) {
        return jdbc.sql("SELECT statut FROM evaluation.evaluation WHERE id = ?").params(evaluation).query(String.class).single();
    }

    private long notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }

    @Test
    void ouvertureDesigneLeSuperieurImmediatEtPrevientChacun() throws Exception {
        long c = campagneOuverte();
        assertThat(evaluateur(dossierEmploye)).as("l'agent : son chef de service").isEqualTo(chef.getId());
        assertThat(evaluateur(dossierChef)).as("le chef : son directeur").isEqualTo(directeur.getId());
        assertThat(evaluateur(dossierDirecteur)).as("jamais lui-même").isNotEqualTo(directeur.getId());
        assertThat(notifications(employe, "EVALUATION_A_REMPLIR")).isEqualTo(1);
        assertThat(notifications(chef, "EVALUATIONS_A_MENER")).isEqualTo(1);

        // Rouvrir ajoute seulement les nouveaux ; un agent n'est évalué qu'une fois par exercice.
        Agent nouveau = dossier(comptabilite, null);
        envoyer(responsableRh, "/api/evaluations/campagnes/" + c + "/ouverture", Map.of())
                .andExpect(jsonPath("$.creees").value(1));
        assertThat(statut(evaluationDe(nouveau))).as("sans compte : le supérieur commence").isEqualTo("A_EVALUER");
    }

    @Test
    void statutsNonChoisisNonEvalues() throws Exception {
        dossierEmploye.setStatutEmploi(StatutEmploi.CONSULTANT);
        agentsRh.save(dossierEmploye);
        campagneOuverte();
        assertThat(jdbc.sql("SELECT count(*) FROM evaluation.evaluation WHERE agent_id = ?")
                .params(dossierEmploye.getId()).query(Long.class).single()).isZero();
    }

    /** Art. 73 : les besoins notés dans une évaluation rendue servent au plan de formation, avec les mêmes limites de lecture. */
    @Test
    void lesBesoinsDeFormationServentAuPlan() throws Exception {
        campagneOuverte();
        long e = evaluationDe(dossierEmploye);
        repondre(employe, e, true).andExpect(status().isOk());
        Map<String, Object> s = saisieEvaluation(e, 4, false);
        s.put("besoinsFormation", "Excel avancé");
        remplacer(chef, "/api/evaluations/" + e + "/evaluation", s).andExpect(status().isOk());
        besoins(responsableRh).andExpect(jsonPath("$", hasSize(0)));

        s = saisieEvaluation(e, 4, true);
        s.put("besoinsFormation", "Excel avancé");
        remplacer(chef, "/api/evaluations/" + e + "/evaluation", s).andExpect(status().isOk());
        besoins(responsableRh).andExpect(jsonPath("$[0].besoin").value("Excel avancé"))
                .andExpect(jsonPath("$[0].agentId").value(dossierEmploye.getId()));
        assertThat(jdbc.sql("SELECT count(*) FROM socle.journal_audit WHERE action = 'CONSULTATION_SENSIBLE' "
                + "AND entite_type = 'evaluation' AND entite_id = ? AND utilisateur_id = ?")
                .params(String.valueOf(e), responsableRh.getId()).query(Long.class).single()).isEqualTo(1);
        // Le directeur propose des formations, mais ne lit pas l'évaluation menée par son chef de service.
        besoins(directeur).andExpect(jsonPath("$", hasSize(0)));
    }

    private ResultActions besoins(Utilisateur u) throws Exception {
        int exercice = droits.aujourdhui().getMonthValue() >= 10 ? droits.aujourdhui().getYear() : droits.aujourdhui().getYear() - 1;
        return mvc.perform(get("/api/rh/plans-formation/" + exercice + "/besoins").with(en(u))).andExpect(status().isOk());
    }

    @Test
    void circuitComplet() throws Exception {
        campagneOuverte();
        long e = evaluationDe(dossierEmploye);

        rendre(chef, e, 4).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ETAT_INCOMPATIBLE"));
        remplacer(employe, "/api/evaluations/" + e + "/reponses", Map.of("reponses", List.of(), "envoyer", true))
                .andExpect(jsonPath("$.code").value("REPONSES_MANQUANTES"));

        // Brouillon de l'agent : son supérieur ne le voit pas encore.
        repondre(employe, e, false).andExpect(status().isOk()).andExpect(jsonPath("$.questions[0].agentValeur").value(5));
        lire(chef, "/" + e).andExpect(jsonPath("$.questions[0].agentValeur").isEmpty());
        repondre(employe, e, true).andExpect(status().isOk());
        lire(chef, "/" + e).andExpect(jsonPath("$.questions[0].agentValeur").value(5));
        repondre(employe, e, true).andExpect(status().isUnprocessableContent());

        // Brouillon du supérieur : ni l'agent ni la DRH ne le voient.
        remplacer(chef, "/api/evaluations/" + e + "/evaluation", saisieEvaluation(e, 4, false)).andExpect(status().isOk());
        for (Utilisateur u : List.of(employe, responsableRh)) {
            lire(u, "/" + e).andExpect(status().isOk()).andExpect(jsonPath("$.appreciation").isEmpty())
                    .andExpect(jsonPath("$.questions[0].superieurValeur").isEmpty());
        }

        Map<String, Object> sansEntretien = saisieEvaluation(e, 4, true);
        sansEntretien.remove("entretienLe");
        remplacer(chef, "/api/evaluations/" + e + "/evaluation", sansEntretien)
                .andExpect(jsonPath("$.code").value("ENTRETIEN_OBLIGATOIRE"));
        Map<String, Object> mauvaisMotDePasse = saisieEvaluation(e, 4, true);
        mauvaisMotDePasse.put("signature", "faux");
        remplacer(chef, "/api/evaluations/" + e + "/evaluation", mauvaisMotDePasse)
                .andExpect(jsonPath("$.code").value("SIGNATURE_INVALIDE"));
        rendre(chef, e, 4).andExpect(status().isOk()).andExpect(jsonPath("$.resume.note").value(4.0))
                .andExpect(jsonPath("$.codeSignature").isNotEmpty());

        lire(employe, "/" + e).andExpect(jsonPath("$.appreciation").value("Bon travail."))
                .andExpect(jsonPath("$.actions.signer").value(true));
        signer(employe, e).andExpect(status().isOk()).andExpect(jsonPath("$.resume.statut").value("CLOTUREE"))
                .andExpect(jsonPath("$.codeAgent").isNotEmpty());
        rendre(chef, e, 1).andExpect(status().isUnprocessableContent());
        assertThat(notifications(chef, "EVALUATION_SIGNEE")).isEqualTo(1);
    }

    @Test
    void questionsPropresDuSuperieur() throws Exception {
        Utilisateur collegue = agent("collegue", comptabilite);
        Agent dossierCollegue = dossier(comptabilite, collegue);
        campagneOuverte();
        long e = evaluationDe(dossierEmploye);
        Map<String, Object> q = new HashMap<>(Map.of("rubrique", "ENTRETIEN", "libelle", "Que changer au service ?",
                "type", "TEXTE", "repondant", "AGENT", "obligatoire", true));
        envoyer(chef, "/api/evaluations/" + e + "/questions", Map.of("question", q, "pourTous", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.questions", hasSize(18)))
                .andExpect(jsonPath("$.questions[17].propre").value(true));
        lire(collegue, "/" + evaluationDe(dossierCollegue)).andExpect(jsonPath("$.questions", hasSize(18)));
        lire(chef, "/" + evaluationDe(dossierChef)).andExpect(jsonPath("$.questions", hasSize(17)));

        envoyer(employe, "/api/evaluations/" + e + "/questions", Map.of("question", q, "pourTous", false))
                .andExpect(status().isForbidden());
        long deLaDrh = jdbc.sql("SELECT min(id) FROM evaluation.evaluation_question WHERE evaluation_id = ?")
                .params(e).query(Long.class).single();
        retirer(chef, "/" + e + "/questions/" + deLaDrh).andExpect(jsonPath("$.code").value("QUESTION_DRH"));

        repondre(employe, e, true).andExpect(status().isOk());
        envoyer(chef, "/api/evaluations/" + e + "/questions", Map.of("question", q, "pourTous", false))
                .andExpect(jsonPath("$.code").value("QUESTION_TROP_TARD"));
        q.put("repondant", "SUPERIEUR");
        long ajoutee = id(envoyer(chef, "/api/evaluations/" + e + "/questions", Map.of("question", q, "pourTous", false))
                .andExpect(status().isOk()), "$.questions[18].id");
        retirer(chef, "/" + e + "/questions/" + ajoutee).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(18)));
    }

    @Test
    void seulsLAgentSonSuperieurEtLaDrhYAccedent() throws Exception {
        campagneOuverte();
        long e = evaluationDe(dossierEmploye);
        for (Utilisateur u : List.of(directeur, avecRole("dg", "DIRECTION_GENERALE", null),
                avecRole("audit", "AUDITEUR_INTERNE", null), administrateur(), agent("autre", comptabilite))) {
            lire(u, "/" + e).andExpect(status().isNotFound());
        }
        long avant = consultationsEvaluation(e);
        lire(employe, "/" + e).andExpect(status().isOk());
        lire(chef, "/" + e).andExpect(status().isOk());
        assertThat(consultationsEvaluation(e)).isEqualTo(avant);
        lire(responsableRh, "/" + e).andExpect(status().isOk());
        assertThat(consultationsEvaluation(e)).as("la consultation par la DRH est tracée").isEqualTo(avant + 1);
    }

    private long consultationsEvaluation(long e) {
        return jdbc.sql("""
                SELECT count(*) FROM socle.journal_audit WHERE action = 'CONSULTATION_SENSIBLE'
                AND entite_type = 'evaluation' AND entite_id = ?""").params(String.valueOf(e)).query(Long.class).single();
    }

    @Test
    void laDrhNAgitPasSurSaPropreEvaluationNiSesAgentsSurLaSienne() throws Exception {
        Utilisateur chefRh = avecRole("chef-rh", "CHEF_SERVICE_RH", null);
        diriger(drh, responsableRh);
        Agent dossierDrh = dossier(drh, responsableRh);
        long c = campagneOuverte();
        long e = evaluationDe(dossierDrh);
        remplacer(responsableRh, "/api/evaluations/" + e + "/evaluateur", Map.of("utilisateurId", chefRh.getId()))
                .andExpect(status().isForbidden());
        lire(chefRh, "/" + e).andExpect(status().isNotFound());
        lire(chefRh, "/campagnes/" + c + "/suivi").andExpect(status().isOk());
    }

    @Test
    void delaiPasseLeSuperieurEvalueSansLesReponsesDeLAgent() throws Exception {
        campagneOuverte();
        long e = evaluationDe(dossierEmploye);
        repondre(employe, e, false).andExpect(status().isOk());
        horloge.avancer(Duration.ofDays(11));
        lire(chef, "/" + e).andExpect(jsonPath("$.actions.evaluer").value(true));
        rendre(chef, e, 2).andExpect(status().isOk()).andExpect(jsonPath("$.questions[0].agentValeur").isEmpty());
        repondre(employe, e, true).andExpect(status().isUnprocessableContent());
    }

    @Test
    void agentSansCompteConstatParLaDrhEtRenvoi() throws Exception {
        Agent sansCompte = dossier(comptabilite, null);
        campagneOuverte();
        long e = evaluationDe(sansCompte);
        rendre(chef, e, 3).andExpect(status().isOk());
        envoyer(responsableRh, "/api/evaluations/" + e + "/renvoi", Map.of("motif", "Objectifs à préciser"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resume.statut").value("A_EVALUER"))
                .andExpect(jsonPath("$.resume.note").isEmpty());
        rendre(chef, e, 3).andExpect(status().isOk());
        envoyer(responsableRh, "/api/evaluations/" + e + "/constat", Map.of("mention", " "))
                .andExpect(status().isBadRequest());
        envoyer(responsableRh, "/api/evaluations/" + e + "/constat", Map.of("mention", "Fiche signée sur papier"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resume.statut").value("CLOTUREE"));

        // Un agent qui a un compte signe lui-même tant que la campagne n'est pas finie.
        long e2 = evaluationDe(dossierEmploye);
        repondre(employe, e2, true).andExpect(status().isOk());
        rendre(chef, e2, 3).andExpect(status().isOk());
        envoyer(responsableRh, "/api/evaluations/" + e2 + "/constat", Map.of("mention", "Refus de signer"))
                .andExpect(jsonPath("$.code").value("AGENT_DOIT_SIGNER"));
    }

    @Test
    void campagneCloseFigeToutEtOuverteNeChangePlusDeQuestionnaire() throws Exception {
        long c = campagneOuverte();
        long e = evaluationDe(dossierEmploye);
        Map<String, Object> s = saisieCampagne();
        s.put("statutsEmploi", List.of("CONSULTANT"));
        remplacer(responsableRh, "/api/evaluations/campagnes/" + c, s)
                .andExpect(jsonPath("$.code").value("CAMPAGNE_OUVERTE"));
        retirer(responsableRh, "/campagnes/" + c).andExpect(status().isUnprocessableContent());
        envoyer(responsableRh, "/api/evaluations/campagnes/" + c + "/relance", Map.of()).andExpect(status().isOk());
        assertThat(notifications(employe, "EVALUATION_RAPPEL")).isEqualTo(1);
        envoyer(responsableRh, "/api/evaluations/campagnes/" + c + "/cloture", Map.of()).andExpect(status().isNoContent());
        repondre(employe, e, true).andExpect(jsonPath("$.code").value("CAMPAGNE_CLOSE"));
        envoyer(responsableRh, "/api/evaluations/campagnes/" + c + "/reouverture", Map.of()).andExpect(status().isNoContent());
        repondre(employe, e, true).andExpect(status().isOk());
    }

    @Test
    void questionnaireModifieSansToucherAuxEvaluationsCommencees() throws Exception {
        Map<String, Object> note = Map.of("rubrique", "EFFICACITE", "libelle", "Atteint ses objectifs.", "type", "NOTE",
                "repondant", "SUPERIEUR", "obligatoire", true);
        Map<String, Object> texte = Map.of("rubrique", "ENTRETIEN", "libelle", "Vos besoins ?", "type", "TEXTE",
                "repondant", "AGENT", "obligatoire", false);
        Map<String, Object> s = new HashMap<>(Map.of("intitule", "Court " + System.nanoTime(), "actif", true,
                "questions", List.of(texte)));
        envoyer(responsableRh, "/api/evaluations/questionnaires", s).andExpect(jsonPath("$.code").value("AUCUNE_NOTE"));
        s.put("questions", List.of(note, texte));
        long q = id(envoyer(responsableRh, "/api/evaluations/questionnaires", s).andExpect(status().isCreated()), "$.id");
        Map<String, Object> campagne = saisieCampagne();
        campagne.put("questionnaireId", q);
        long c = id(envoyer(responsableRh, "/api/evaluations/campagnes", campagne), "$.id");
        envoyer(responsableRh, "/api/evaluations/campagnes/" + c + "/ouverture", Map.of()).andExpect(status().isOk());

        s.put("questions", List.of(note));
        remplacer(responsableRh, "/api/evaluations/questionnaires/" + q, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(1)));
        lire(employe, "/" + evaluationDe(dossierEmploye)).andExpect(jsonPath("$.questions", hasSize(2)));
        retirer(responsableRh, "/questionnaires/" + q).andExpect(jsonPath("$.code").value("QUESTIONNAIRE_UTILISE"));
    }

    @Test
    void troisAnneesNegativesDeSuiteSontSignalees() throws Exception {
        long c = campagneOuverte();
        long e = evaluationDe(dossierEmploye);
        repondre(employe, e, true).andExpect(status().isOk());
        rendre(chef, e, 2).andExpect(status().isOk());
        signer(employe, e).andExpect(status().isOk());
        for (int recul : new int[] {1, 2}) {
            lire(responsableRh, "/alertes").andExpect(jsonPath("$", hasSize(0)));
            jdbc.sql("""
                    INSERT INTO evaluation.evaluation (campagne_id, exercice, agent_id, direction_id, statut, note_moyenne, objectifs)
                    SELECT campagne_id, exercice - ?, agent_id, direction_id, 'CLOTUREE', 2.00, 'Ancien objectif'
                    FROM evaluation.evaluation WHERE id = ?""").params(recul, e).update();
        }
        lire(responsableRh, "/alertes").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].agentId").value(dossierEmploye.getId()));
        lire(employe, "/" + e).andExpect(jsonPath("$.objectifsPrecedents").value("Ancien objectif"));
        lire(responsableRh, "/campagnes/" + c + "/suivi").andExpect(status().isOk());
    }
}
