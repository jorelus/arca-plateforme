package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.service.CalendrierConges;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/**
 * L'intérimaire extérieur du DG n'a pas d'accès à SIGA : il signe sur papier et la RH enregistre sa décision avec le document
 * signé (Orelus, 29 déc. 2026).
 */
class DecisionPapierTest extends TestRhBase {

    private static final String SIGNATAIRE = "Paul Michel, Directeur général du Trésor, MEF";

    @Autowired CalendrierConges calendrier;
    Utilisateur rh, dg, dga, directeur, employe;

    @BeforeEach
    void preparer() {
        fixerLeJourDesConges();
        organigramme();
        rh = avecRole("paprh", "DIRECTEUR_RH", null);
        dg = avecRole("papdg", "DIRECTION_GENERALE", null);
        dga = avecRole("papdga", "DGA", null);
        directeur = avecDossier(avecRole("papdir", "DIRECTEUR", da));
        employe = avecDossier(agent("papemp", comptabilite));
        viderLesInterims();
    }

    /** Un intérim en cours changerait les demandes des autres tests. */
    @AfterEach
    void viderLesInterims() {
        jdbc.sql("UPDATE rh.interim SET etat = 'TERMINE' WHERE exterieur_nom IS NOT NULL").update();
        jdbc.sql("DELETE FROM rh.formation_prevue").update();
        jdbc.sql("DELETE FROM rh.plan_formation").update();
    }

    @Test
    void la_rh_enregistre_l_accord_d_un_conge_signe_pendant_l_absence_du_dg() throws Exception {
        avecDossier(dg);
        long conge = conge(directeur, "2027-02-01", "2027-02-05");
        long absence = conge(dg, "2027-01-11", "2027-01-15");
        envoyer(dg, "/api/rh/interims/" + absence + "/exterieur",
                Map.of("nom", "Paul Michel", "fonction", "Directeur général du Trésor, MEF")).andExpect(status().isOk());
        String url = "/api/rh/conges/" + conge;
        Map<String, String> accord = Map.of("accorder", "true", "signeeLe", "2027-01-12", "derogation", "Accordée par l'intérimaire");
        // L'absence n'a pas commencé : seul le DG décide.
        lire(rh, url).andExpect(jsonPath("$.actions.papier").isEmpty());
        decisionPapier(rh, url, true, accord).andExpect(status().isForbidden());

        // Le DG est rentré : ce que l'intérimaire a signé pendant son absence s'enregistre encore.
        horloge.regler(Instant.parse("2027-01-19T14:00:00Z"));
        lire(rh, url).andExpect(jsonPath("$.actions.papier.nom").value("Paul Michel"))
                .andExpect(jsonPath("$.actions.papier.du").value("2027-01-11")).andExpect(jsonPath("$.actions.papier.au").value("2027-01-17"))
                .andExpect(jsonPath("$.actions.traiter").isEmpty());
        for (Utilisateur u : List.of(directeur, dga, employe)) {
            decisionPapier(u, url, true, accord).andExpect(status().is4xxClientError());
        }
        refuse(decisionPapier(rh, url, false, accord), "DOCUMENT_OBLIGATOIRE");
        refuse(decisionPapier(rh, url, true, Map.of("accorder", "true", "signeeLe", "2027-01-18")), "DATE_HORS_INTERIM");
        refuse(decisionPapier(rh, url, true, Map.of("accorder", "true")), "DATE_HORS_INTERIM");
        refuse(decisionPapier(rh, url, true, Map.of("accorder", "false", "signeeLe", "2027-01-12")), "MOTIF_OBLIGATOIRE");

        decisionPapier(rh, url, true, accord).andExpect(status().isOk()).andExpect(jsonPath("$.demande.statut").value("ACCORDEE"))
                .andExpect(jsonPath("$.decisionTitre").value("INTERIM")).andExpect(jsonPath("$.papier.signataire").value(SIGNATAIRE))
                .andExpect(jsonPath("$.papier.signeeLe").value("2027-01-12"))
                .andExpect(jsonPath("$.papier.enregistreePar").value(rh.getNomComplet()));
        // L'historique porte le nom de l'intérimaire, sans code de signature électronique.
        String detail = lire(directeur, url).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(detail, "$.historique[?(@.nature == 'DECISION')].signataire")).containsExactly(SIGNATAIRE);
        assertThat(JsonPath.<List<String>>read(detail, "$.historique[?(@.nature == 'DECISION')].codeVerification")).containsOnlyNulls();
        assertThat(lire(directeur, url + "/decision-papier").andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .isEqualTo("%PDF-1.4");
        lire(employe, url + "/decision-papier").andExpect(status().isNotFound());
        assertThat(avis(dg, "CONGE_DECIDE")).isEqualTo(1);
        decisionPapier(rh, url, true, accord).andExpect(status().isForbidden());
    }

