package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.service.CalendrierConges;
import ht.arca.plateforme.rh.service.PlanFormationService;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** Plan de formation : proposition, composition, approbation, réalisation (décret du 17 mai 2005, art. 42 et 45). */
class PlanFormationTest extends TestRhBase {

    @Autowired PlanFormationService plans;
    @Autowired CalendrierConges calendrier;
    Utilisateur drhU, directeur, dg, dga;
    LocalDate jour;
    int exercice;
    String plan;

    @BeforeEach
    void preparer() {
        vider();
        organigramme();
        drhU = avecRole("fordrh", "DIRECTEUR_RH", null);
        directeur = avecRole("fordir", "DIRECTEUR", da);
        dg = avecRole("fordg", "DIRECTION_GENERALE", null);
        dga = avecRole("fordga", "DGA", null);
        autoriserLeDga(dg, "RH_FORMATION_DECIDER");
        jour = LocalDate.now(horloge);
        exercice = calendrier.exercice(jour);
        plan = "/api/rh/plans-formation/" + exercice;
    }

    /** Un seul plan par exercice : chaque test repart sans plan. */
    @AfterEach
    void vider() {
        jdbc.sql("DELETE FROM rh.formation_prevue").update();
        jdbc.sql("DELETE FROM rh.plan_formation").update();
    }

    @Test
    void de_la_proposition_au_dossier_de_l_agent() throws Exception {
        long marie = creerDossier(drhU, comptabilite);
        Utilisateur compte = agent("formarie", comptabilite);
        jdbc.sql("UPDATE rh.agent SET utilisateur_id = ? WHERE id = ?").params(compte.getId(), marie).update();
        long absent = creerDossier(drhU, comptabilite);
        Map<String, Object> s = saisie(comptabilite, "Contrôle interne");
        s.put("participants", List.of(marie, absent));
        long f = proposer(directeur, s);
        assertThat(etat(f)).isEqualTo("PROPOSEE");
        assertThat(avisRecus(drhU, "FORMATION_PROPOSEE")).isEqualTo(1);
        // Rien n'est encore retenu : rien à soumettre.
        envoyer(drhU, plan + "/soumission", Map.of()).andExpect(status().isForbidden());

        retenir(f).andExpect(status().isNoContent());
        assertThat(avisRecus(directeur, "FORMATION_REPONSE")).isEqualTo(1);
        // La RH a répondu : la direction ne modifie plus, et la formation n'est pas encore au dossier.
        remplacer(directeur, "/api/rh/formations-prevues/" + f, s).andExpect(status().isForbidden());
        aVenir(compte, marie).andExpect(jsonPath("$", hasSize(0)));

        envoyer(drhU, plan + "/soumission", Map.of()).andExpect(status().isNoContent());
        assertThat(avisRecus(dg, "PLAN_FORMATION_A_DECIDER")).isEqualTo(1);
        assertThat(avisRecus(dga, "PLAN_FORMATION_A_DECIDER")).isEqualTo(1);
        decider(dga, true).andExpect(status().isNoContent());
        assertThat(etat(f)).isEqualTo("APPROUVEE");
        assertThat(avisRecus(dg, "PLAN_FORMATION_DECIDE")).isEqualTo(1);
        assertThat(avisRecus(drhU, "PLAN_FORMATION_DECIDE")).isEqualTo(1);
        assertThat(avisRecus(compte, "FORMATION_AGENT")).isEqualTo(1);
        aVenir(compte, marie).andExpect(jsonPath("$[0].intitule").value("Contrôle interne"));

        // La RH ne revient pas sur la décision : ni modifier, ni écarter, ni annuler.
        remplacer(drhU, "/api/rh/formations-prevues/" + f, s).andExpect(status().isForbidden());
        envoyer(drhU, "/api/rh/formations-prevues/" + f + "/ecart", Map.of("motif", "Non")).andExpect(status().isForbidden());
        envoyer(drhU, "/api/rh/formations-prevues/" + f + "/annulation", Map.of("motif", "Non"))
                .andExpect(status().isForbidden());

        // Elle fixe les dates ; l'agent désigné est prévenu.
        remplacer(drhU, "/api/rh/formations-prevues/" + f + "/organisation", dates()).andExpect(status().isNoContent());
        assertThat(avisRecus(compte, "FORMATION_AGENT")).isEqualTo(2);

        Map<String, Object> r = new HashMap<>(dates());
        r.put("presents", List.of());
        envoyer(drhU, "/api/rh/formations-prevues/" + f + "/realisation", r).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PRESENTS_OBLIGATOIRES"));
        r.put("presents", List.of(Map.of("agentId", marie, "certificat", true)));
        envoyer(drhU, "/api/rh/formations-prevues/" + f + "/realisation", r).andExpect(status().isNoContent());
        assertThat(etat(f)).isEqualTo("REALISEE");
        mvc.perform(get("/api/rh/agents/" + marie + "/formations").with(en(compte))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].intitule").value("Contrôle interne"))
                .andExpect(jsonPath("$[0].certificatObtenu").value(true));
        mvc.perform(get("/api/rh/agents/" + absent + "/formations").with(en(drhU))).andExpect(jsonPath("$", hasSize(0)));
        // Une seule fois.
        envoyer(drhU, "/api/rh/formations-prevues/" + f + "/realisation", r).andExpect(status().isForbidden());
    }

