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
import ht.arca.plateforme.rh.domaine.IntitulePoste;
import ht.arca.plateforme.rh.service.AvisPostesService;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** Postes prévus, occupés et vacants, et circuit des demandes de poste (Orelus, 29 déc. 2026). */
class PostesTest extends TestRhBase {

    @Autowired AvisPostesService avis;
    Utilisateur drhU, directeur, dg, dga;

    @BeforeEach
    void preparer() {
        organigramme();
        drhU = avecRole("posdrh", "DIRECTEUR_RH", null);
        directeur = avecRole("posdir", "DIRECTEUR", da);
        dg = avecRole("posdg", "DIRECTION_GENERALE", null);
        dga = avecRole("posdga", "DGA", null);
    }

    @Test
    void les_places_occupees_suivent_les_dossiers() throws Exception {
        long poste = poste("Comptable", comptabilite, 2);
        verifier(poste, 0, 2, 0);
        long marie = dossier("comptable ", comptabilite);
        long jean = dossier("COMPTABLE", comptabilite);
        verifier(poste, 2, 0, 0);

        // Mutation dans une autre entité : la place se libère, le poste n'y est pas prévu.
        muter(jean, "Comptable", autreDirection);
        verifier(poste, 1, 1, 0);
        assertThat(ligneHorsTableau(autreDirection, "Comptable")).isEqualTo(1);

        // Départ annoncé, puis passé.
        LocalDate jour = LocalDate.now(horloge);
        envoyer(drhU, "/api/rh/agents/" + marie + "/depart",
                Map.of("date", jour.plusDays(20).toString(), "motif", "DEMISSION")).andExpect(status().is2xxSuccessful());
        verifier(poste, 1, 1, 1);
        jdbc.sql("UPDATE rh.agent SET date_depart = ? WHERE id = ?").params(jour.minusDays(1), marie).update();
        verifier(poste, 0, 2, 0);
    }

    @Test
    void un_agent_en_disponibilite_n_occupe_plus_son_poste() throws Exception {
        long poste = poste("Comptable", comptabilite, 1);
        long marie = dossier("Comptable", comptabilite);
        LocalDate jour = LocalDate.now(horloge);
        jdbc.sql("""
                INSERT INTO rh.evenement_carriere (agent_id, type, date_effet, date_fin, motif_disponibilite)
                VALUES (?, 'DISPONIBILITE', ?, ?, 'CONVENANCES')""")
                .params(marie, jour.minusDays(5), jour.plusMonths(6)).update();
        verifier(poste, 0, 1, 0);
    }

