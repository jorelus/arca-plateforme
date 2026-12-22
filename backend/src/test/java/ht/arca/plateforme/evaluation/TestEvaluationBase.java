package ht.arca.plateforme.evaluation;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.TestRhBase;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Base des tests du module : une direction (directeur), son service (chef) et un agent du service.
 * Les tables du module sont vidées après chaque test, car une campagne vise tous les agents de la base.
 */
abstract class TestEvaluationBase extends TestRhBase {

    static final String MDP = "MotDePasse-2026";

    @Autowired AgentDepot agentsRh;

    Utilisateur responsableRh;
    Utilisateur directeur;
    Utilisateur chef;
    Utilisateur employe;
    Agent dossierDirecteur;
    Agent dossierChef;
    Agent dossierEmploye;

    void personnel() {
        organigramme();
        responsableRh = avecRole("drh", "DIRECTEUR_RH", null);
        directeur = avecRole("directeur", "DIRECTEUR", da);
        chef = avecRole("chef", "CHEF_SERVICE", comptabilite);
        employe = agent("employe", comptabilite);
        diriger(da, directeur);
        diriger(comptabilite, chef);
        dossierDirecteur = dossier(da, directeur);
        dossierChef = dossier(comptabilite, chef);
        dossierEmploye = dossier(comptabilite, employe);
    }

    @AfterEach
    void viderLeModule() {
        jdbc.sql("DELETE FROM evaluation.evaluation").update();
        jdbc.sql("DELETE FROM evaluation.campagne").update();
        jdbc.sql("DELETE FROM evaluation.questionnaire WHERE cree_par IS NOT NULL").update();
    }

    void diriger(Direction d, Utilisateur u) {
        jdbc.sql("UPDATE socle.direction SET responsable_id = ? WHERE id = ?").params(u.getId(), d.getId()).update();
    }

    Agent dossier(Direction d, Utilisateur compte) {
        Agent a = new Agent(matricule(), "Pierre", "Marie", d.getId(), StatutEmploi.FONCTIONNAIRE, LocalDate.of(2020, 10, 1));
        a.setUtilisateurId(compte == null ? null : compte.getId());
        return agentsRh.save(a);
    }

    long modele() {
        return jdbc.sql("SELECT id FROM evaluation.questionnaire WHERE cree_par IS NULL").query(Long.class).single();
    }

    Map<String, Object> saisieCampagne() {
        LocalDate jour = droits.aujourdhui();
        Map<String, Object> m = new HashMap<>();
        m.put("libelle", "Évaluation annuelle");
        m.put("exercice", jour.getMonthValue() >= 10 ? jour.getYear() : jour.getYear() - 1);
        m.put("questionnaireId", modele());
        m.put("dateLimiteAgent", jour.plusDays(10).toString());
        m.put("dateFin", jour.plusDays(30).toString());
        m.put("statutsEmploi", List.of("FONCTIONNAIRE", "CONTRACTUEL"));
        return m;
    }

    long creerCampagne() throws Exception {
        return id(envoyer(responsableRh, "/api/evaluations/campagnes", saisieCampagne()).andExpect(status().isCreated()), "$.id");
    }

    long campagneOuverte() throws Exception {
        long c = creerCampagne();
        envoyer(responsableRh, "/api/evaluations/campagnes/" + c + "/ouverture", Map.of()).andExpect(status().isOk());
        return c;
    }

    long evaluationDe(Agent a) {
        return jdbc.sql("SELECT id FROM evaluation.evaluation WHERE agent_id = ?").params(a.getId()).query(Long.class).single();
    }

    static long id(ResultActions r, String chemin) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), chemin)).longValue();
    }

    ResultActions lire(Utilisateur u, String chemin) throws Exception {
        return mvc.perform(get("/api/evaluations" + chemin).with(en(u)));
    }

    ResultActions retirer(Utilisateur u, String chemin) throws Exception {
        return mvc.perform(delete("/api/evaluations" + chemin).with(en(u)).with(csrf()));
    }

    /** Une réponse à chaque question que la personne doit remplir. */
    List<Map<String, Object>> reponses(long evaluation, boolean agent, int note) {
        List<Map<String, Object>> l = new ArrayList<>();
        jdbc.sql("SELECT id, type FROM evaluation.evaluation_question WHERE evaluation_id = ? AND repondant <> ? ORDER BY ordre")
                .params(evaluation, agent ? "SUPERIEUR" : "AGENT")
                .query((rs, n) -> switch (rs.getString("type")) {
                    case "NOTE" -> Map.<String, Object>of("questionId", rs.getLong("id"), "valeur", note);
                    case "OUI_NON" -> Map.<String, Object>of("questionId", rs.getLong("id"), "valeur", 1);
                    default -> Map.<String, Object>of("questionId", rs.getLong("id"), "texte", "Réponse");
                }).list().forEach(l::add);
        return l;
    }

    ResultActions repondre(Utilisateur u, long evaluation, boolean envoyer) throws Exception {
        return remplacer(u, "/api/evaluations/" + evaluation + "/reponses",
                Map.of("reponses", reponses(evaluation, true, 5), "envoyer", envoyer));
    }

    Map<String, Object> saisieEvaluation(long evaluation, int note, boolean rendre) {
        Map<String, Object> m = new HashMap<>();
        m.put("reponses", reponses(evaluation, false, note));
        m.put("entretienLe", droits.aujourdhui().toString());
        m.put("appreciation", "Bon travail.");
        m.put("objectifs", "Clôturer les comptes à temps.");
        m.put("rendre", rendre);
        m.put("signature", MDP);
        return m;
    }

    ResultActions rendre(Utilisateur u, long evaluation, int note) throws Exception {
        return remplacer(u, "/api/evaluations/" + evaluation + "/evaluation", saisieEvaluation(evaluation, note, true));
    }

    ResultActions signer(Utilisateur u, long evaluation) throws Exception {
        return envoyer(u, "/api/evaluations/" + evaluation + "/signature",
                Map.of("observations", "Vu.", "signature", MDP));
    }
}
