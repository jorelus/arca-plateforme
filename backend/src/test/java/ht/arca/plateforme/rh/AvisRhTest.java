package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.service.AvisRhService;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Avis du matin à la RH : retours de congé et anniversaires, une seule fois par jour. */
class AvisRhTest extends TestRhBase {

    @Autowired AvisRhService avis;
    Utilisateur gestionnaire;
    Utilisateur ailleurs;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("rhavis", "GESTIONNAIRE_RH", comptabilite);
        ailleurs = avecRole("rhavis2", "GESTIONNAIRE_RH", autreDirection);
    }

    @Test
    void la_rh_est_avisee_des_retours_de_conge_et_des_anniversaires_une_seule_fois() throws Exception {
        LocalDate jour = LocalDate.now(horloge);
        Utilisateur large = avecRole("rhavisl", "DIRECTEUR_RH", null);
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("dateNaissance", jour.minusYears(35).toString());
        String r = envoyer(large, "/api/rh/agents", s).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long agentId = ((Number) JsonPath.read(r, "$.agent.id")).longValue();
        jdbc.sql("""
                INSERT INTO rh.demande_conge (agent_id, direction_id, type_conge_id, exercice, date_debut, date_fin,
                    date_reprise, jours_ouvrables, statut, saisie_par, soumise_le)
                SELECT ?, ?, id, ?, ?, ?, ?, 5, 'ACCORDEE', ?, now() FROM rh.type_conge WHERE code = 'ANNUEL'""")
                .params(agentId, comptabilite.getId(), jour.getYear(), jour.minusDays(9), jour.minusDays(3), jour,
                        large.getId())
                .update();

        avis.aviser();
        avis.aviser();

        assertThat(titres(gestionnaire, "RETOUR_CONGE")).hasSize(1).first().asString().startsWith("Retour de congé : ");
        assertThat(titres(gestionnaire, "ANNIVERSAIRE")).hasSize(1);
        assertThat(titres(ailleurs, "RETOUR_CONGE")).isEmpty();
        assertThat(titres(ailleurs, "ANNIVERSAIRE")).isEmpty();
    }

    @Test
    void le_chef_de_service_ou_a_defaut_le_directeur_est_prevenu_du_retour_de_conge() throws Exception {
        Utilisateur large = avecRole("rhretour", "DIRECTEUR_RH", null);
        Utilisateur directeur = avecRole("dirretour", "DIRECTEUR", da);
        Utilisateur autreDirecteur = avecRole("dirailleurs", "DIRECTEUR", autreDirection);
        long agentId = creer(large, saisieAgent(comptabilite));

        // Service sans chef : le directeur est prévenu.
        long premiere = retourAujourdhui(agentId, large);
        avis.aviser();
        avis.aviser();
        assertThat(liens(directeur)).containsExactly("/rh/conges/" + premiere);
        mvc.perform(get("/api/rh/conges/" + premiere).with(en(directeur))).andExpect(status().isOk());
        assertThat(liens(autreDirecteur)).isEmpty();

        // Avec un chef de service : c'est lui, et plus le directeur.
        Utilisateur chef = avecRole("chefretour", "CHEF_SERVICE", comptabilite);
        long deuxieme = retourAujourdhui(creer(large, saisieAgent(comptabilite)), large);
        avis.aviser();
        assertThat(liens(chef)).containsExactly("/rh/conges/" + deuxieme);
        mvc.perform(get("/api/rh/conges/" + deuxieme).with(en(chef))).andExpect(status().isOk());
        assertThat(liens(directeur)).hasSize(1);

        // Le chef de service revient lui-même : son directeur est prévenu, pas lui.
        long dossierChef = creer(large, saisieAgent(comptabilite));
        jdbc.sql("UPDATE rh.agent SET utilisateur_id = ? WHERE id = ?").params(chef.getId(), dossierChef).update();
        long troisieme = retourAujourdhui(dossierChef, large);
        avis.aviser();
        assertThat(liens(directeur)).containsExactlyInAnyOrder("/rh/conges/" + premiere, "/rh/conges/" + troisieme);
        assertThat(liens(chef)).hasSize(1);
    }

    /** Congé accordé dont la reprise tombe aujourd'hui. */
    private long retourAujourdhui(long agentId, Utilisateur saisiePar) {
        LocalDate jour = LocalDate.now(horloge);
        return jdbc.sql("""
                INSERT INTO rh.demande_conge (agent_id, direction_id, type_conge_id, exercice, date_debut, date_fin,
                    date_reprise, jours_ouvrables, statut, saisie_par, soumise_le)
                SELECT ?, ?, id, ?, ?, ?, ?, 5, 'ACCORDEE', ?, now() FROM rh.type_conge WHERE code = 'ANNUEL'
                RETURNING id""")
                .params(agentId, comptabilite.getId(), jour.getYear(), jour.minusDays(9), jour.minusDays(3), jour,
                        saisiePar.getId())
                .query(Long.class).single();
    }

    private List<String> liens(Utilisateur u) {
        return jdbc.sql("SELECT lien FROM socle.notification WHERE destinataire_id = ? AND type = 'RETOUR_CONGE'")
                .params(u.getId()).query(String.class).list();
    }

    @Test
    void la_rh_est_avisee_d_une_fin_de_contrat_puis_de_la_nouvelle_date_apres_renouvellement() throws Exception {
        LocalDate jour = LocalDate.now(horloge);
        Utilisateur drhU = avecRole("rhechd", "DIRECTEUR_RH", null);
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("statutEmploi", "CONTRACTUEL");
        s.put("dateContrat", jour.minusMonths(11).toString());
        s.put("dateFinContrat", jour.minusYears(1).toString());
        envoyer(drhU, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DATES_INCOHERENTES"));
        s.put("dateFinContrat", jour.plusDays(61).toString());
        long id = creer(drhU, s);

        avis.aviserEcheances();
        assertThat(titres(gestionnaire, "FIN_CONTRAT")).isEmpty();

        finContrat(id, jour.plusDays(60));
        // L'envoi de 7 h ne porte pas les échéances : elles partent à 10 h (Orelus, 29 déc.).
        avis.aviser();
        assertThat(titres(gestionnaire, "FIN_CONTRAT")).isEmpty();
        avis.aviserEcheances();
        avis.aviserEcheances();
        assertThat(titres(gestionnaire, "FIN_CONTRAT")).hasSize(1);
        assertThat(titres(ailleurs, "FIN_CONTRAT")).isEmpty();
        mvc.perform(get("/api/rh/tableau-de-bord").with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.echeances.total").value(1))
                .andExpect(jsonPath("$.echeances.lignes[0].agentId").value(id));

        // Contrat renouvelé : la nouvelle date est annoncée à son tour, puis signalée une fois passée.
        finContrat(id, jour.plusDays(30));
        avis.aviserEcheances();
        assertThat(titres(gestionnaire, "FIN_CONTRAT")).hasSize(2);
        finContrat(id, jour.minusDays(1));
        avis.aviserEcheances();
        avis.aviserEcheances();
        assertThat(titres(gestionnaire, "FIN_CONTRAT_DEPASSEE")).hasSize(1);
    }

    @Test
    void stage_disponibilite_et_retraite_sont_suivis_jusqu_a_la_mise_a_jour_du_dossier() throws Exception {
        LocalDate jour = LocalDate.now(horloge);
        Utilisateur drhU = avecRole("rhechs", "DIRECTEUR_RH", null);

        Map<String, Object> stagiaire = saisieAgent(comptabilite);
        stagiaire.put("statutEmploi", "STAGIAIRE");
        stagiaire.put("dateEntree", jour.minusMonths(7).toString());
        long idStage = creer(drhU, stagiaire);

        long idDispo = creer(drhU, saisieAgent(comptabilite));
        evenement(idDispo, "DISPONIBILITE", jour.minusMonths(6), jour.plusDays(80), "CONVENANCES");

        Map<String, Object> senior = saisieAgent(comptabilite);
        senior.put("dateNaissance", jour.minusYears(58).plusDays(100).toString());
        creer(drhU, senior);

        avis.aviserEcheances();
        assertThat(titres(gestionnaire, "FIN_STAGE_DEPASSEE")).hasSize(1);
        assertThat(titres(gestionnaire, "FIN_DISPONIBILITE")).hasSize(1);
        assertThat(titres(gestionnaire, "RETRAITE")).hasSize(1);

        // Prolongation du stage et réintégration déjà enregistrées : plus rien à signaler pour ces deux agents.
        evenement(idStage, "PROLONGATION_STAGE", jour.minusMonths(1), jour.plusMonths(4), null);
        evenement(idDispo, "REINTEGRATION", jour.plusDays(81), null, null);
        mvc.perform(get("/api/rh/tableau-de-bord").with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.echeances.total").value(1));
    }

    private long creer(Utilisateur u, Map<String, Object> s) throws Exception {
        String r = envoyer(u, "/api/rh/agents", s).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.agent.id")).longValue();
    }

    private void finContrat(long id, LocalDate fin) {
        jdbc.sql("UPDATE rh.agent SET date_fin_contrat = ? WHERE id = ?").params(fin, id).update();
    }

    private void evenement(long agentId, String type, LocalDate effet, LocalDate fin, String motif) {
        jdbc.sql("""
                INSERT INTO rh.evenement_carriere (agent_id, type, date_effet, date_fin, motif_disponibilite)
                VALUES (?, ?, ?, ?, ?)""").param(1, agentId).param(2, type).param(3, effet)
                .param(4, fin, java.sql.Types.DATE).param(5, motif, java.sql.Types.VARCHAR).update();
    }

    @Test
    void ne_le_29_fevrier_on_le_fete_le_28_les_annees_ordinaires() {
        assertThat(AvisRhService.estSonAnniversaire(LocalDate.of(1992, 2, 29), LocalDate.of(2027, 2, 28))).isTrue();
        assertThat(AvisRhService.estSonAnniversaire(LocalDate.of(1992, 2, 29), LocalDate.of(2028, 2, 28))).isFalse();
        assertThat(AvisRhService.estSonAnniversaire(LocalDate.of(1990, 12, 12), LocalDate.of(2026, 12, 12))).isTrue();
    }

    private List<String> titres(Utilisateur u, String type) {
        return jdbc.sql("SELECT titre FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(String.class).list();
    }
}