    @Test
    void un_ajout_apres_l_approbation_attend_une_nouvelle_decision() throws Exception {
        long premiere = proposer(drhU, saisie(comptabilite, "Excel"));
        assertThat(etat(premiere)).as("ajoutée par la RH").isEqualTo("RETENUE");
        soumettreEtApprouver(dg);
        assertThat(etatPlan()).isEqualTo("APPROUVE");

        long seconde = proposer(directeur, saisie(comptabilite, "Archivage"));
        assertThat(etatPlan()).as("une simple proposition ne change rien").isEqualTo("APPROUVE");
        retenir(seconde).andExpect(status().isNoContent());
        assertThat(etatPlan()).isEqualTo("PREPARATION");
        assertThat(etat(premiere)).isEqualTo("APPROUVEE");

        envoyer(drhU, "/api/rh/formations-prevues/" + seconde + "/ecart", Map.of("motif", "Budget épuisé"))
                .andExpect(status().isNoContent());
        assertThat(etatPlan()).as("plus rien à soumettre").isEqualTo("APPROUVE");
        retenir(seconde).andExpect(status().isNoContent());
        soumettreEtApprouver(dga);
        assertThat(etat(seconde)).isEqualTo("APPROUVEE");

        // Le DGA n'annule que ce qu'il a approuvé lui-même ; le DG annule tout.
        annuler(dga, premiere).andExpect(status().isForbidden());
        annuler(dga, seconde).andExpect(status().isNoContent());
        annuler(dg, premiere).andExpect(status().isNoContent());
        assertThat(etat(premiere)).isEqualTo("ANNULEE");
    }