    @Test
    void nul_n_enregistre_la_decision_de_son_propre_conge_et_celui_du_dg_reste_sans_decision() throws Exception {
        avecDossier(rh);
        avecDossier(dg);
        long leSien = conge(rh, "2027-02-01", "2027-02-05");
        long duDg = conge(dg, "2027-03-01", "2027-03-05");
        interimaireExterieur(rh, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 24));
        Map<String, String> accord = Map.of("accorder", "true", "signeeLe", "2026-12-21", "derogation", "Oui");
        lire(rh, "/api/rh/conges/" + leSien).andExpect(jsonPath("$.actions.papier").isEmpty());
        decisionPapier(rh, "/api/rh/conges/" + leSien, true, accord).andExpect(status().isForbidden());
        decisionPapier(rh, "/api/rh/conges/" + duDg, true, accord).andExpect(status().isForbidden());
        // Un collègue de la RH l'enregistre.
        Utilisateur collegue = avecRole("paprh2", "DIRECTEUR_RH", null);
        decisionPapier(collegue, "/api/rh/conges/" + leSien, true, accord).andExpect(status().isOk());
    }

    @Test
    void la_drh_enregistre_la_decision_d_un_pret() throws Exception {
        horloge.reinitialiser(); // la demande porte l'heure réelle
        LocalDate jour = LocalDate.now(horloge);
        long agent = jdbc.sql("SELECT id FROM rh.agent WHERE utilisateur_id = ?").params(employe.getId()).query(Long.class).single();
        jdbc.sql("UPDATE rh.agent SET salaire_mensuel = 40000 WHERE id = ?").params(agent).update();
        long id = id(envoyer(employe, "/api/rh/agents/" + agent + "/prets/demandes",
                Map.of("type", "INTERNE", "montant", 60000, "mensualite", 5000)), "$.id");
        interimaireExterieur(rh, jour, jour.plusDays(3));
        String url = "/api/rh/demandes-pret/" + id;
        Map<String, String> refus = Map.of("accorder", "false", "motif", "Budget épuisé", "signeeLe", jour.toString());
        decisionPapier(rh, url, true, refus).andExpect(status().isForbidden()); // la DRH répond d'abord
        envoyer(rh, url + "/decision", Map.of("accorder", true)).andExpect(status().isNoContent());
        lire(rh, "/api/rh/demandes-pret").andExpect(jsonPath("$[?(@.id == " + id + ")].actions.papier.nom").value("Paul Michel"))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].actions.decider").value(false));
        decisionPapier(employe, url, true, refus).andExpect(status().isForbidden());
        decisionPapier(rh, url, true, refus).andExpect(status().isNoContent());
        lire(employe, "/api/rh/agents/" + agent + "/prets").andExpect(jsonPath("$.prets[0].etat").value("REFUSE"))
                .andExpect(jsonPath("$.prets[0].motifRefus").value("Budget épuisé"))
                .andExpect(jsonPath("$.prets[0].papier.signataire").value(SIGNATAIRE));
        lire(employe, url + "/decision-papier").andExpect(status().isOk());
        lire(directeur, url + "/decision-papier").andExpect(status().isNotFound());
    }

    /** « Seul le ministre peut refuser le DG » (Orelus, 30 déc. 2026) : la DRH enregistre sa décision, avec sa lettre. */
    @Test
    void la_drh_enregistre_la_decision_du_ministre_sur_le_pret_du_dg() throws Exception {
        horloge.reinitialiser(); // la demande porte l'heure réelle
        LocalDate jour = LocalDate.now(horloge);
        avecDossier(dg);
        long agent = jdbc.sql("SELECT id FROM rh.agent WHERE utilisateur_id = ?").params(dg.getId()).query(Long.class).single();
        // Un intérimaire extérieur remplace le DG : il ne décide pas pour autant de son prêt.
        interimaireExterieur(rh, jour, jour.plusDays(3));
        lire(rh, "/api/rh/interims").andExpect(status().isOk()); // l'absent peut ne plus avoir de compte
        long id = id(envoyer(dg, "/api/rh/agents/" + agent + "/prets/demandes",
                Map.of("type", "INTERNE", "montant", 60000, "mensualite", 5000)), "$.id");
        assertThat(avis(rh, "PRET_A_DECIDER")).isEqualTo(1);
        lire(dg, "/api/rh/agents/" + agent + "/prets").andExpect(jsonPath("$.ministreDecide").value(true));
        String url = "/api/rh/demandes-pret/" + id;
        String ligne = "$[?(@.id == " + id + ")].actions";
        lire(rh, "/api/rh/demandes-pret").andExpect(jsonPath(ligne + ".papier.fonction").value("Ministre de l'Économie et des Finances"))
                .andExpect(jsonPath(ligne + ".papier.nom").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())))
                .andExpect(jsonPath(ligne + ".decider").value(false));
        Map<String, String> accord = Map.of("accorder", "true", "signataire", "Marie Joseph", "signeeLe", jour.toString());
        for (Utilisateur u : List.of(dg, dga, employe)) {
            decisionPapier(u, url, true, accord).andExpect(status().isForbidden());
        }
        refuse(decisionPapier(rh, url, false, accord), "DOCUMENT_OBLIGATOIRE");
        refuse(decisionPapier(rh, url, true, Map.of("accorder", "true", "signeeLe", jour.toString())), "SIGNATAIRE_OBLIGATOIRE");
        refuse(decisionPapier(rh, url, true, Map.of("accorder", "true", "signataire", "Marie Joseph",
                "signeeLe", jour.minusDays(1).toString())), "DATE_SIGNATURE");
        refuse(decisionPapier(rh, url, true, Map.of("accorder", "false", "signataire", "Marie Joseph",
                "signeeLe", jour.toString())), "MOTIF_OBLIGATOIRE");
        decisionPapier(rh, url, true, accord).andExpect(status().isNoContent());
        lire(dg, "/api/rh/agents/" + agent + "/prets").andExpect(jsonPath("$.prets[0].etat").value("ACCORDE"))
                .andExpect(jsonPath("$.prets[0].decideA").value("MINISTRE"))
                .andExpect(jsonPath("$.prets[0].papier.signataire").value("Marie Joseph, Ministre de l'Économie et des Finances"))
                .andExpect(jsonPath("$.prets[0].papier.enregistreePar").value(rh.getNomComplet()));
        assertThat(avis(dg, "PRET_ACCORDE")).isEqualTo(1);
        lire(dg, url + "/decision-papier").andExpect(status().isOk());
        decisionPapier(rh, url, true, accord).andExpect(status().isForbidden());
    }

    @Test
    void la_rh_enregistre_la_decision_d_une_demande_de_poste() throws Exception {
        horloge.reinitialiser(); // la demande porte l'heure réelle
        LocalDate jour = LocalDate.now(horloge);
        long id = id(envoyer(directeur, "/api/rh/demandes-poste", Map.of("nature", "CREER", "directionId", comptabilite.getId(),
                "intitule", "Archiviste", "nombre", 1, "motif", "Archives en retard", "profil", "Expérience")), "$.id");
        interimaireExterieur(rh, jour, jour.plusDays(3));
        String url = "/api/rh/demandes-poste/" + id;
        Map<String, String> accord = Map.of("accorder", "true", "signeeLe", jour.toString());
        decisionPapier(rh, url, true, accord).andExpect(status().isForbidden()); // pas encore vérifiée
        envoyer(rh, url + "/verification", Map.of("accepter", true, "recrutement", "INTERNE", "budgetPrevu", true))
                .andExpect(status().isNoContent());
        decisionPapier(directeur, url, true, accord).andExpect(status().isForbidden());
        decisionPapier(rh, url, true, accord).andExpect(status().isNoContent());
        String ligne = "$[?(@.id == " + id + ")]";
        lire(directeur, "/api/rh/demandes-poste").andExpect(jsonPath(ligne + ".etat").value("ACCORDEE"))
                .andExpect(jsonPath(ligne + ".papier.signataire").value(SIGNATAIRE))
                .andExpect(jsonPath(ligne + ".actions.reviser").value(false));
        lire(directeur, url + "/decision-papier").andExpect(status().isOk());
    }

    @Test
    void la_rh_enregistre_les_decisions_successives_d_un_plan_de_formation() throws Exception {
        String plan = "/api/rh/plans-formation/" + calendrier.exercice(LocalDate.now(horloge));
        envoyer(rh, plan + "/formations", Map.of("directionId", comptabilite.getId(), "intitule", "Excel", "objectif", "Mieux compter",
                "nature", "PERFECTIONNEMENT", "etranger", false, "trimestre", 2, "nombre", 3, "cout", 45000)).andExpect(status().isCreated());
        interimaireExterieur(rh, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 24));
        envoyer(rh, plan + "/soumission", Map.of()).andExpect(status().isNoContent());
        decisionPapier(rh, plan, true, Map.of("accorder", "false", "motif", "Trop cher", "signeeLe", "2026-12-21")).andExpect(status().isNoContent());
        lire(rh, plan).andExpect(jsonPath("$.etat").value("PREPARATION")).andExpect(jsonPath("$.motifRenvoi").value("Trop cher"));
        horloge.regler(Instant.parse("2026-12-22T14:00:00Z"));
        envoyer(rh, plan + "/soumission", Map.of()).andExpect(status().isNoContent());
        decisionPapier(rh, plan, true, Map.of("accorder", "true", "signeeLe", "2026-12-22")).andExpect(status().isNoContent());
        lire(rh, plan).andExpect(jsonPath("$.etat").value("APPROUVE")).andExpect(jsonPath("$.papier.signeeLe").value("2026-12-22"))
                .andExpect(jsonPath("$.formations[0].etat").value("APPROUVEE"));
    }

    private long conge(Utilisateur u, String debut, String fin) throws Exception {
        long annuel = jdbc.sql("SELECT id FROM rh.type_conge WHERE code = 'ANNUEL'").query(Long.class).single();
        return id(envoyer(u, "/api/rh/conges", new HashMap<>(Map.of("typeId", annuel, "dateDebut", debut, "dateFin", fin,
                "signature", "MotDePasse-2026"))), "$.demande.id");
    }

    private ResultActions lire(Utilisateur u, String url) throws Exception {
        return mvc.perform(get(url).with(en(u)));
    }

    private static long id(ResultActions r, String chemin) throws Exception {
        return ((Number) JsonPath.read(r.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), chemin)).longValue();
    }

    private static void refuse(ResultActions r, String code) throws Exception {
        r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));
    }

    private long avis(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }
}
