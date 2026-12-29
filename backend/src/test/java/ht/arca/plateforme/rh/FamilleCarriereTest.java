package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Famille et événements de carrière du dossier (Orelus, 22 déc.), durées du décret du 17 mai 2005. */
class FamilleCarriereTest extends TestRhBase {

    Utilisateur drhTitulaire, gestionnaire;
    long dossier;
    String proches, carriere;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        drhTitulaire = avecRole("drhfc", "DIRECTEUR_RH", null);
        gestionnaire = avecRole("gestfc", "GESTIONNAIRE_RH", null);
        dossier = creerDossier(drhTitulaire, comptabilite);
        proches = "/api/rh/agents/" + dossier + "/proches";
        carriere = "/api/rh/agents/" + dossier + "/carriere";
    }

    private static Map<String, Object> enfant() {
        return new HashMap<>(Map.of("lien", "ENFANT", "nom", "Pierre", "prenom", "Anna",
                "dateNaissance", "2018-05-02", "aCharge", true));
    }

    private static Map<String, Object> position(String type, String motif, String debut, String fin) {
        Map<String, Object> m = new HashMap<>(Map.of("type", type, "dateEffet", debut));
        m.put("dateFin", fin);
        m.put("motifDisponibilite", motif);
        m.put("organisme", "Ministère de la Santé publique");
        return m;
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id")).longValue();
    }

    private void refuse(ResultActions r, String code) throws Exception {
        r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void un_proche_s_ajoute_se_modifie_et_se_retire() throws Exception {
        long p = id(envoyer(gestionnaire, proches, enfant()));
        mvc.perform(get(proches).with(en(gestionnaire))).andExpect(jsonPath("$[0].aCharge").value(true));

        Map<String, Object> m = enfant();
        m.put("telephone", "+509 3712-3456");
        remplacer(drhTitulaire, proches + "/" + p + "?version=0", m).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        remplacer(drhTitulaire, proches + "/" + p + "?version=0", m).andExpect(status().isConflict());

        // Le journal ne garde pas le nom du proche.
        String trace = jdbc.sql("SELECT string_agg(j::text, ' ') FROM socle.journal_audit j "
                + "WHERE entite_type = 'proche' AND entite_id = ?").params(String.valueOf(p)).query(String.class).single();
        assertThat(trace).contains("ENFANT").doesNotContain("Anna");

        mvc.perform(delete(proches + "/" + p).with(en(gestionnaire)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(delete(proches + "/" + p).with(en(drhTitulaire)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(proches).with(en(drhTitulaire))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void les_beneficiaires_de_la_pension_sont_des_proches_du_dossier() throws Exception {
        long p = id(envoyer(gestionnaire, proches, enfant()).andExpect(jsonPath("$.beneficiairePension").value(false)));
        Map<String, Object> m = enfant();
        m.put("beneficiairePension", true);
        long demande = id(envoyer(gestionnaire, proches + "/" + p + "/demandes-modification", Map.of("saisie", m))
                .andExpect(jsonPath("$.changements.length()").value(1))
                .andExpect(jsonPath("$.changements[0].champ").value("beneficiairePension")));
        envoyer(drhTitulaire, "/api/rh/demandes-modification/" + demande + "/decision", Map.of("accepter", true))
                .andExpect(status().isOk());
        mvc.perform(get(proches).with(en(gestionnaire))).andExpect(jsonPath("$[0].beneficiairePension").value(true));

        // Une demande faite avant cet ajout ne retire pas le bénéficiaire.
        m.put("prenom", "Annabelle");
        long ancienne = id(envoyer(gestionnaire, proches + "/" + p + "/demandes-modification", Map.of("saisie", m)));
        jdbc.sql("UPDATE rh.demande_modification SET contenu = contenu - 'beneficiairePension' WHERE id = ?")
                .param(ancienne).update();
        envoyer(drhTitulaire, "/api/rh/demandes-modification/" + ancienne + "/decision", Map.of("accepter", true))
                .andExpect(status().isOk());
        mvc.perform(get(proches).with(en(gestionnaire))).andExpect(jsonPath("$[0].prenom").value("Annabelle"))
                .andExpect(jsonPath("$[0].beneficiairePension").value(true));
    }

    /** Décret du 9 octobre 2015, art. 12 : conjoint marié et enfants seulement. */
    @Test
    void seuls_les_ayants_droit_du_decret_recoivent_la_pension() throws Exception {
        Map<String, Object> m = enfant();
        m.put("beneficiairePension", true);
        m.put("lien", "MERE");
        refuse(envoyer(gestionnaire, proches, m), "BENEFICIAIRE_NON_PREVU");
        m.put("lien", "ENFANT");
        m.put("dateNaissance", LocalDate.now().minusYears(26).toString());
        refuse(envoyer(gestionnaire, proches, m), "BENEFICIAIRE_NON_PREVU");
        m.put("incapacite", true);
        envoyer(gestionnaire, proches, m).andExpect(status().isCreated()).andExpect(jsonPath("$.incapacite").value(true));
        m.remove("dateNaissance");
        refuse(envoyer(gestionnaire, proches, m), "NAISSANCE_MANQUANTE");

        m.put("lien", "CONJOINT");
        jdbc.sql("UPDATE rh.agent SET etat_civil = 'PLACE'").update();
        refuse(envoyer(gestionnaire, proches, m), "BENEFICIAIRE_NON_PREVU");
        jdbc.sql("UPDATE rh.agent SET etat_civil = 'MARIE'").update();
        envoyer(gestionnaire, proches, m).andExpect(status().isCreated()).andExpect(jsonPath("$.incapacite").value(false));
    }

    @Test
    void saisies_de_proche_refusees() throws Exception {
        Map<String, Object> m = enfant();
        m.put("dateNaissance", LocalDate.now().plusDays(2).toString());
        refuse(envoyer(gestionnaire, proches, m), "DATES_INCOHERENTES");
        m = enfant();
        m.remove("prenom");
        refuse(envoyer(gestionnaire, proches, m), "CHAMP_OBLIGATOIRE");
    }

    @Test
    void l_agent_voit_sa_famille_et_sa_carriere_pas_celles_des_autres() throws Exception {
        envoyer(gestionnaire, proches, enfant());
        Utilisateur agent = agent("titulaire", comptabilite);
        for (String url : List.of(proches, carriere)) {
            mvc.perform(get(url).with(en(agent))).andExpect(status().isNotFound());
        }
        remplacer(drhTitulaire, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", agent.getId()))
                .andExpect(status().isOk());
        for (String url : List.of(proches, carriere)) {
            mvc.perform(get(url).with(en(agent))).andExpect(status().isOk());
        }
        envoyer(agent, proches, enfant()).andExpect(status().isForbidden());
    }

    @Test
    void la_titularisation_met_a_jour_le_dossier_si_demande() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("statutEmploi", "STAGIAIRE");
        String r = envoyer(drhTitulaire, "/api/rh/agents", s).andReturn().getResponse().getContentAsString();
        String agent = "/api/rh/agents/" + JsonPath.read(r, "$.agent.id");
        Map<String, Object> t = new HashMap<>(Map.of("type", "TITULARISATION", "dateEffet", "2025-04-01",
                "grade", "Grade 3", "poste", "Comptable principal", "appliquerAuDossier", true));

        // Le gestionnaire ajoute l'événement, mais ne modifie pas le dossier par ce biais.
        envoyer(gestionnaire, agent + "/carriere", t).andExpect(status().isForbidden());
        mvc.perform(get(agent + "/carriere").with(en(drhTitulaire))).andExpect(jsonPath("$.evenements.length()").value(0));

        t.put("dateEffet", LocalDate.now().plusMonths(1).toString());
        refuse(envoyer(drhTitulaire, agent + "/carriere", t), "EFFET_FUTUR");
        t.put("dateEffet", "2025-04-01");
        id(envoyer(drhTitulaire, agent + "/carriere", t));
        mvc.perform(get(agent).with(en(drhTitulaire)))
                .andExpect(jsonPath("$.agent.statutEmploi").value("FONCTIONNAIRE"))
                .andExpect(jsonPath("$.agent.poste").value("Comptable principal"))
                .andExpect(jsonPath("$.agent.telephone").value("+509 3700 0000"));
    }

    @Test
    void durees_du_decret() throws Exception {
        refuse(envoyer(drhTitulaire, carriere, position("DETACHEMENT", null, "2025-01-01", "2027-01-01")), "DUREE_DEPASSEE");
        refuse(envoyer(drhTitulaire, carriere, position("DETACHEMENT", null, "2025-01-01", null)), "DATE_FIN_OBLIGATOIRE");
        refuse(envoyer(drhTitulaire, carriere, position("DISPONIBILITE", "CONVENANCES", "2025-01-01", "2026-01-01")), "DUREE_DEPASSEE");
        refuse(envoyer(drhTitulaire, carriere, position("DISPONIBILITE", "DISCIPLINE", "2025-01-01", "2025-04-01")), "DUREE_DEPASSEE");
        refuse(envoyer(drhTitulaire, carriere, position("DISPONIBILITE", null, "2025-01-01", "2025-04-01")), "MOTIF_OBLIGATOIRE");
        refuse(envoyer(drhTitulaire, carriere, position("PROLONGATION_STAGE", null, "2025-01-01", "2025-07-01")), "DUREE_DEPASSEE");
        refuse(envoyer(drhTitulaire, carriere, Map.of("type", "PROMOTION", "dateEffet", "2025-01-01")), "PROMOTION_INCOMPLETE");
        refuse(envoyer(drhTitulaire, carriere, Map.of("type", "REINTEGRATION", "dateEffet", "2025-01-01")), "REINTEGRATION_SANS_POSITION");
        id(envoyer(drhTitulaire, carriere, position("DETACHEMENT", null, "2025-01-01", "2026-12-31")));
    }

    @Test
    void une_disponibilite_se_renouvelle_une_seule_fois() throws Exception {
        id(envoyer(drhTitulaire, carriere, position("DISPONIBILITE", "CONVENANCES", "2022-01-01", "2022-12-31")));
        refuse(envoyer(drhTitulaire, carriere, position("DISPONIBILITE", "CONVENANCES", "2022-06-01", "2023-05-31")), "POSITIONS_CHEVAUCHEES");
        id(envoyer(drhTitulaire, carriere, position("DISPONIBILITE", "CONVENANCES", "2023-01-01", "2023-12-31")));
        refuse(envoyer(drhTitulaire, carriere, position("DISPONIBILITE", "CONVENANCES", "2024-01-01", "2024-12-31")), "RENOUVELLEMENT_DEPASSE");
    }

    @Test
    void la_position_du_jour_suit_la_reintegration() throws Exception {
        LocalDate jour = LocalDate.now();
        long d = id(envoyer(drhTitulaire, carriere, position("DETACHEMENT", null, jour.minusMonths(6).toString(),
                jour.minusDays(10).toString())));
        mvc.perform(get(carriere).with(en(drhTitulaire))).andExpect(jsonPath("$.position.type").value("DETACHEMENT"))
                .andExpect(jsonPath("$.position.echue").value(true));
        long r = id(envoyer(drhTitulaire, carriere, Map.of("type", "REINTEGRATION",
                "dateEffet", jour.minusDays(9).toString())));
        mvc.perform(get(carriere).with(en(drhTitulaire))).andExpect(jsonPath("$.position").value(org.hamcrest.Matchers.nullValue()));
        // Le détachement ne se retire pas tant que sa réintégration est au dossier.
        refuse(mvc.perform(delete(carriere + "/" + d).with(en(drhTitulaire)).with(csrf())), "REINTEGRATION_SANS_POSITION");
        mvc.perform(delete(carriere + "/" + r).with(en(drhTitulaire)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete(carriere + "/" + d).with(en(drhTitulaire)).with(csrf())).andExpect(status().isNoContent());
    }

    @Test
    void les_positions_sont_reservees_aux_fonctionnaires() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("statutEmploi", "CONTRACTUEL");
        String r = envoyer(drhTitulaire, "/api/rh/agents", s).andReturn().getResponse().getContentAsString();
        refuse(envoyer(drhTitulaire, "/api/rh/agents/" + JsonPath.read(r, "$.agent.id") + "/carriere",
                position("DETACHEMENT", null, "2025-01-01", "2025-12-31")), "RESERVE_AUX_FONCTIONNAIRES");
    }

    @Test
    void la_modification_du_gestionnaire_attend_un_accord() throws Exception {
        long p = id(envoyer(gestionnaire, proches, enfant()));
        long e = id(envoyer(gestionnaire, carriere, Map.of("type", "PROMOTION", "dateEffet", "2025-10-01", "poste", "Chef comptable")));
        Map<String, Object> m = enfant();
        m.put("prenom", "Annabelle");
        m.put("aCharge", false);
        remplacer(gestionnaire, proches + "/" + p, m).andExpect(status().isForbidden());

        long dp = id(envoyer(gestionnaire, proches + "/" + p + "/demandes-modification", Map.of("saisie", m))
                .andExpect(jsonPath("$.nature").value("PROCHE"))
                .andExpect(jsonPath("$.changements.length()").value(2)));
        long de = id(envoyer(gestionnaire, carriere + "/" + e + "/demandes-modification", Map.of("saisie",
                Map.of("type", "PROMOTION", "dateEffet", "2025-10-01", "poste", "Chef comptable", "grade", "Grade 5")))
                .andExpect(jsonPath("$.changements.length()").value(1)));

        // Acceptation partielle : seul le prénom est retenu.
        envoyer(drhTitulaire, "/api/rh/demandes-modification/" + dp + "/decision",
                Map.of("accepter", true, "champs", List.of("prenom"))).andExpect(status().isOk());
        envoyer(drhTitulaire, "/api/rh/demandes-modification/" + de + "/decision", Map.of("accepter", true))
                .andExpect(status().isOk());
        mvc.perform(get(proches).with(en(gestionnaire))).andExpect(jsonPath("$[0].prenom").value("Annabelle"))
                .andExpect(jsonPath("$[0].aCharge").value(true));
        mvc.perform(get(carriere).with(en(gestionnaire))).andExpect(jsonPath("$.evenements[0].grade").value("Grade 5"));
    }
}
