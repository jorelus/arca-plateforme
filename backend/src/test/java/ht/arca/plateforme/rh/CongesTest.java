package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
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

/** Congés : circuit d'avis, contrôle DRH, décision DG (RH-02, RG-18, D-41). */
class CongesTest extends TestRhBase {

    Utilisateur rh, chef, directeur, dga, dg, employe;
    long dossierEmploye;
    long annuel;

    @BeforeEach
    void preparer() throws Exception {
        fixerLeJourDesConges();
        organigramme();
        rh = avecRole("rh", "DIRECTEUR_RH", null);
        chef = avecRole("chef", "CHEF_SERVICE", comptabilite);
        directeur = avecRole("dir", "DIRECTEUR", da);
        dga = avecRole("dga", "DGA", null);
        dg = avecRole("dg", "DIRECTION_GENERALE", null);
        employe = agent("employe", comptabilite);
        dossierEmploye = dossierRelie(employe);
        annuel = jdbc.sql("SELECT id FROM rh.type_conge WHERE code = 'ANNUEL'").query(Long.class).single();
    }

    private long dossierRelie(Utilisateur u) throws Exception {
        long id = creerDossier(rh, comptabilite);
        if (u != null) {
            remplacer(rh, "/api/rh/agents/" + id + "/compte", Map.of("utilisateurId", u.getId()));
        }
        return id;
    }

    private ResultActions demander(Utilisateur u, Long agentId, String debut, String fin) throws Exception {
        Map<String, Object> m = new HashMap<>(Map.of("typeId", annuel, "dateDebut", debut, "dateFin", fin, "signature", "MotDePasse-2026"));
        if (agentId != null) {
            m.put("agentId", agentId);
            Long piece = justificatif(u, agentId);
            if (piece != null) {
                m.put("pieceJointeId", piece);
            }
        }
        return envoyer(u, "/api/rh/conges", m);
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.demande.id")).longValue();
    }

    private ResultActions traiter(Utilisateur u, long id, String avis, String commentaire) throws Exception {
        Map<String, Object> m = new HashMap<>(Map.of("avis", avis, "signature", "MotDePasse-2026"));
        if (commentaire != null) {
            m.put("commentaire", commentaire);
        }
        return envoyer(u, "/api/rh/conges/" + id + "/traitement", m);
    }