    @Test
    void le_plan_soumis_est_fige_et_revient_a_la_rh_avec_un_motif() throws Exception {
        long f = proposer(drhU, saisie(comptabilite, "Excel"));
        long autre = proposer(directeur, saisie(comptabilite, "Archivage"));
        envoyer(drhU, plan + "/soumission", Map.of()).andExpect(status().isNoContent());
        retenir(autre).andExpect(status().isForbidden());
        remplacer(drhU, "/api/rh/formations-prevues/" + f, saisie(comptabilite, "Word")).andExpect(status().isForbidden());

        // Version périmée : le plan a changé depuis l'affichage.
        envoyer(dg, plan + "/decision", Map.of("approuver", true, "version", 0)).andExpect(status().isConflict());
        decider(drhU, true).andExpect(status().isForbidden());
        envoyer(dg, plan + "/decision", Map.of("approuver", false)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        decider(dg, false).andExpect(status().isNoContent());
        assertThat(etatPlan()).isEqualTo("PREPARATION");
        assertThat(etat(f)).isEqualTo("RETENUE");
        lire(drhU).andExpect(jsonPath("$.motifRenvoi").value("À revoir"));
        retenir(autre).andExpect(status().isNoContent());
    }

    @Test
    void le_dg_se_reserve_le_plan_et_revient_sur_l_approbation_du_dga() throws Exception {
        long f = proposer(drhU, saisie(comptabilite, "Excel"));
        envoyer(drhU, plan + "/soumission", Map.of()).andExpect(status().isNoContent());
        envoyer(dg, plan + "/reserve", Map.of("reserver", true)).andExpect(status().isNoContent());
        decider(dga, true).andExpect(status().isForbidden());
        envoyer(dg, plan + "/reserve", Map.of("reserver", false)).andExpect(status().isNoContent());
        decider(dga, true).andExpect(status().isNoContent());

        envoyer(dga, plan + "/revision", Map.of("motif", "Non")).andExpect(status().isForbidden());
        envoyer(dg, plan + "/revision", Map.of("motif", "Coût trop élevé")).andExpect(status().isNoContent());
        assertThat(etat(f)).isEqualTo("RETENUE");
        assertThat(etatPlan()).isEqualTo("PREPARATION");
    }

    @Test
    void la_saisie_est_controlee() throws Exception {
        long ailleurs = creerDossier(drhU, autreDirection);
        long ici = creerDossier(drhU, comptabilite);
        refuser("participants", List.of(ailleurs), "AGENT_INCONNU");
        refuser("nombre", 0, "NOMBRE_INVALIDE");
        refuser("cout", -1, "MONTANT_INVALIDE");
        refuser("objectif", " ", "CHAMP_OBLIGATOIRE");
        refuser("directionId", autreDirection.getId(), "DIRECTION_INCONNUE");
        refuser("dateDebut", jour.toString(), "DATES_INCOHERENTES");
        Map<String, Object> s = saisie(comptabilite, "Excel");
        s.put("nombre", 1);
        s.put("participants", List.of(ici, creerDossier(drhU, comptabilite)));
        envoyer(directeur, plan + "/formations", s).andExpect(jsonPath("$.code").value("TROP_DE_PARTICIPANTS"));
        s = saisie(comptabilite, "Excel");
        s.put("dateDebut", jour.plusYears(2).toString());
        s.put("dateFin", jour.plusYears(2).toString());
        envoyer(directeur, plan + "/formations", s).andExpect(jsonPath("$.code").value("HORS_EXERCICE"));
        envoyer(directeur, "/api/rh/plans-formation/" + (exercice - 1) + "/formations", saisie(comptabilite, "Excel"))
                .andExpect(jsonPath("$.code").value("EXERCICE_FERME"));

        // Sans coût estimé, le plan ne part pas à la Direction générale.
        s = saisie(comptabilite, "Excel");
        s.remove("cout");
        proposer(drhU, s);
        envoyer(drhU, plan + "/soumission", Map.of()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COUT_MANQUANT"));
    }

    @Test
    void chaque_direction_ne_voit_que_ses_formations_et_ses_agents() throws Exception {
        long mien = creerDossier(drhU, comptabilite);
        long autre = creerDossier(drhU, autreDirection);
        jdbc.sql("UPDATE rh.agent SET date_entree = ? WHERE id = ?").params(jour.minusYears(1), mien).update();
        proposer(directeur, saisie(comptabilite, "Excel"));
        proposer(drhU, saisie(autreDirection, "Droit des assurances"));
        lire(directeur).andExpect(jsonPath("$.formations[*].intitule", contains("Excel")));
        lire(drhU).andExpect(jsonPath("$.formations", hasSize(2)));
        mvc.perform(get("/api/rh/formations-prevues/agents").with(en(directeur))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + mien + ")].recent", contains(true)))
                .andExpect(jsonPath("$[?(@.id == " + autre + ")]").doesNotExist());
        // Le dossier d'un autre agent reste fermé à la direction.
        aVenir(directeur, mien).andExpect(status().isNotFound());
    }

    @Test
    void la_direction_corrige_ou_retire_sa_proposition_avant_la_reponse_de_la_rh() throws Exception {
        long f = proposer(directeur, saisie(comptabilite, "Excel"));
        remplacer(directeur, "/api/rh/formations-prevues/" + f, saisie(comptabilite, "Excel avancé"))
                .andExpect(status().isNoContent());
        lire(directeur).andExpect(jsonPath("$.formations[0].intitule").value("Excel avancé"));
        Utilisateur collegue = avecRole("fordir2", "DIRECTEUR", da);
        supprimer(collegue, f).andExpect(status().isForbidden());
        supprimer(directeur, f).andExpect(status().isNoContent());
        lire(directeur).andExpect(jsonPath("$.formations", hasSize(0)));
    }

    @Test
    void la_rh_note_l_envoi_a_l_omrh_et_recoit_un_seul_rappel_apres_la_formation() throws Exception {
        long f = proposer(drhU, saisie(comptabilite, "Excel"));
        envoyer(drhU, plan + "/omrh", Map.of("le", jour.plusDays(1).toString())).andExpect(status().isUnprocessableContent());
        envoyer(drhU, plan + "/omrh", Map.of("le", jour.toString(), "reference", "DRH-40")).andExpect(status().isNoContent());
        lire(drhU).andExpect(jsonPath("$.omrhReference").value("DRH-40"));

        soumettreEtApprouver(dg);
        plans.rappeler();
        assertThat(avisRecus(drhU, "FORMATION_A_CLORE")).as("sans dates, pas de rappel").isZero();
        jdbc.sql("UPDATE rh.formation_prevue SET date_debut = ?, date_fin = ? WHERE id = ?")
                .params(jour.minusDays(3), jour.minusDays(1), f).update();
        plans.rappeler();
        plans.rappeler();
        assertThat(avisRecus(drhU, "FORMATION_A_CLORE")).isEqualTo(1);
    }

    // Outils ------------------------------------------------------------------------------------------

    private Map<String, Object> saisie(Direction d, String intitule) {
        return new HashMap<>(Map.of("directionId", d.getId(), "intitule", intitule, "objectif", "Mieux tenir les comptes",
                "nature", "PERFECTIONNEMENT", "etranger", false, "trimestre", 2, "nombre", 3, "cout", 45000));
    }

    /** Du premier jour de l'exercice à aujourd'hui : dates valables quel que soit le jour du test. */
    private Map<String, Object> dates() {
        return Map.of("organisme", "ENAPP", "lieu", "Port-au-Prince",
                "dateDebut", calendrier.debutExercice(exercice).toString(), "dateFin", jour.toString());
    }

    private void refuser(String champ, Object valeur, String code) throws Exception {
        Map<String, Object> s = saisie(comptabilite, "Excel");
        s.put(champ, valeur);
        envoyer(directeur, plan + "/formations", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(code));
    }

    private long proposer(Utilisateur u, Map<String, Object> s) throws Exception {
        return ((Number) JsonPath.read(envoyer(u, plan + "/formations", s).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private ResultActions retenir(long f) throws Exception {
        return envoyer(drhU, "/api/rh/formations-prevues/" + f + "/retenue", Map.of());
    }

    private ResultActions annuler(Utilisateur u, long f) throws Exception {
        return envoyer(u, "/api/rh/formations-prevues/" + f + "/annulation", Map.of("motif", "Organisme indisponible"));
    }

    private ResultActions supprimer(Utilisateur u, long f) throws Exception {
        return mvc.perform(delete("/api/rh/formations-prevues/" + f).with(en(u)).with(csrf()));
    }

    private ResultActions decider(Utilisateur u, boolean approuver) throws Exception {
        return envoyer(u, plan + "/decision", Map.of("approuver", approuver, "motif", "À revoir"));
    }

    private void soumettreEtApprouver(Utilisateur u) throws Exception {
        envoyer(drhU, plan + "/soumission", Map.of()).andExpect(status().isNoContent());
        decider(u, true).andExpect(status().isNoContent());
    }

    private ResultActions lire(Utilisateur u) throws Exception {
        return mvc.perform(get(plan).with(en(u))).andExpect(status().isOk());
    }

    private ResultActions aVenir(Utilisateur u, long agentId) throws Exception {
        return mvc.perform(get("/api/rh/agents/" + agentId + "/formations-a-venir").with(en(u)));
    }

    private String etat(long f) {
        return jdbc.sql("SELECT etat FROM rh.formation_prevue WHERE id = ?").param(f).query(String.class).single();
    }

    private String etatPlan() {
        return jdbc.sql("SELECT etat FROM rh.plan_formation WHERE exercice = ?").param(exercice).query(String.class).single();
    }

    private long avisRecus(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }
}