    @Test
    void deux_intitules_d_un_meme_poste_comptent_ensemble_et_un_poste_renomme_garde_ses_agents() throws Exception {
        long poste = poste("Secrétaire", comptabilite, 2);
        dossier("secretaire", comptabilite);
        dossier("Secrétaire administrative", comptabilite);
        verifier(poste, 1, 1, 0);

        Map<String, Object> s = saisiePoste("Assistant administratif", comptabilite, 2);
        s.put("autresIntitules", List.of("Secrétaire administrative"));
        remplacer(drhU, "/api/rh/postes/" + poste, s).andExpect(status().isNoContent());
        verifier(poste, 2, 0, 0);

        envoyer(drhU, "/api/rh/postes", saisiePoste("SECRETAIRE", comptabilite, 1))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("POSTE_EXISTANT"));
    }

    @Test
    void la_cle_calculee_en_base_est_celle_de_l_application() {
        // Même expression que dans la migration V6_28 (liste de départ).
        for (String t : List.of("Chef d'équipe – Études", "ÉLÈVE  Ingénieur(e)", "Agent de sécurité", "Français ç/ñ ô")) {
            String cle = jdbc.sql("""
                    SELECT trim(regexp_replace(lower(translate(?,
                        'ÀÂÄÁÃÉÈÊËÍÌÎÏÓÒÔÖÕÚÙÛÜÇÑàâäáãéèêëíìîïóòôöõúùûüçñ',
                        'AAAAAEEEEIIIIOOOOOUUUUCNaaaaaeeeeiiiiooooouuuucn')), '[^a-z0-9]+', ' ', 'g'))""")
                    .param(t).query(String.class).single();
            assertThat(IntitulePoste.cle(t)).isEqualTo(cle);
        }
    }

    @Test
    void la_reprise_ajoute_les_postes_des_dossiers() throws Exception {
        dossier("Archiviste", comptabilite);
        dossier("archiviste", comptabilite);
        envoyer(drhU, "/api/rh/postes/reprise", Map.of()).andExpect(status().isOk());
        assertThat(ligneHorsTableau(comptabilite, "Archiviste")).isZero();
        assertThat(jdbc.sql("SELECT nombre FROM rh.poste_prevu WHERE direction_id = ? AND lower(intitule) = 'archiviste'")
                .param(comptabilite.getId()).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void chacun_voit_ses_entites_et_tout_le_personnel_voit_les_postes_vacants_sans_nom() throws Exception {
        poste("Comptable", comptabilite, 2);
        long juriste = poste("Juriste", autreDirection, 1);
        LocalDate jour = LocalDate.now(horloge);
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("dateNaissance", jour.minusYears(58).plusDays(60).toString());
        s.put("dateEntree", jour.minusYears(10).toString()); // soixante mois cotisés, exigés pour la retraite
        envoyer(drhU, "/api/rh/agents", s).andExpect(status().isCreated());

        // Le directeur ne voit ni l'autre direction, ni la date de la retraite (elle donne l'âge), ni le lien du dossier.
        mvc.perform(get("/api/rh/postes").with(en(directeur))).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes", hasSize(1)))
                .andExpect(jsonPath("$.lignes[0].bientotLibres").value(1))
                .andExpect(jsonPath("$.lignes[0].occupants[0].bientotLibre").value(true))
                .andExpect(jsonPath("$.lignes[0].occupants[0].libreLe").isEmpty())
                .andExpect(jsonPath("$.lignes[0].occupants[0].raison").isEmpty())
                .andExpect(jsonPath("$.lignes[0].occupants[0].agentId").isEmpty());
        mvc.perform(get("/api/rh/postes").with(en(drhU))).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[?(@.directionId == " + comptabilite.getId() + ")].occupants[0].raison",
                        contains("RETRAITE")));

        Utilisateur simple = agent("possimple", comptabilite);
        mvc.perform(get("/api/rh/postes").with(en(simple))).andExpect(status().isForbidden());
        String vacants = mvc.perform(get("/api/rh/postes/vacants").with(en(simple))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat((List<?>) JsonPath.read(vacants, "$[?(@.direction == '" + autreDirection.getLibelle()
                + "' && @.intitule == 'Juriste')]")).hasSize(1);
        assertThat(vacants).doesNotContain("Pierre");
        assertThat(juriste).isPositive();
    }

    @Test
    void la_direction_et_la_rh_sont_prevenues_une_fois_quand_un_poste_se_libere() throws Exception {
        poste("Comptable", comptabilite, 1);
        long marie = dossier("Comptable", comptabilite);
        avis.aviser();
        assertThat(avisRecus(directeur, "POSTE_VACANT")).isZero();

        LocalDate jour = LocalDate.now(horloge);
        envoyer(drhU, "/api/rh/agents/" + marie + "/depart",
                Map.of("date", jour.plusDays(10).toString(), "motif", "DEMISSION")).andExpect(status().is2xxSuccessful());
        avis.aviser();
        avis.aviser();
        assertThat(avisRecus(directeur, "POSTE_A_LIBERER")).isEqualTo(1);

        muter(marie, "Juriste", autreDirection);
        avis.aviser();
        avis.aviser();
        assertThat(avisRecus(directeur, "POSTE_VACANT")).isEqualTo(1);
        assertThat(avisRecus(drhU, "POSTE_VACANT")).isEqualTo(1);

        // Une place ajoutée par la RH n'est pas une place qui se libère.
        poste("Caissier", comptabilite, 3);
        avis.aviser();
        assertThat(avisRecus(directeur, "POSTE_VACANT")).isEqualTo(1);
    }

    @Test
    void un_recrutement_externe_suit_tout_le_circuit() throws Exception {
        long poste = poste("Comptable", comptabilite, 1);
        long demande = demander(pourvoir(poste, 1));
        assertThat(avisRecus(drhU, "POSTE_DEMANDE")).isEqualTo(1);
        // Le directeur ne se voit proposer que sa direction et ses services.
        mvc.perform(get("/api/rh/demandes-poste/entites").with(en(directeur))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + comptabilite.getId() + ")]").exists())
                .andExpect(jsonPath("$[?(@.id == " + drh.getId() + ")]").doesNotExist());

        // La seule place vacante est déjà visée par cette demande.
        envoyer(directeur, "/api/rh/demandes-poste", pourvoir(poste, 1)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("POSTE_NON_VACANT"));
        // Le DG ne décide pas avant la RH.
        decider(dg, demande, true).andExpect(status().isUnprocessableContent());

        verifierRh(demande, "EXTERNE", false).andExpect(status().isNoContent());
        assertThat(avisRecus(dg, "POSTE_A_DECIDER")).isEqualTo(1);
        assertThat(avisRecus(dga, "POSTE_A_DECIDER")).isZero();
        // La RH a répondu : le demandeur ne change plus sa demande.
        remplacer(directeur, "/api/rh/demandes-poste/" + demande, pourvoir(poste, 1))
                .andExpect(status().isUnprocessableContent());

        decider(dga, demande, true).andExpect(status().is4xxClientError());
        decider(dg, demande, true).andExpect(status().isNoContent());
        assertThat(avisRecus(directeur, "POSTE_REPONSE")).isEqualTo(1);

        long nouvelle = dossier("Comptable", comptabilite);
        retenir(demande, nouvelle).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OMRH_OBLIGATOIRE"));
        envoyer(drhU, "/api/rh/demandes-poste/" + demande + "/omrh",
                Map.of("le", LocalDate.now(horloge).toString(), "reference", "DRH-12")).andExpect(status().isNoContent());
        retenir(demande, dossier("Juriste", autreDirection)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("AGENT_PAS_AU_POSTE"));
        mvc.perform(get("/api/rh/demandes-poste/" + demande + "/candidats").with(en(drhU))).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains((int) nouvelle)));
        retenir(demande, nouvelle).andExpect(status().isNoContent());
        assertThat(etat(demande)).isEqualTo("POURVUE");
        verifier(poste, 1, 0, 0);
    }

    @Test
    void une_creation_accordee_ajoute_la_place_et_le_dg_revient_sur_une_ancienne_decision_du_dga() throws Exception {
        long demande = demander(Map.of("nature", "CREER", "directionId", comptabilite.getId(), "intitule", "Auditeur",
                "nombre", 2, "motif", "Nouvelles missions", "profil", "Licence en gestion"));
        verifierRh(demande, "INTERNE", true).andExpect(status().isNoContent());
        decider(dg, demande, true).andExpect(status().isNoContent());
        // Décision d'avant la règle du 29 décembre, prise par le DGA : le DG peut encore y revenir.
        jdbc.sql("UPDATE rh.demande_poste SET decide_a = 'DGA' WHERE id = ?").params(demande).update();
        assertThat(places("Auditeur")).isEqualTo(2);
        // Une création accordée n'est pas un poste qui se libère.
        avis.aviser();
        assertThat(avisRecus(directeur, "POSTE_VACANT")).isZero();

        envoyer(dga, "/api/rh/demandes-poste/" + demande + "/revision", Map.of("motif", "Non"))
                .andExpect(status().isForbidden());
        envoyer(dg, "/api/rh/demandes-poste/" + demande + "/revision", Map.of("motif", "Budget insuffisant"))
                .andExpect(status().isNoContent());
        assertThat(etat(demande)).isEqualTo("REFUSEE");
        assertThat(places("Auditeur")).isZero();
        envoyer(dg, "/api/rh/demandes-poste/" + demande + "/revision", Map.of("motif", "Encore"))
                .andExpect(status().isForbidden());
    }

    @Test
    void la_rh_ou_la_dg_refusent_avec_un_motif() throws Exception {
        long poste = poste("Comptable", comptabilite, 2);
        long premiere = demander(pourvoir(poste, 1));
        envoyer(drhU, "/api/rh/demandes-poste/" + premiere + "/verification", Map.of("accepter", false))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(drhU, "/api/rh/demandes-poste/" + premiere + "/verification",
                Map.of("accepter", false, "avis", "Poste à redéfinir")).andExpect(status().isNoContent());
        assertThat(etat(premiere)).isEqualTo("REFUSEE");

        long seconde = demander(pourvoir(poste, 2));
        verifierRh(seconde, "INTERNE", true).andExpect(status().isNoContent());
        // Le DG décide seul : rien à se réserver.
        envoyer(dg, "/api/rh/demandes-poste/" + seconde + "/reserve", Map.of("reserver", true))
                .andExpect(status().isForbidden());
        decider(dg, seconde, false).andExpect(status().isNoContent());
        assertThat(etat(seconde)).isEqualTo("REFUSEE");
    }

    @Test
    void le_demandeur_corrige_ou_retire_et_un_poste_vise_ne_se_supprime_pas() throws Exception {
        long poste = poste("Comptable", comptabilite, 2);
        long demande = demander(pourvoir(poste, 1));
        remplacer(directeur, "/api/rh/demandes-poste/" + demande, pourvoir(poste, 2)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/rh/postes/" + poste).with(en(drhU)).with(csrf()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEMANDE_EN_COURS"));

        Utilisateur autre = avecRole("posdir2", "DIRECTEUR", autreDirection);
        mvc.perform(delete("/api/rh/demandes-poste/" + demande).with(en(autre)).with(csrf()))
                .andExpect(status().isNotFound());
        envoyer(autre, "/api/rh/demandes-poste", pourvoir(poste, 1)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("POSTE_INCONNU"));
        mvc.perform(delete("/api/rh/demandes-poste/" + demande).with(en(directeur)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/rh/postes/" + poste).with(en(drhU)).with(csrf())).andExpect(status().isNoContent());
    }

    // Outils ------------------------------------------------------------------------------------------

    private static Map<String, Object> saisiePoste(String intitule, Direction entite, int nombre) {
        return new HashMap<>(Map.of("intitule", intitule, "directionId", entite.getId(), "nombre", nombre));
    }

    private long poste(String intitule, Direction entite, int nombre) throws Exception {
        return id(envoyer(drhU, "/api/rh/postes", saisiePoste(intitule, entite, nombre)), "$.id");
    }

    private static long id(ResultActions r, String chemin) throws Exception {
        return ((Number) JsonPath.read(r.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
                chemin)).longValue();
    }

    private long dossier(String poste, Direction entite) throws Exception {
        Map<String, Object> s = saisieAgent(entite);
        s.put("poste", poste);
        return id(envoyer(drhU, "/api/rh/agents", s), "$.agent.id");
    }

    private void muter(long agentId, String poste, Direction entite) throws Exception {
        Map<String, Object> s = saisieAgent(entite);
        s.remove("matricule");
        s.put("poste", poste);
        remplacer(drhU, "/api/rh/agents/" + agentId, s).andExpect(status().isOk());
    }

    private void verifier(long poste, int occupes, int vacants, int bientotLibres) throws Exception {
        String ligne = "$.lignes[?(@.id == " + poste + ")]";
        mvc.perform(get("/api/rh/postes").with(en(drhU))).andExpect(status().isOk())
                .andExpect(jsonPath(ligne + ".occupes", contains(occupes)))
                .andExpect(jsonPath(ligne + ".vacants", contains(vacants)))
                .andExpect(jsonPath(ligne + ".bientotLibres", contains(bientotLibres)));
    }

    private int ligneHorsTableau(Direction entite, String intitule) throws Exception {
        String r = mvc.perform(get("/api/rh/postes").with(en(drhU))).andReturn().getResponse().getContentAsString();
        return ((List<?>) JsonPath.read(r, "$.lignes[?(@.id == null && @.directionId == " + entite.getId()
                + " && @.intitule == '" + intitule + "')]")).size();
    }

    private static Map<String, Object> pourvoir(long poste, int nombre) {
        return Map.of("nature", "POURVOIR", "postePrevuId", poste, "nombre", nombre, "motif", "Départ d'un agent",
                "profil", "Comptable expérimenté");
    }

    private long demander(Map<String, Object> s) throws Exception {
        return id(envoyer(directeur, "/api/rh/demandes-poste", s), "$.id");
    }

    private ResultActions verifierRh(long demande, String recrutement, boolean budget) throws Exception {
        return envoyer(drhU, "/api/rh/demandes-poste/" + demande + "/verification",
                Map.of("accepter", true, "recrutement", recrutement, "budgetPrevu", budget));
    }

    private ResultActions decider(Utilisateur u, long demande, boolean accorder) throws Exception {
        return envoyer(u, "/api/rh/demandes-poste/" + demande + "/decision",
                Map.of("accorder", accorder, "motifRefus", "Pas cette année"));
    }

    private ResultActions retenir(long demande, long agentId) throws Exception {
        return envoyer(drhU, "/api/rh/demandes-poste/" + demande + "/retenus", Map.of("agentId", agentId));
    }

    private String etat(long demande) throws Exception {
        String r = mvc.perform(get("/api/rh/demandes-poste").with(en(directeur))).andReturn().getResponse().getContentAsString();
        return ((List<?>) JsonPath.read(r, "$[?(@.id == " + demande + ")].etat")).getFirst().toString();
    }

    private int places(String intitule) {
        return jdbc.sql("SELECT nombre FROM rh.poste_prevu WHERE direction_id = ? AND intitule = ?")
                .params(comptabilite.getId(), intitule).query(Integer.class).single();
    }

    private long avisRecus(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }
}