    @Test
    void circuit_complet_avis_du_chef_de_service_du_directeur_puis_drh_puis_dg() throws Exception {
        long id = id(demander(employe, null, "2027-01-11", "2027-01-15")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.joursOuvrables").value(5))
                .andExpect(jsonPath("$.demande.dateReprise").value("2027-01-18"))
                .andExpect(jsonPath("$.demande.exercice").value("2026-2027"))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Avis du chef de service (supérieur hiérarchique immédiat)")));
        assertThat(notifications(chef, "CONGE_A_TRAITER")).isEqualTo(1);

        // L'ordre est imposé : ni le directeur ni la DG avant leur tour, ni l'agent sur sa propre demande.
        traiter(directeur, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(employe, id, "FAVORABLE", null).andExpect(status().isForbidden());

        traiter(chef, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Avis du directeur"));
        traiter(directeur, id, "DEFAVORABLE", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        // Un avis défavorable est rendu, motivé, et le circuit continue jusqu'à la décision.
        traiter(directeur, id, "DEFAVORABLE", "Clôture des comptes en janvier").andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Contrôle et approbation de la DRH"));
        // Le DGA n'est plus dans le circuit (V6_12) : il ne donne pas d'avis.
        traiter(dga, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(rh, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale"));
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"))
                .andExpect(jsonPath("$.historique[2].avis").value("DEFAVORABLE"))
                .andExpect(jsonPath("$.historique[2].commentaire").value("Clôture des comptes en janvier"))
                .andExpect(jsonPath("$.solde.pris").value(5))
                // 15 jours du droit + 15 reportés de l'exercice 2025-2026 (en service depuis 2024), moins 5 pris.
                .andExpect(jsonPath("$.solde.report").value(15))
                .andExpect(jsonPath("$.solde.restant").value(25));
        assertThat(notifications(employe, "CONGE_ACCORDE")).isEqualTo(1);

        mvc.perform(get("/api/rh/agents/" + dossierEmploye + "/soldes").param("exercice", "2026").with(en(employe)))
                .andExpect(jsonPath("$[0].pris").value(5));
    }

    @Test
    void celui_qui_traite_une_demande_voit_les_absents_de_la_meme_periode() throws Exception {
        long mien = id(demander(employe, null, "2027-01-11", "2027-01-15").andExpect(status().isCreated()));
        Utilisateur collegue = agent("collegue", comptabilite);
        dossierRelie(collegue);
        long autre = id(demander(collegue, null, "2027-01-14", "2027-01-20").andExpect(status().isCreated()));

        mvc.perform(get("/api/rh/conges/" + mien + "/absences").with(en(chef))).andExpect(status().isOk())
                .andExpect(jsonPath("$.effectif").value(2))
                .andExpect(jsonPath("$.absences.length()").value(1))
                .andExpect(jsonPath("$.absences[0].demandeId").value(autre))
                .andExpect(jsonPath("$.absences[0].accordee").value(false));

        // Calendrier du mois : les deux demandes, puis plus rien le mois suivant.
        jdbc.sql("UPDATE rh.demande_conge SET statut = 'ACCORDEE', etape_ordre = NULL WHERE id = ?").param(autre).update();
        mvc.perform(get("/api/rh/conges/calendrier").param("mois", "2027-01").with(en(directeur))).andExpect(status().isOk())
                .andExpect(jsonPath("$.absences.length()").value(2))
                .andExpect(jsonPath("$.absences[?(@.demandeId == " + autre + ")].accordee").value(true))
                .andExpect(jsonPath("$.joursNonOuvrables[0]").value("2027-01-01"));
        mvc.perform(get("/api/rh/conges/calendrier").param("mois", "2027-02").with(en(directeur)))
                .andExpect(jsonPath("$.absences.length()").value(0));

        // Un responsable d'une autre direction ne voit rien ; l'agent n'a pas le calendrier.
        Utilisateur ailleurs = avecRole("dirj", "DIRECTEUR", autreDirection);
        mvc.perform(get("/api/rh/conges/calendrier").param("mois", "2027-01").with(en(ailleurs))).andExpect(status().isOk())
                .andExpect(jsonPath("$.absences.length()").value(0));
        mvc.perform(get("/api/rh/conges/" + mien + "/absences").with(en(ailleurs))).andExpect(status().isNotFound());
        mvc.perform(get("/api/rh/conges/" + mien + "/absences").with(en(employe))).andExpect(status().isNotFound());
        mvc.perform(get("/api/rh/conges/calendrier").param("mois", "2027-01").with(en(employe))).andExpect(status().isForbidden());
    }

    @Test
    void les_jours_feries_et_les_fins_de_semaine_ne_comptent_pas() throws Exception {
        // Du lundi 17 au lundi 24 mai 2027 : le mardi 18 est férié (fête du Drapeau), puis une fin de semaine.
        envoyer(employe, "/api/rh/conges/simulation", Map.of("typeId", annuel, "dateDebut", "2027-05-17", "dateFin", "2027-05-24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joursOuvrables").value(5))
                .andExpect(jsonPath("$.dateReprise").value("2027-05-25"))
                .andExpect(jsonPath("$.solde.acquis").value(15));
    }

    @Test
    void rg18_depasser_le_solde_demande_une_derogation_motivee_de_la_drh() throws Exception {
        // Huit semaines : plus que le droit (15) et le report de l'exercice passé (15) réunis.
        long id = id(demander(employe, null, "2027-02-15", "2027-04-09").andExpect(status().isCreated()));
        traiter(chef, id, "FAVORABLE", null);
        traiter(directeur, id, "FAVORABLE", null);
        traiter(rh, id, "FAVORABLE", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DEPASSE_SOLDE"));
        envoyer(rh, "/api/rh/conges/" + id + "/traitement", Map.of("avis", "FAVORABLE", "signature", "MotDePasse-2026",
                "derogation", "Report accordé par la DG (note du 2 février)"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.derogation").value("Report accordé par la DG (note du 2 février)"));
    }

    @Test
    void la_drh_peut_refuser_et_le_circuit_s_arrete() throws Exception {
        long id = id(demander(employe, null, "2027-04-05", "2027-04-09"));
        traiter(chef, id, "FAVORABLE", null);
        traiter(directeur, id, "FAVORABLE", null);
        traiter(rh, id, "DEFAVORABLE", "Solde de l'exercice déjà engagé").andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("REFUSEE"));
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isUnprocessableContent());
        assertThat(notifications(employe, "CONGE_REFUSE")).isEqualTo(1);
    }

    @Test
    void la_demande_du_chef_de_service_passe_directement_au_directeur() throws Exception {
        dossierRelie(chef);
        long id = id(demander(chef, null, "2027-05-10", "2027-05-12").andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Avis du directeur")));
        mvc.perform(get("/api/rh/conges/" + id).with(en(chef)))
                .andExpect(jsonPath("$.historique[1].nature").value("ETAPE_PASSEE"));
    }

    @Test
    void la_demande_du_directeur_va_directement_au_dg_sans_controle_de_la_drh() throws Exception {
        Utilisateur autreDirecteur = avecRole("dir2", "DIRECTEUR", da);
        long dossierDirecteur = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierDirecteur + "/compte", Map.of("utilisateurId", directeur.getId()));
        // Le DG, supérieur hiérarchique direct du directeur, décide seul (Orelus, 21 déc. 2026).
        long id = id(demander(directeur, null, "2027-05-19", "2027-05-20").andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale")));
        // Rattaché à la direction : pas d'étape du chef de service ; son propre avis de directeur est passé.
        mvc.perform(get("/api/rh/conges/" + id).with(en(directeur)))
                .andExpect(jsonPath("$.historique[1].etapeCode").value("AVIS_DIRECTEUR"))
                .andExpect(jsonPath("$.historique[1].nature").value("ETAPE_PASSEE"));
        traiter(autreDirecteur, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(directeur, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(rh, id, "FAVORABLE", null).andExpect(status().isForbidden());
        // Pas de contrôle de la DRH : l'accord du DG accorde le congé et le déduit du solde.
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"))
                .andExpect(jsonPath("$.solde.pris").value(2));
    }

    @Test
    void le_responsable_d_une_direction_dans_l_organigramme_est_traite_en_directeur() throws Exception {
        // Directeur désigné dans l'organigramme, sans le rôle « Directeur » (cas réel, 22 déc. 2026).
        Utilisateur coordo = agent("coordo", da);
        jdbc.sql("UPDATE socle.direction SET responsable_id = ? WHERE id = ?").param(coordo.getId()).param(da.getId()).update();
        long dossier = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", coordo.getId()));
        long id = id(demander(coordo, null, "2027-05-24", "2027-05-25").andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale")));
        traiter(rh, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"));
    }

    @Test
    void le_role_directeur_attribue_sur_une_autre_entite_ou_apres_le_depot_suffit() throws Exception {
        // Dossier RH dans la DA, rôle « Directeur » attribué sur une autre direction, après le dépôt.
        Utilisateur nouveau = agent("nouveaudir", da);
        long dossier = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", nouveau.getId()));
        long id = id(demander(nouveau, null, "2027-05-24", "2027-05-25"));
        traiter(directeur, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Contrôle et approbation de la DRH"));
        attribuer(nouveau, "DIRECTEUR", autreDirection, java.time.LocalDate.now(horloge).minusDays(1), null);
        conges.passerEtapesDesactivees();
        mvc.perform(get("/api/rh/conges/" + id).with(en(dg)))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale"))
                .andExpect(jsonPath("$.actions.traiter").value("DECISION"));
    }

    @Test
    void la_drh_n_annule_ni_ne_corrige_le_conge_d_un_directeur_accorde_par_le_dg() throws Exception {
        long dossierDirecteur = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierDirecteur + "/compte", Map.of("utilisateurId", directeur.getId()));
        long id = id(demander(directeur, null, "2027-05-26", "2027-05-26"));
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk());
        // La DRH voit la demande et le solde, mais ne fait que contrôler les jours (Orelus, 23 déc. 2026).
        mvc.perform(get("/api/rh/conges/" + id).with(en(rh))).andExpect(status().isOk())
                .andExpect(jsonPath("$.solde.pris").value(1))
                .andExpect(jsonPath("$.actions.annuler").value(false))
                .andExpect(jsonPath("$.actions.corriger").value(false));
        envoyer(rh, "/api/rh/conges/" + id + "/annulation", Map.of("texte", "Erreur")).andExpect(status().isForbidden());
        remplacer(rh, "/api/rh/conges/" + id + "/correction", Map.of("typeId", annuel, "dateDebut", "2027-05-27",
                "dateFin", "2027-05-27", "raison", "Erreur")).andExpect(status().isForbidden());
        // Seule la Direction générale l'annule, avant son début, motif à l'appui.
        mvc.perform(get("/api/rh/conges/" + id).with(en(dg))).andExpect(jsonPath("$.actions.annuler").value(true));
        envoyer(dg, "/api/rh/conges/" + id + "/annulation", Map.of("texte", "Mission reportée")).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ANNULEE"));
        // Une annulation (comme celles faites par la DRH avant la correction) se rétablit par la DG.
        mvc.perform(get("/api/rh/conges/" + id).with(en(rh))).andExpect(jsonPath("$.actions.retablir").value(false));
        envoyer(rh, "/api/rh/conges/" + id + "/retablissement", Map.of("motif", "x", "signature", "MotDePasse-2026"))
                .andExpect(status().isForbidden());
        envoyer(dg, "/api/rh/conges/" + id + "/retablissement", Map.of("motif", "Annulation à tort",
                "signature", "MotDePasse-2026")).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"))
                .andExpect(jsonPath("$.historique[-1].nature").value("REVISION"))
                .andExpect(jsonPath("$.solde.pris").value(1))
                .andExpect(jsonPath("$.actions.retablir").value(false));
        assertThat(notifications(directeur, "CONGE_RETABLI")).isEqualTo(1);
    }

    @Test
    void le_dg_motive_une_derogation_si_le_directeur_depasse_son_solde() throws Exception {
        long dossierDirecteur = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierDirecteur + "/compte", Map.of("utilisateurId", directeur.getId()));
        remplacer(rh, "/api/rh/agents/" + dossierDirecteur + "/soldes", Map.of("typeId", annuel, "exercice", 2026,
                "joursAcquis", 1, "joursReport", 0)).andExpect(status().isOk());
        long id = id(demander(directeur, null, "2027-05-19", "2027-05-20").andExpect(status().isCreated()));
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DEPASSE_SOLDE"));
        envoyer(dg, "/api/rh/conges/" + id + "/traitement", Map.of("avis", "FAVORABLE", "signature", "MotDePasse-2026",
                "derogation", "Mission urgente")).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"))
                .andExpect(jsonPath("$.derogation").value("Mission urgente"));
    }

    @Test
    void une_demande_de_directeur_en_attente_de_la_drh_est_accordee_au_demarrage() throws Exception {
        long dossierDirecteur = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierDirecteur + "/compte", Map.of("utilisateurId", directeur.getId()));
        long id = id(demander(directeur, null, "2027-05-17", "2027-05-18"));
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk());
        // Ancien circuit (DG puis DRH) : la demande attendait le contrôle de la DRH.
        jdbc.sql("UPDATE rh.demande_conge SET statut = 'EN_COURS', etape_ordre = 40, decidee_le = NULL WHERE id = ?")
                .param(id).update();
        conges.passerEtapesDesactivees();
        mvc.perform(get("/api/rh/conges/" + id).with(en(directeur)))
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"));
    }

    @Test
    void desactiver_l_etape_du_dga_fait_passer_les_demandes_qui_l_attendaient() throws Exception {
        long etape = jdbc.sql("SELECT id FROM rh.etape_circuit_conge WHERE code = 'AVIS_DGA'").query(Long.class).single();
        remplacer(rh, "/api/rh/conges/circuit/" + etape, Map.of("actif", true)).andExpect(status().isOk());
        try {
            long dossierDirecteur = creerDossier(rh, da);
            remplacer(rh, "/api/rh/agents/" + dossierDirecteur + "/compte", Map.of("utilisateurId", directeur.getId()));
            long id = id(demander(directeur, null, "2027-05-17", "2027-05-18").andExpect(status().isCreated())
                    .andExpect(jsonPath("$.demande.etapeEnAttente").value("Avis du directeur général adjoint")));
            traiter(dg, id, "FAVORABLE", null).andExpect(status().isForbidden());
            remplacer(rh, "/api/rh/conges/circuit/" + etape, Map.of("actif", false)).andExpect(status().isOk());
            // La demande n'attend plus le DGA : elle passe au DG, qui est prévenu.
            mvc.perform(get("/api/rh/conges/" + id).with(en(directeur)))
                    .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale"));
            assertThat(notifications(dg, "CONGE_A_TRAITER")).isEqualTo(1);
            traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"));
        } finally {
            jdbc.sql("UPDATE rh.etape_circuit_conge SET actif = false WHERE code = 'AVIS_DGA'").update();
        }
    }

    @Test
    void le_refus_du_dg_arrete_la_demande_du_directeur() throws Exception {
        long dossierDirecteur = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierDirecteur + "/compte", Map.of("utilisateurId", directeur.getId()));
        long id = id(demander(directeur, null, "2027-05-17", "2027-05-18"));
        traiter(dg, id, "DEFAVORABLE", "Période chargée").andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("REFUSEE"));
    }

    @Test
    void la_demande_du_drh_passe_le_controle_et_va_a_la_dg() throws Exception {
        Utilisateur chefRh = avecRole("chefrh", "CHEF_SERVICE_RH", null);
        long dossierDrh = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierDrh + "/compte", Map.of("utilisateurId", rh.getId()));
        long id = id(demander(rh, null, "2027-05-17", "2027-05-18").andExpect(status().isCreated()));
        mvc.perform(get("/api/rh/conges/" + id).with(en(rh)))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value(org.hamcrest.Matchers.not("Contrôle et approbation de la DRH")));
        traiter(directeur, id, "FAVORABLE", null).andExpect(status().isOk());
        mvc.perform(get("/api/rh/conges/" + id).with(en(rh)))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale"))
                .andExpect(jsonPath("$.historique[?(@.etapeCode == 'CONTROLE_DRH')].nature").value("ETAPE_PASSEE"));
        traiter(chefRh, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk());
    }

    @org.springframework.beans.factory.annotation.Autowired
    ht.arca.plateforme.rh.service.CongeService conges;

    @Test
    void une_ancienne_demande_du_drh_restee_au_controle_passe_a_la_dg() throws Exception {
        long dossierDrh = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierDrh + "/compte", Map.of("utilisateurId", rh.getId()));
        long id = id(demander(rh, null, "2027-05-17", "2027-05-18").andExpect(status().isCreated()));
        traiter(directeur, id, "FAVORABLE", null).andExpect(status().isOk());
        // Comme avant la correction : la demande attend le contrôle de la DRH.
        jdbc.sql("UPDATE rh.demande_conge SET etape_ordre = 40 WHERE id = ?").param(id).update();
        conges.rattraperDemandesDuDrh();
        mvc.perform(get("/api/rh/conges/" + id).with(en(rh)))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale"));
    }

    @Test
    void le_controle_reste_pour_les_autres_agents_de_la_rh() throws Exception {
        Utilisateur chefRh = avecRole("chefrh", "CHEF_SERVICE_RH", null);
        long dossierChefRh = creerDossier(rh, da);
        remplacer(rh, "/api/rh/agents/" + dossierChefRh + "/compte", Map.of("utilisateurId", chefRh.getId()));
        long id = id(demander(chefRh, null, "2027-05-17", "2027-05-18").andExpect(status().isCreated()));
        traiter(directeur, id, "FAVORABLE", null).andExpect(status().isOk());
        mvc.perform(get("/api/rh/conges/" + id).with(en(chefRh)))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Contrôle et approbation de la DRH"));
    }

    @Test
    void chaque_avis_est_signe_electroniquement() throws Exception {
        // Sans signature, ou avec un mauvais mot de passe : rien n'est enregistré.
        envoyer(employe, "/api/rh/conges", Map.of("typeId", annuel, "dateDebut", "2027-06-07", "dateFin", "2027-06-08"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("SIGNATURE_OBLIGATOIRE"));
        envoyer(employe, "/api/rh/conges", Map.of("typeId", annuel, "dateDebut", "2027-06-07", "dateFin", "2027-06-08",
                "signature", "mauvais")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SIGNATURE_INVALIDE"));
        long id = id(demander(employe, null, "2027-06-07", "2027-06-08").andExpect(status().isCreated()));
        envoyer(chef, "/api/rh/conges/" + id + "/traitement", Map.of("avis", "FAVORABLE", "signature", "faux"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("SIGNATURE_INVALIDE"));
        traiter(chef, id, "FAVORABLE", null).andExpect(status().isOk());
        mvc.perform(get("/api/rh/conges/" + id).with(en(employe)))
                .andExpect(jsonPath("$.historique[0].nature").value("SOUMISSION"))
                .andExpect(jsonPath("$.historique[0].codeVerification").value(org.hamcrest.Matchers.matchesPattern("[2-9A-Z]{4}-[2-9A-Z]{4}")))
                .andExpect(jsonPath("$.historique[1].nature").value("AVIS"))
                .andExpect(jsonPath("$.historique[1].signataire").value(org.hamcrest.Matchers.containsString(chef.getNomComplet())))
                .andExpect(jsonPath("$.historique[1].codeVerification").value(org.hamcrest.Matchers.matchesPattern("[2-9A-Z]{4}-[2-9A-Z]{4}")));
    }

    @Test
    void la_feuille_de_conge_porte_les_avis_et_l_etat_de_carriere() throws Exception {
        long id = id(demander(employe, null, "2027-06-07", "2027-06-11"));
        traiter(chef, id, "FAVORABLE", "Bon pour moi");
        mvc.perform(get("/api/rh/conges/" + id + "/feuille").with(en(employe)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codeType").value("ANNUEL"))
                .andExpect(jsonPath("$.statutEmploi").exists())
                .andExpect(jsonPath("$.anciennete.annees").exists())
                .andExpect(jsonPath("$.etapes[*].code").value(org.hamcrest.Matchers.contains(
                        "AVIS_SUPERIEUR", "AVIS_DIRECTEUR", "CONTROLE_DRH", "DECISION_DG")))
                .andExpect(jsonPath("$.detail.historique[1].etapeCode").value("AVIS_SUPERIEUR"))
                .andExpect(jsonPath("$.detail.historique[1].avis").value("FAVORABLE"));
        // Comme la demande : invisible d'un agent qui n'y a aucune part.
        Utilisateur autre = agent("autre", comptabilite);
        mvc.perform(get("/api/rh/conges/" + id + "/feuille").with(en(autre))).andExpect(status().isNotFound());
    }

    @Test
    void la_rh_saisit_pour_un_agent_qui_a_un_compte_et_le_previent() throws Exception {
        mvc.perform(get("/api/rh/conges/agents-sans-compte").with(en(rh))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + dossierEmploye + ")].avecCompte").value(true));
        long id = id(demander(rh, dossierEmploye, "2027-06-14", "2027-06-18").andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.pourLeCompte").value(true)));
        org.assertj.core.api.Assertions.assertThat(jdbc.sql(
                "SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'CONGE_SAISI_POUR_VOUS'")
                .param(employe.getId()).query(Long.class).single()).isEqualTo(1L);
        mvc.perform(get("/api/rh/conges/" + id).with(en(employe))).andExpect(status().isOk());
    }

    @Test
    void le_chef_saisit_pour_un_employe_sans_compte_de_son_service_seulement() throws Exception {
        long sansCompte = dossierRelie(null);
        long id = id(demander(chef, sansCompte, "2027-06-07", "2027-06-11").andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.pourLeCompte").value(true)));
        // Sans le formulaire signé, la saisie pour le compte d'un agent est refusée.
        envoyer(chef, "/api/rh/conges", Map.of("agentId", sansCompte, "typeId", annuel, "dateDebut", "2027-06-21",
                "dateFin", "2027-06-22", "signature", "MotDePasse-2026")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("FORMULAIRE_OBLIGATOIRE"));
        // Le directeur, qui ne voit pas les dossiers RH, ouvre le formulaire joint à la demande.
        mvc.perform(get("/api/rh/conges/" + id + "/justificatif").with(en(directeur))).andExpect(status().isOk());
        mvc.perform(get("/api/rh/conges/" + id + "/justificatif").with(en(employe))).andExpect(status().isNotFound());
        // Le chef qui a saisi donne aussi son avis : la saisie n'est pas un avis.
        traiter(chef, id, "FAVORABLE", null).andExpect(status().isOk());
        // Un agent qui a un compte fait sa demande lui-même.
        demander(chef, dossierEmploye, "2027-06-14", "2027-06-18").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("AGENT_AVEC_COMPTE"));
        // Un autre chef de service ne voit pas cet agent.
        Utilisateur autreChef = avecRole("chef2", "CHEF_SERVICE", autreDirection);
        demander(autreChef, sansCompte, "2027-06-21", "2027-06-25").andExpect(status().isNotFound());
        // La RH aussi saisit pour le compte d'un agent.
        demander(rh, sansCompte, "2027-07-05", "2027-07-09").andExpect(status().isCreated());
    }

    @Test
    void deux_demandes_ne_se_chevauchent_pas_et_l_agent_supprime_la_sienne_avant_tout_avis() throws Exception {
        long id = id(demander(employe, null, "2027-08-02", "2027-08-06"));
        demander(employe, null, "2027-08-05", "2027-08-10").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CHEVAUCHEMENT"));
        mvc.perform(delete("/api/rh/conges/" + id).with(en(chef)).with(csrf())).andExpect(status().isForbidden());
        // L'agent n'« annule » plus une demande en cours : il la supprime tant que personne n'a réagi.
        envoyer(employe, "/api/rh/conges/" + id + "/annulation", Map.of()).andExpect(status().isForbidden());
        mvc.perform(delete("/api/rh/conges/" + id).with(en(employe)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ANNULEE"))
                .andExpect(jsonPath("$.historique[1].commentaire").value("Supprimée par le demandeur avant tout avis."));
        assertThat(notifications(chef, "CONGE_SUPPRIME")).isEqualTo(1);
        demander(employe, null, "2027-08-05", "2027-08-10").andExpect(status().isCreated());
    }

    @Test
    void le_demandeur_modifie_sa_demande_tant_qu_aucun_superieur_n_a_reagi() throws Exception {
        long id = id(demander(employe, null, "2027-10-04", "2027-10-08"));
        mvc.perform(get("/api/rh/conges/" + id).with(en(employe))).andExpect(jsonPath("$.actions.modifier").value(true));
        mvc.perform(get("/api/rh/conges/" + id).with(en(chef))).andExpect(jsonPath("$.actions.modifier").value(false));
        // Sa propre période ne compte pas comme un chevauchement.
        remplacer(employe, "/api/rh/conges/" + id, Map.of("typeId", annuel, "dateDebut", "2027-10-06", "dateFin", "2027-10-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.joursOuvrables").value(5))
                .andExpect(jsonPath("$.demande.dateReprise").value("2027-10-13"))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Avis du chef de service (supérieur hiérarchique immédiat)"))
                .andExpect(jsonPath("$.historique[1].nature").value("MODIFICATION"));
        remplacer(chef, "/api/rh/conges/" + id, Map.of("typeId", annuel, "dateDebut", "2027-10-06", "dateFin", "2027-10-07"))
                .andExpect(status().isForbidden());
        assertThat(notifications(chef, "CONGE_MODIFIE")).isEqualTo(1);

        // Dès que le chef réagit, le demandeur reçoit un message précis et ne peut plus rien changer.
        traiter(chef, id, "DEFAVORABLE", "Inventaire du service cette semaine").andExpect(status().isOk());
        String message = jdbc.sql("SELECT message FROM socle.notification WHERE destinataire_id = ? AND type = 'CONGE_AVIS_RENDU'")
                .param(employe.getId()).query(String.class).single();
        assertThat(message).contains("a donné un avis défavorable le").contains("Inventaire du service cette semaine")
                .contains("avis du directeur").contains("ne peut plus être modifiée ni supprimée");
        remplacer(employe, "/api/rh/conges/" + id, Map.of("typeId", annuel, "dateDebut", "2027-10-06", "dateFin", "2027-10-07"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DEJA_EXAMINEE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("avis défavorable le")));
        mvc.perform(delete("/api/rh/conges/" + id).with(en(employe)).with(csrf()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEJA_EXAMINEE"));
        mvc.perform(get("/api/rh/conges/" + id).with(en(employe))).andExpect(jsonPath("$.actions.modifier").value(false));
    }

    @Test
    void la_drh_corrige_l_erreur_du_demandeur_meme_apres_les_avis() throws Exception {
        long id = id(demander(employe, null, "2027-11-01", "2027-11-05"));
        traiter(chef, id, "FAVORABLE", null);
        mvc.perform(get("/api/rh/conges/" + id).with(en(rh))).andExpect(jsonPath("$.actions.corriger").value(true));
        mvc.perform(get("/api/rh/conges/" + id).with(en(employe))).andExpect(jsonPath("$.actions.corriger").value(false));
        Map<String, Object> c = new HashMap<>(Map.of("typeId", annuel, "dateDebut", "2027-11-08", "dateFin", "2027-11-12"));
        remplacer(rh, "/api/rh/conges/" + id + "/correction", c).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        remplacer(chef, "/api/rh/conges/" + id + "/correction", Map.of("typeId", annuel, "dateDebut", "2027-11-08",
                "dateFin", "2027-11-12", "raison", "x")).andExpect(status().isForbidden());
        c.put("raison", "L'agent s'est trompé de semaine");
        remplacer(rh, "/api/rh/conges/" + id + "/correction", c).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.dateDebut").value("2027-11-08"))
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Avis du directeur"))
                .andExpect(jsonPath("$.historique[2].nature").value("MODIFICATION"))
                .andExpect(jsonPath("$.historique[2].commentaire").value(org.hamcrest.Matchers.startsWith(
                        "Correction par la DRH : L'agent s'est trompé de semaine.")));
        assertThat(notifications(employe, "CONGE_CORRIGE")).isEqualTo(1);
        assertThat(notifications(directeur, "CONGE_CORRIGE")).isEqualTo(1);
    }

    @Test
    void pas_de_conge_dans_le_passe_et_avant_l_ouverture_seulement_le_report() throws Exception {
        demander(employe, null, "2026-12-01", "2026-12-04").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DATE_PASSEE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("date passée")));
        // Entré le 15 mars 2024 : les jours de l'exercice 2027-2028 s'ouvrent à la date anniversaire, le
        // 15 mars 2028 ; avant, seul le report de 2026-2027 (15 jours, rien de pris) est utilisable.
        jdbc.sql("UPDATE rh.agent SET date_entree = DATE '2024-03-15' WHERE id = ?").param(dossierEmploye).update();
        envoyer(employe, "/api/rh/conges/simulation", Map.of("typeId", annuel, "dateDebut", "2027-11-01", "dateFin", "2027-11-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solde.report").value(15))
                .andExpect(jsonPath("$.solde.anneesService").value(3))
                .andExpect(jsonPath("$.solde.ouverture").value("2028-03-15"));
        demander(employe, null, "2027-11-01", "2027-11-26").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("AVANT_OUVERTURE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString(
                        "ne sont utilisables qu'à partir du 15/03/2028")));
        // Un congé qui chevauche l'ouverture ne compte sur le report que pour ses jours d'avant.
        demander(employe, null, "2028-03-06", "2028-03-24").andExpect(status().isCreated());
    }

    @Test
    void le_contractuel_n_a_pas_de_cumul() throws Exception {
        envoyer(employe, "/api/rh/conges/simulation", Map.of("typeId", annuel, "dateDebut", "2027-10-11", "dateFin", "2027-10-12"))
                .andExpect(jsonPath("$.solde.report").value(15));
        jdbc.sql("UPDATE rh.agent SET statut_emploi = 'CONTRACTUEL' WHERE id = ?").param(dossierEmploye).update();
        envoyer(employe, "/api/rh/conges/simulation", Map.of("typeId", annuel, "dateDebut", "2027-10-11", "dateFin", "2027-10-12"))
                .andExpect(jsonPath("$.solde.acquis").value(15))
                .andExpect(jsonPath("$.solde.report").value(0));
    }

    @Test
    void le_contractuel_a_droit_au_conge_des_le_troisieme_mois_du_contrat() throws Exception {
        // Contrat signé le 2 novembre 2026 : congé possible dès le 2 février 2027 (un fonctionnaire
        // entré le même jour attendrait le 2 novembre 2027).
        jdbc.sql("UPDATE rh.agent SET statut_emploi = 'CONTRACTUEL', date_entree = DATE '2026-11-02' WHERE id = ?")
                .param(dossierEmploye).update();
        envoyer(employe, "/api/rh/conges/simulation", Map.of("typeId", annuel, "dateDebut", "2027-02-08", "dateFin", "2027-02-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solde.ouverture").value("2027-02-02"));
        demander(employe, null, "2027-01-25", "2027-01-26").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("AVANT_OUVERTURE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString(
                        "troisième mois après la signature de votre contrat, soit le 02/02/2027")));
        demander(employe, null, "2027-02-15", "2027-02-16").andExpect(status().isCreated());
        // La date du contrat inscrite au dossier prime sur la date d'entrée (contrat renouvelé).
        jdbc.sql("UPDATE rh.agent SET date_contrat = DATE '2027-01-04' WHERE id = ?").param(dossierEmploye).update();
        envoyer(employe, "/api/rh/conges/simulation", Map.of("typeId", annuel, "dateDebut", "2027-04-12", "dateFin", "2027-04-13"))
                .andExpect(jsonPath("$.solde.ouverture").value("2027-04-04"));
        // Exercice suivant : ses jours sont utilisables dès le 1er octobre.
        envoyer(employe, "/api/rh/conges/simulation", Map.of("typeId", annuel, "dateDebut", "2027-10-11", "dateFin", "2027-10-12"))
                .andExpect(jsonPath("$.solde.ouverture").value("2027-10-01"));
    }

    /** Demande de l'employé amenée jusqu'à la décision de la Direction générale. */
    private long demandeADecider(String debut, String fin) throws Exception {
        long id = id(demander(employe, null, debut, fin));
        traiter(chef, id, "FAVORABLE", null).andExpect(status().isOk());
        traiter(directeur, id, "FAVORABLE", null).andExpect(status().isOk());
        traiter(rh, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.etapeEnAttente").value("Décision de la Direction générale"));
        return id;
    }

    @Test
    void file_commune_le_premier_du_dg_ou_du_dga_decide_et_l_autre_est_prevenu() throws Exception {
        deleguerLaSignature(dg, dga, "RH_CONGE_DECIDER");
        long id = demandeADecider("2027-06-07", "2027-06-08");
        // Même liste et même notification pour le DG et le DGA (Orelus, 22 déc. 2026).
        assertThat(notifications(dg, "CONGE_A_TRAITER")).isEqualTo(1);
        assertThat(notifications(dga, "CONGE_A_TRAITER")).isEqualTo(1);
        for (Utilisateur u : List.of(dg, dga)) {
            mvc.perform(get("/api/rh/conges").param("vue", "A_TRAITER").with(en(u)))
                    .andExpect(jsonPath("$[*].id", hasItem((int) id)));
        }
        traiter(dga, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"))
                .andExpect(jsonPath("$.decisionTitre").value("DGA"));
        assertThat(notifications(dg, "CONGE_DECIDE")).isEqualTo(1);
        assertThat(notifications(dga, "CONGE_DECIDE")).isZero();
        traiter(dg, id, "DEFAVORABLE", "Trop tard").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ETAT_INCOMPATIBLE"));
    }

    @Test
    void le_dg_se_reserve_une_demande_et_le_dga_ne_decide_plus() throws Exception {
        deleguerLaSignature(dg, dga, "RH_CONGE_DECIDER");
        long id = demandeADecider("2027-06-14", "2027-06-15");
        mvc.perform(get("/api/rh/conges/" + id).with(en(dga)))
                .andExpect(jsonPath("$.actions.traiter").value("DECISION"))
                .andExpect(jsonPath("$.actions.reserver").value(false));
        envoyer(dga, "/api/rh/conges/" + id + "/reservation", Map.of("reserver", true)).andExpect(status().isForbidden());
        envoyer(dg, "/api/rh/conges/" + id + "/reservation", Map.of("reserver", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.reserveePar").isNotEmpty())
                .andExpect(jsonPath("$.actions.leverReserve").value(true));
        // Le DGA voit encore la demande, mais ne décide plus.
        mvc.perform(get("/api/rh/conges/" + id).with(en(dga))).andExpect(status().isOk())
                .andExpect(jsonPath("$.actions.traiter").isEmpty());
        traiter(dga, id, "FAVORABLE", null).andExpect(status().isForbidden());
        envoyer(dg, "/api/rh/conges/" + id + "/reservation", Map.of("reserver", false)).andExpect(status().isOk());
        traiter(dga, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"));
    }

    @Test
    void la_demande_du_dga_va_au_dg() throws Exception {
        deleguerLaSignature(dg, dga, "RH_CONGE_DECIDER");
        long dossierDga = creerDossier(rh, comptabilite);
        remplacer(rh, "/api/rh/agents/" + dossierDga + "/compte", Map.of("utilisateurId", dga.getId()));
        // Ni avis ni contrôle : seul le DG est au-dessus du DGA.
        long id = id(demander(dga, null, "2027-06-21", "2027-06-22"));
        traiter(rh, id, "FAVORABLE", null).andExpect(status().isForbidden());
        assertThat(notifications(dga, "CONGE_A_TRAITER")).isZero();
        traiter(dga, id, "FAVORABLE", null).andExpect(status().isForbidden());
        traiter(dg, id, "FAVORABLE", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.decisionTitre").value("DG"));
    }

    /** « Le DG informe de son congé » (Orelus, 29 déc. 2026) : aucun subalterne ne l'accorde. */
    @Test
    void le_dg_informe_de_son_conge_sans_accord_a_demander() throws Exception {
        deleguerLaSignature(dg, dga, "RH_CONGE_DECIDER");
        dossierRelie(dg);
        long id = id(demander(dg, null, "2027-06-21", "2027-06-22").andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE")).andExpect(jsonPath("$.decisionTitre").isEmpty())
                .andExpect(jsonPath("$.solde.pris").value(2)));
        assertThat(notifications(rh, "CONGE_DU_DG")).isEqualTo(1);
        assertThat(notifications(dga, "CONGE_A_TRAITER")).isZero();
        for (Utilisateur u : List.of(rh, dga)) {
            traiter(u, id, "DEFAVORABLE", "Non").andExpect(status().is4xxClientError());
            envoyer(u, "/api/rh/conges/" + id + "/annulation", Map.of("texte", "Non")).andExpect(status().is4xxClientError());
        }
        // Lui seul y renonce avant son départ.
        envoyer(dg, "/api/rh/conges/" + id + "/annulation", Map.of("texte", "Reporté")).andExpect(status().isOk());
    }

    @Test
    void le_dga_qui_a_la_signature_n_annule_pas_un_conge() throws Exception {
        deleguerLaSignature(dg, dga, "RH_CONGE_DECIDER");
        long id = demandeADecider("2027-06-23", "2027-06-24");
        traiter(dga, id, "FAVORABLE", null).andExpect(status().isOk());
        envoyer(dga, "/api/rh/conges/" + id + "/annulation", Map.of("texte", "Non")).andExpect(status().isForbidden());
        envoyer(dg, "/api/rh/conges/" + id + "/annulation", Map.of("texte", "Urgence")).andExpect(status().isOk());
    }

    /** Le gestionnaire RH contrôle les demandes, sauf celle du chef de son propre service. */
    @Test
    void un_agent_de_la_rh_ne_controle_pas_la_demande_de_son_superieur() throws Exception {
        Utilisateur gestionnaire = avecRole("gest", "GESTIONNAIRE_RH", comptabilite);
        gestionnaire.setDirection(comptabilite);
        utilisateurs.save(gestionnaire);
        jdbc.sql("UPDATE socle.direction SET responsable_id = ? WHERE id = ?").params(employe.getId(), comptabilite.getId()).update();
        try {
            long id = id(demander(employe, null, "2027-06-23", "2027-06-24"));
            traiter(chef, id, "FAVORABLE", null);
            traiter(directeur, id, "FAVORABLE", null);
            traiter(gestionnaire, id, "FAVORABLE", null).andExpect(status().isForbidden());
            traiter(rh, id, "FAVORABLE", null).andExpect(status().isOk());
        } finally {
            jdbc.sql("UPDATE socle.direction SET responsable_id = NULL WHERE id = ?").params(comptabilite.getId()).update();
        }
    }

    @Test
    void seul_le_dg_revient_sur_la_decision_du_dga_avec_un_motif() throws Exception {
        deleguerLaSignature(dg, dga, "RH_CONGE_DECIDER");
        long id = demandeADecider("2027-06-28", "2027-06-29");
        traiter(dga, id, "DEFAVORABLE", "Période chargée").andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("REFUSEE"));
        mvc.perform(get("/api/rh/conges/" + id).with(en(dg))).andExpect(jsonPath("$.actions.reviser").value(true));
        envoyer(dga, "/api/rh/conges/" + id + "/revision", Map.of("motif", "Je change d'avis", "signature", "MotDePasse-2026"))
                .andExpect(status().isForbidden());
        envoyer(dg, "/api/rh/conges/" + id + "/revision", Map.of("signature", "MotDePasse-2026"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(dg, "/api/rh/conges/" + id + "/revision", Map.of("motif", "Congé déjà promis", "signature", "MotDePasse-2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("ACCORDEE"))
                .andExpect(jsonPath("$.decisionTitre").value("DG"))
                .andExpect(jsonPath("$.historique[-1].nature").value("REVISION"))
                .andExpect(jsonPath("$.historique[-1].commentaire").value("Congé déjà promis"))
                .andExpect(jsonPath("$.solde.pris").value(2))
                .andExpect(jsonPath("$.actions.reviser").value(false));
        assertThat(notifications(employe, "CONGE_REVISE")).isEqualTo(1);
        assertThat(notifications(dga, "CONGE_REVISE")).isEqualTo(1);
        // La décision est désormais celle du DG : on n'y revient plus par cette voie.
        envoyer(dg, "/api/rh/conges/" + id + "/revision", Map.of("motif", "Encore", "signature", "MotDePasse-2026"))
                .andExpect(status().isForbidden());
    }

    @Test
    void chacun_voit_ce_qui_le_concerne() throws Exception {
        long id = id(demander(employe, null, "2027-09-06", "2027-09-10"));
        mvc.perform(get("/api/rh/conges").param("vue", "A_TRAITER").with(en(chef)))
                .andExpect(jsonPath("$[*].id", hasItem((int) id)));
        mvc.perform(get("/api/rh/conges").param("vue", "MES_DEMANDES").with(en(employe)))
                .andExpect(jsonPath("$[*].id", hasItem((int) id)));
        mvc.perform(get("/api/rh/conges/" + id).with(en(dg))).andExpect(status().isOk());
        mvc.perform(get("/api/rh/conges/" + id).with(en(agent("collegue", comptabilite)))).andExpect(status().isNotFound());
        mvc.perform(get("/api/rh/conges/" + id).with(en(avecRole("chef3", "CHEF_SERVICE", autreDirection))))
                .andExpect(status().isNotFound());
    }

    @Test
    void la_drh_ajuste_le_droit_d_un_agent() throws Exception {
        remplacer(rh, "/api/rh/agents/" + dossierEmploye + "/soldes", Map.of("typeId", annuel, "exercice", 2026,
                "joursAcquis", 20, "joursReport", 3)).andExpect(status().isOk())
                .andExpect(jsonPath("$.restant").value(23));
        remplacer(employe, "/api/rh/agents/" + dossierEmploye + "/soldes", Map.of("typeId", annuel, "exercice", 2026,
                "joursAcquis", 40, "joursReport", 0)).andExpect(status().isForbidden());
    }

    private long notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }

}
