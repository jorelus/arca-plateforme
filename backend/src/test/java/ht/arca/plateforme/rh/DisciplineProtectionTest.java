package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

/** Discipline, formations suivies, assurance, retraite et prêts du dossier (Orelus, 22 déc.). */
class DisciplineProtectionTest extends TestRhBase {

    Utilisateur drhTitulaire, gestionnaire, dg;
    long dossier;
    String base;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        drhTitulaire = avecRole("drhdp", "DIRECTEUR_RH", null);
        gestionnaire = avecRole("gestdp", "GESTIONNAIRE_RH", null);
        dg = avecRole("dgdp", "DIRECTION_GENERALE", null);
        dossier = creerDossier(drhTitulaire, comptabilite);
        base = "/api/rh/agents/" + dossier;
    }

    private static Map<String, Object> sanction(String type, LocalDate date) {
        return new HashMap<>(Map.of("type", type, "dateDecision", date.toString(), "motif", "Absences répétées"));
    }

    private static Map<String, Object> suspension(String type, String debut, String fin) {
        Map<String, Object> m = sanction(type, LocalDate.of(2025, 1, 10));
        m.put("dateDebut", debut);
        m.put("dateFin", fin);
        return m;
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id")).longValue();
    }

    private void refuse(ResultActions r, String code) throws Exception {
        r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));
    }

    private void nombreDeSanctions(int n) throws Exception {
        mvc.perform(get(base + "/sanctions").with(en(drhTitulaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.sanctions.length()").value(n));
    }

    @Test
    void une_sanction_est_motivee_et_sa_duree_suit_le_decret() throws Exception {
        String url = base + "/sanctions";
        Map<String, Object> s = sanction("BLAME", LocalDate.now());
        s.put("motif", " ");
        refuse(envoyer(gestionnaire, url, s), "MOTIF_OBLIGATOIRE");
        refuse(envoyer(gestionnaire, url, sanction("BLAME", LocalDate.now().plusDays(2))), "DATES_INCOHERENTES");
        refuse(envoyer(gestionnaire, url, sanction("PREVUE_AU_CONTRAT", LocalDate.now())), "RESERVE_AUX_CONTRACTUELS");
        s = sanction("RETENUE_TRAITEMENT", LocalDate.now());
        refuse(envoyer(gestionnaire, url, s), "DUREE_DEPASSEE");
        s.put("joursRetenus", 6);
        refuse(envoyer(gestionnaire, url, s), "DUREE_DEPASSEE");
        s.put("joursRetenus", 5);
        id(envoyer(gestionnaire, url, s));
        refuse(envoyer(gestionnaire, url, suspension("SUSPENSION_SEMAINE", "2025-02-03", null)), "DATES_OBLIGATOIRES");
        refuse(envoyer(gestionnaire, url, suspension("SUSPENSION_SEMAINE", "2025-02-03", "2025-02-10")), "DUREE_DEPASSEE");
        id(envoyer(gestionnaire, url, suspension("SUSPENSION_SEMAINE", "2025-02-03", "2025-02-09")));
        refuse(envoyer(gestionnaire, url, suspension("SUSPENSION_LONGUE", "2025-02-03", "2025-03-01")), "DUREE_DEPASSEE");
        refuse(envoyer(gestionnaire, url, suspension("SUSPENSION_LONGUE", "2025-02-03", "2025-05-03")), "DUREE_DEPASSEE");
        id(envoyer(gestionnaire, url, suspension("SUSPENSION_LONGUE", "2025-02-03", "2025-05-02")));
        nombreDeSanctions(3);
    }

    @Test
    void un_blame_s_efface_apres_trois_ans_sans_autre_sanction() throws Exception {
        LocalDate jour = LocalDate.now();
        String url = base + "/sanctions";
        id(envoyer(gestionnaire, url, sanction("BLAME", jour.minusYears(3).plusDays(5))));
        nombreDeSanctions(1);
        mvc.perform(get(url).with(en(drhTitulaire))).andExpect(jsonPath("$.sanctions[0].effacementPrevu")
                .value(jour.minusYears(3).plusDays(5).plusYears(3).toString()));
        mvc.perform(delete(url + "/" + JsonPath.<Integer>read(mvc.perform(get(url).with(en(drhTitulaire))).andReturn()
                .getResponse().getContentAsString(), "$.sanctions[0].id")).with(en(drhTitulaire)).with(csrf()))
                .andExpect(status().isNoContent());

        id(envoyer(gestionnaire, url, sanction("BLAME", jour.minusYears(4))));
        nombreDeSanctions(0);
        // Une autre sanction pendant les trois ans : le blâme reste au dossier.
        long autre = id(envoyer(gestionnaire, url, sanction("RETROGRADATION", jour.minusYears(2))));
        nombreDeSanctions(2);
        mvc.perform(get(url).with(en(drhTitulaire))).andExpect(jsonPath("$.sanctions[1].type").value("BLAME"))
                .andExpect(jsonPath("$.sanctions[1].effacementPrevu").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(delete(url + "/" + autre).with(en(drhTitulaire)).with(csrf())).andExpect(status().isNoContent());
        nombreDeSanctions(0);
        // La mise en disponibilité d'office, tenue dans la carrière, compte aussi.
        id(envoyer(gestionnaire, base + "/carriere", Map.of("type", "DISPONIBILITE", "motifDisponibilite", "DISCIPLINE",
                "dateEffet", jour.minusYears(2).toString(), "dateFin", jour.minusYears(2).plusMonths(1).toString())));
        nombreDeSanctions(1);
    }

    @Test
    void le_journal_ne_dit_ni_la_sanction_ni_les_numeros() throws Exception {
        long s = id(envoyer(gestionnaire, base + "/sanctions", sanction("BLAME", LocalDate.now())));
        envoyer(gestionnaire, base + "/protection", Map.of("assureur", "OFATMA", "numeroAssurance", "AS-7788",
                "numeroPension", "PC-4411")).andExpect(status().isCreated());
        String trace = jdbc.sql("SELECT string_agg(j::text, ' ') FROM socle.journal_audit j "
                + "WHERE entite_type = 'sanction' AND entite_id = ? OR entite_type = 'protection_sociale'")
                .params(String.valueOf(s)).query(String.class).single();
        assertThat(trace).contains("agent_id").doesNotContain("BLAME", "Absences", "AS-7788", "PC-4411");
    }

    @Test
    void un_certificat_suppose_une_formation_terminee() throws Exception {
        String url = base + "/formations";
        Map<String, Object> f = new HashMap<>(Map.of("intitule", "Comptabilité publique", "organisme", "ENAF",
                "dateDebut", "2025-03-03", "certificatObtenu", true, "certificat", "Attestation 12"));
        refuse(envoyer(gestionnaire, url, f), "FORMATION_EN_COURS");
        f.put("dateFin", "2025-03-01");
        refuse(envoyer(gestionnaire, url, f), "DATES_INCOHERENTES");
        f.put("dateFin", "2025-03-14");
        long id = id(envoyer(gestionnaire, url, f));
        f.put("certificatObtenu", false);
        remplacer(drhTitulaire, url + "/" + id + "?version=0", f).andExpect(status().isOk())
                .andExpect(jsonPath("$.certificat").value(org.hamcrest.Matchers.nullValue()));
        remplacer(drhTitulaire, url + "/" + id + "?version=0", f).andExpect(status().isConflict());
        f.remove("intitule");
        refuse(envoyer(gestionnaire, url, f), "CHAMP_OBLIGATOIRE");
    }

    @Test
    void la_retraite_se_calcule_et_la_fiche_se_remplit_une_fois() throws Exception {
        String url = base + "/protection";
        // Née le 12 avril 1985, entrée le 1er octobre 2024.
        mvc.perform(get(url).with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.retraiteNormaleLe").value("2043-04-12"))
                .andExpect(jsonPath("$.retraiteAnticipeeLe").value("2040-04-12"))
                .andExpect(jsonPath("$.soixanteMoisLe").value("2029-10-01"))
                .andExpect(jsonPath("$.fiche").value(org.hamcrest.Matchers.nullValue()));
        remplacer(drhTitulaire, url, Map.of("assureur", "OFATMA")).andExpect(status().isNotFound());
        refuse(envoyer(gestionnaire, url, Map.of("numeroAssurance", "A1")), "ASSUREUR_OBLIGATOIRE");
        refuse(envoyer(gestionnaire, url, Map.of("dateRetraitePrevue", "2020-01-01")), "DATES_INCOHERENTES");
        envoyer(gestionnaire, url, Map.of("assureur", "OFATMA", "numeroPension", "PC-1")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fiche.numeroPension").value("PC-1"));
        refuse(envoyer(gestionnaire, url, Map.of("assureur", "OFATMA")), "DEJA_REMPLIE");
        remplacer(drhTitulaire, url + "?version=0", Map.of("dateRetraitePrevue", "2044-01-31")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fiche.dateRetraitePrevue").value("2044-01-31"))
                .andExpect(jsonPath("$.fiche.assureur").value(org.hamcrest.Matchers.nullValue()));
    }

    /** Droit à pension du décret du 9 octobre 2015, à la lettre (Orelus, 29 déc.). */
    @Test
    void la_retraite_demande_58_ans_et_60_mois_cotises() throws Exception {
        String url = base + "/protection";
        LocalDate jour = LocalDate.now(horloge);
        // 57 ans, entré il y a deux ans : 58 ans l'an prochain, mais les 60 mois seulement dans trois ans.
        dossier(jour.minusYears(57), jour.minusYears(2));
        mvc.perform(get(url).with(en(gestionnaire)))
                .andExpect(jsonPath("$.retraiteNormaleLe").value(jour.minusYears(2).plusMonths(60).toString()))
                .andExpect(jsonPath("$.retraiteAnticipeeLe").value(jour.minusYears(2).plusMonths(60).toString()))
                .andExpect(jsonPath("$.age58Le").value(jour.minusYears(57).plusYears(58).toString()))
                .andExpect(jsonPath("$.moisCotises").value(24));

        // Quarante mois cotisés ailleurs : les 60 mois sont atteints, l'âge décide.
        refuse(envoyer(gestionnaire, url, Map.of("moisCotisesAilleurs", 721)), "MOIS_INVALIDES");
        envoyer(gestionnaire, url, Map.of("moisCotisesAilleurs", 40)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.moisCotises").value(64))
                .andExpect(jsonPath("$.retraiteNormaleLe").value(jour.minusYears(57).plusYears(58).toString()));

        // Six mois de disponibilité ne comptent pas (décret de 2005, art. 135).
        jdbc.sql("INSERT INTO rh.evenement_carriere (agent_id, type, date_effet, date_fin, motif_disponibilite) "
                + "VALUES (?, 'DISPONIBILITE', ?, ?, 'CONVENANCES')")
                .params(dossier, jour.minusMonths(12), jour.minusMonths(6)).update();
        mvc.perform(get(url).with(en(gestionnaire))).andExpect(jsonPath("$.moisCotises").value(
                org.hamcrest.Matchers.lessThan(60)));

        // Le décret ne vise ni les stagiaires ni les consultants.
        jdbc.sql("UPDATE rh.agent SET statut_emploi = 'CONSULTANT' WHERE id = ?").param(dossier).update();
        mvc.perform(get(url).with(en(gestionnaire))).andExpect(jsonPath("$.pensionConcernee").value(false))
                .andExpect(jsonPath("$.retraiteNormaleLe").value(org.hamcrest.Matchers.nullValue()));
        refuse(depart(jour, "RETRAITE"), "PENSION_NON_APPLICABLE");
    }

    @Test
    void la_retraite_anticipee_est_demandee_par_l_agent() throws Exception {
        String url = base + "/protection";
        LocalDate jour = LocalDate.now(horloge);
        dossier(jour.minusYears(54), jour.minusYears(10));
        refuse(depart(jour, "RETRAITE"), "RETRAITE_TROP_TOT");
        refuse(envoyer(gestionnaire, url, Map.of("dateRetraitePrevue", jour.toString())), "RETRAITE_TROP_TOT");

        dossier(jour.minusYears(56), jour.minusYears(10));
        refuse(depart(jour, "RETRAITE"), "DEMANDE_AGENT_OBLIGATOIRE");
        refuse(envoyer(gestionnaire, url, Map.of("dateRetraitePrevue", jour.toString())), "DEMANDE_AGENT_OBLIGATOIRE");
        refuse(envoyer(gestionnaire, url, Map.of("retraiteAnticipeeDemandeeLe", jour.plusDays(1).toString())),
                "DATES_INCOHERENTES");
        envoyer(gestionnaire, url, Map.of("dateRetraitePrevue", jour.toString(), "retraiteAnticipeeDemandeeLe",
                jour.minusDays(20).toString())).andExpect(status().isCreated());
        depart(jour, "RETRAITE").andExpect(status().isOk());
    }

    @Test
    void l_incapacite_permanente_ouvre_un_depart_sans_condition_d_age() throws Exception {
        depart(LocalDate.now(horloge), "INCAPACITE").andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.motifDepart").value("INCAPACITE"));
    }

    private void dossier(LocalDate naissance, LocalDate entree) {
        jdbc.sql("UPDATE rh.agent SET date_naissance = ?, date_entree = ? WHERE id = ?")
                .params(naissance, entree, dossier).update();
    }

    private ResultActions depart(LocalDate date, String motif) throws Exception {
        return envoyer(gestionnaire, base + "/depart", Map.of("date", date.toString(), "motif", motif));
    }

    @Test
    void un_pret_precise_sa_banque_ou_est_interne() throws Exception {
        String url = base + "/prets";
        refuse(envoyer(gestionnaire, url, Map.of("type", "BANQUE", "montant", 250000)), "BANQUE_OBLIGATOIRE");
        refuse(envoyer(gestionnaire, url, Map.of("type", "BANQUE", "banqueCode", "XX", "montant", 1)), "BANQUE_INCONNUE");
        refuse(envoyer(gestionnaire, url, Map.of("type", "INTERNE", "montant", 0)), "MONTANT_INVALIDE");
        refuse(envoyer(gestionnaire, url, Map.of("type", "INTERNE")), "MONTANT_INVALIDE");
        refuse(envoyer(gestionnaire, url, Map.of("type", "INTERNE", "montant", 5000, "datePret", "2025-05-02",
                "rembourseLe", "2025-05-01")), "DATES_INCOHERENTES");
        long p = id(envoyer(gestionnaire, url, Map.of("type", "BANQUE", "banqueCode", "SOGEBANK", "montant", 254321)));
        id(envoyer(gestionnaire, url, Map.of("type", "INTERNE", "banqueCode", "BNC", "montant", 40000)));
        mvc.perform(get(url).with(en(gestionnaire))).andExpect(jsonPath("$.prets[0].type").value("INTERNE"))
                .andExpect(jsonPath("$.prets[0].banque").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.prets[1].banque").value("Sogebank"))
                .andExpect(jsonPath("$.prets[1].montant").value(254321.0));

        accepter(url + "/" + p, Map.of("type", "BANQUE", "banqueCode", "SOGEBANK", "montant", 254321,
                "rembourseLe", "2026-03-31"), "PRET", "rembourseLe");
        String trace = jdbc.sql("SELECT string_agg(j::text, ' ') FROM socle.journal_audit j "
                + "WHERE entite_type = 'pret' AND entite_id = ?").params(String.valueOf(p)).query(String.class).single();
        assertThat(trace).contains("agent_id").doesNotContain("SOGEBANK", "254321");
    }

    @Test
    void le_solde_d_un_pret_baisse_chaque_mois() throws Exception {
        String url = base + "/prets";
        // Le jour de l'application, à l'heure d'Haïti.
        LocalDate jour = LocalDate.now(horloge);
        Map<String, Object> p = new HashMap<>(Map.of("type", "INTERNE", "montant", 60000, "mensualite", 70000));
        refuse(envoyer(gestionnaire, url, p), "MENSUALITE_INVALIDE");
        p.put("mensualite", 5000);
        p.put("soldeReleve", 30000);
        refuse(envoyer(gestionnaire, url, p), "SOLDE_INCOMPLET");
        p.put("soldeAu", jour.plusDays(1).toString());
        refuse(envoyer(gestionnaire, url, p), "DATES_INCOHERENTES");

        // Sans relevé : 60 000 en 12 mensualités, 3 mois écoulés.
        p.remove("soldeReleve");
        p.remove("soldeAu");
        LocalDate debut = jour.minusMonths(3).minusDays(5);
        p.put("datePret", debut.toString());
        long id = id(envoyer(gestionnaire, url, p));
        mvc.perform(get(url).with(en(gestionnaire))).andExpect(jsonPath("$.prets[0].soldeRestant").value(45000.0))
                .andExpect(jsonPath("$.prets[0].finPrevue").value(debut.plusMonths(12).toString()));

        // Un relevé (remboursement en avance ou en retard) recale le solde ; la fin du contrat prime.
        p.put("soldeReleve", 52000);
        p.put("soldeAu", jour.minusMonths(1).minusDays(2).toString());
        p.put("dateFin", jour.plusYears(1).toString());
        remplacer(drhTitulaire, url + "/" + id, p).andExpect(status().isOk())
                .andExpect(jsonPath("$.soldeRestant").value(47000.0))
                .andExpect(jsonPath("$.finPrevue").value(jour.plusYears(1).toString()));

        p.put("rembourseLe", jour.toString());
        remplacer(drhTitulaire, url + "/" + id, p).andExpect(jsonPath("$.soldeRestant").value(0));

        // Sans mensualité ni relevé, rien n'est calculé.
        envoyer(gestionnaire, url, Map.of("type", "INTERNE", "montant", 100)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.soldeRestant").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void un_pret_a_la_banque_garde_les_interets_de_la_banque() throws Exception {
        String url = base + "/prets";
        LocalDate jour = LocalDate.now();
        Map<String, Object> p = new HashMap<>(Map.of("type", "BANQUE", "banqueCode", "SOGEBANK", "montant", 100000,
                "mensualite", 12000, "datePret", jour.minusMonths(4).toString()));
        long id = id(envoyer(gestionnaire, url, p).andExpect(jsonPath("$.soldeRestant").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.finPrevue").value(org.hamcrest.Matchers.nullValue())));
        p.put("soldeReleve", 71500);
        p.put("soldeAu", jour.minusMonths(2).toString());
        remplacer(drhTitulaire, url + "/" + id, p).andExpect(jsonPath("$.soldeRestant").value(71500.0));
        // La banque est payée par l'agent : aucune retenue sur le salaire.
        mvc.perform(get(url).with(en(drhTitulaire))).andExpect(jsonPath("$.retenue.retenue").value(0));
    }

    @Test
    void l_agent_demande_un_pret_interne_retenu_sur_son_salaire() throws Exception {
        String url = base + "/prets";
        Utilisateur lui = agent("empr", comptabilite);
        Map<String, Object> d = new HashMap<>(Map.of("type", "INTERNE", "montant", 60000, "mensualite", 5000));
        envoyer(lui, url + "/demandes", d).andExpect(status().isNotFound());
        remplacer(drhTitulaire, base + "/compte", Map.of("utilisateurId", lui.getId())).andExpect(status().isOk());
        jdbc.sql("UPDATE rh.agent SET salaire_mensuel = 40000 WHERE id = ?").params(dossier).update();
        envoyer(gestionnaire, url + "/demandes", d).andExpect(status().isForbidden());
        envoyer(lui, url, d).andExpect(status().isForbidden());

        d.put("mensualite", 45000);
        refuse(envoyer(lui, url + "/demandes", d), "RETENUE_TROP_ELEVEE");
        d.remove("mensualite");
        refuse(envoyer(lui, url + "/demandes", d), "MENSUALITE_INVALIDE");
        d.put("mensualite", 5000);
        long id = id(envoyer(lui, url + "/demandes", d).andExpect(jsonPath("$.etat").value("DEMANDE")));
        refuse(envoyer(lui, url + "/demandes", d), "DEMANDE_EN_COURS");
        mvc.perform(delete(url + "/demandes/" + id).with(en(lui)).with(csrf())).andExpect(status().isNoContent());

        // La DRH, puis le DG ; tant que rien n'est décidé, le salaire ne bouge pas.
        id = id(envoyer(lui, url + "/demandes", d));
        mvc.perform(get(url).with(en(lui))).andExpect(jsonPath("$.peutDemander").value(true))
                .andExpect(jsonPath("$.retenue.net").value(40000.0));
        String decision = "/api/rh/demandes-pret/" + id + "/decision";
        String ligne = "$[?(@.id == " + id + ")]";
        mvc.perform(get("/api/rh/demandes-pret").with(en(dg))).andExpect(jsonPath(ligne).isEmpty());
        mvc.perform(get("/api/rh/demandes-pret").with(en(drhTitulaire)))
                .andExpect(jsonPath(ligne + ".retenue.net").value(40000.0));
        envoyer(gestionnaire, decision, Map.of("accorder", true)).andExpect(status().isForbidden());
        envoyer(dg, decision, Map.of("accorder", true)).andExpect(status().isForbidden());
        refuse(envoyer(drhTitulaire, decision, Map.of("accorder", false)), "MOTIF_OBLIGATOIRE");
        envoyer(drhTitulaire, decision, Map.of("accorder", true)).andExpect(status().isNoContent());
        envoyer(drhTitulaire, decision, Map.of("accorder", true)).andExpect(status().isForbidden());
        refuse(mvc.perform(delete(url + "/demandes/" + id).with(en(lui)).with(csrf())), "DEJA_TRANCHEE");
        refuse(remplacer(drhTitulaire, url + "/" + id, d), "PRET_NON_ACCORDE");
        // Le DG voit la demande, jamais le salaire.
        mvc.perform(get("/api/rh/demandes-pret").with(en(dg))).andExpect(jsonPath(ligne + ".mensualite").value(5000.0))
                .andExpect(jsonPath(ligne + ".retenue").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())));
        mvc.perform(get(url).with(en(dg))).andExpect(status().isNotFound());
        envoyer(dg, decision, Map.of("accorder", true)).andExpect(status().isNoContent());
        refuse(envoyer(dg, decision, Map.of("accorder", true)), "DEJA_TRANCHEE");
        // La décision du DG s'impose à la DRH : ni retrait, ni changement du montant (Orelus, 23 déc. 2026).
        mvc.perform(delete(url + "/" + id).with(en(drhTitulaire)).with(csrf())).andExpect(status().isForbidden());
        Map<String, Object> autreMontant = new java.util.HashMap<>(d);
        autreMontant.put("montant", 1000);
        remplacer(drhTitulaire, url + "/" + id, autreMontant).andExpect(status().isForbidden());
        mvc.perform(get(url).with(en(lui))).andExpect(jsonPath("$.retenue.retenue").value(5000.0))
                .andExpect(jsonPath("$.retenue.net").value(35000.0)).andExpect(jsonPath("$.prets[0].etat").value("ACCORDE"))
                .andExpect(jsonPath("$.prets[0].soldeRestant").value(60000.0));

        // Un refus est motivé et ne retient rien ; un prêt à la banque est déclaré sans décision.
        id = id(envoyer(lui, url + "/demandes", d));
        envoyer(drhTitulaire, "/api/rh/demandes-pret/" + id + "/decision",
                Map.of("accorder", false, "motifRefus", "Budget épuisé")).andExpect(status().isNoContent());
        mvc.perform(get(url).with(en(lui))).andExpect(jsonPath("$.prets[0].motifRefus").value("Budget épuisé"));
        d.putAll(Map.of("type", "BANQUE", "banqueCode", "SOGEBANK"));
        envoyer(lui, url + "/demandes", d).andExpect(status().isCreated()).andExpect(jsonPath("$.etat").value("ACCORDE"));
        mvc.perform(get(url).with(en(lui))).andExpect(jsonPath("$.retenue.net").value(35000.0));
        assertThat(jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type LIKE 'PRET_%'")
                .params(lui.getId()).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void la_demande_de_la_drh_va_directement_au_dg_et_le_dga_ne_decide_pas() throws Exception {
        remplacer(drhTitulaire, base + "/compte", Map.of("utilisateurId", drhTitulaire.getId())).andExpect(status().isOk());
        long id = id(envoyer(drhTitulaire, base + "/prets/demandes",
                Map.of("type", "INTERNE", "montant", 1000, "mensualite", 500)));
        String decision = "/api/rh/demandes-pret/" + id + "/decision";
        envoyer(drhTitulaire, decision, Map.of("accorder", true)).andExpect(status().isForbidden());
        mvc.perform(get("/api/rh/demandes-pret").with(en(drhTitulaire)))
                .andExpect(jsonPath("$[?(@.id == " + id + ")]").isEmpty());
        envoyer(avecRole("dgadp", "DGA", null), decision, Map.of("accorder", true)).andExpect(status().is4xxClientError());
        envoyer(dg, decision, Map.of("accorder", true)).andExpect(status().isNoContent());
        refuse(envoyer(dg, decision, Map.of("accorder", true)), "DEJA_TRANCHEE");
    }

    /** Un subalterne n'autorise pas un supérieur : ni la DRH, ni le DGA, ni un DG par intérim ; le ministre décide sur papier. */
    @Test
    void aucun_compte_ne_decide_du_pret_du_dg() throws Exception {
        remplacer(drhTitulaire, base + "/compte", Map.of("utilisateurId", dg.getId())).andExpect(status().isOk());
        long id = id(envoyer(dg, base + "/prets/demandes", Map.of("type", "INTERNE", "montant", 1000, "mensualite", 500)));
        Utilisateur interimaire = agent("dgint", comptabilite);
        attribuer(interimaire, "DIRECTION_GENERALE", null, LocalDate.now().minusDays(1), LocalDate.now().plusDays(5));
        for (Utilisateur u : List.of(drhTitulaire, interimaire, avecRole("dgapr", "DGA", null), dg)) {
            envoyer(u, "/api/rh/demandes-pret/" + id + "/decision", Map.of("accorder", true)).andExpect(status().is4xxClientError());
        }
        mvc.perform(get("/api/rh/demandes-pret").with(en(interimaire))).andExpect(jsonPath("$[?(@.id == " + id + ")]").isEmpty());
        assertThat(jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'PRET_A_DECIDER'")
                .params(drhTitulaire.getId()).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void le_dg_revient_sur_une_ancienne_decision_du_dga() throws Exception {
        Utilisateur dga = avecRole("dgafc", "DGA", null);
        Utilisateur lui = agent("filec", comptabilite);
        remplacer(drhTitulaire, base + "/compte", Map.of("utilisateurId", lui.getId())).andExpect(status().isOk());
        jdbc.sql("UPDATE rh.agent SET salaire_mensuel = 40000 WHERE id = ?").params(dossier).update();
        long id = id(envoyer(lui, base + "/prets/demandes",
                Map.of("type", "INTERNE", "montant", 60000, "mensualite", 5000)));
        String url = "/api/rh/demandes-pret/" + id;
        String ligne = "$[?(@.id == " + id + ")]";
        Map<String, Object> oui = Map.of("accorder", true);
        envoyer(drhTitulaire, url + "/decision", oui).andExpect(status().isNoContent());
        // Le DG décide seul : rien à se réserver.
        envoyer(dg, url + "/reserve", Map.of("reserver", true)).andExpect(status().isForbidden());
        envoyer(dg, url + "/decision", oui).andExpect(status().isNoContent());
        // Décision d'avant la règle du 29 décembre, prise par le DGA.
        jdbc.sql("UPDATE rh.pret SET decide_a = 'DGA', decide_par = ? WHERE id = ?").params(dga.getId(), id).update();
        mvc.perform(get(base + "/prets").with(en(lui))).andExpect(jsonPath("$.prets[0].decideA").value("DGA"))
                .andExpect(jsonPath("$.prets[0].decidePar").value(dga.getNomComplet()))
                .andExpect(jsonPath("$.retenue.net").value(35000.0));

        // Seul le DG revient sur la décision, avec un motif ; une fois.
        mvc.perform(get("/api/rh/demandes-pret/revisables").with(en(dga))).andExpect(status().isForbidden());
        mvc.perform(get("/api/rh/demandes-pret/revisables").with(en(dg))).andExpect(jsonPath(ligne).isNotEmpty());
        envoyer(dga, url + "/revision", Map.of("motif", "Non")).andExpect(status().is4xxClientError());
        refuse(envoyer(dg, url + "/revision", Map.of("motif", " ")), "MOTIF_OBLIGATOIRE");
        envoyer(dg, url + "/revision", Map.of("motif", "Budget épuisé")).andExpect(status().isNoContent());
        mvc.perform(get(base + "/prets").with(en(lui))).andExpect(jsonPath("$.prets[0].etat").value("REFUSE"))
                .andExpect(jsonPath("$.prets[0].motifRevision").value("Budget épuisé"))
                .andExpect(jsonPath("$.retenue.net").value(40000.0));
        envoyer(dg, url + "/revision", Map.of("motif", "Encore")).andExpect(status().isForbidden());
    }

    @Test
    void les_modifications_du_gestionnaire_sont_des_demandes() throws Exception {
        long s = id(envoyer(gestionnaire, base + "/sanctions", sanction("BLAME", LocalDate.now())));
        long f = id(envoyer(gestionnaire, base + "/formations", Map.of("intitule", "Excel", "dateDebut", "2025-03-03")));
        envoyer(gestionnaire, base + "/protection", Map.of("assureur", "OFATMA")).andExpect(status().isCreated());

        Map<String, Object> corrigee = sanction("BLAME", LocalDate.now());
        corrigee.put("acte", "DEC-14");
        accepter(base + "/sanctions/" + s, corrigee, "SANCTION", "acte");
        accepter(base + "/formations/" + f, Map.of("intitule", "Excel avancé", "dateDebut", "2025-03-03"), "FORMATION", "intitule");
        accepter(base + "/protection", Map.of("assureur", "OFATMA", "numeroPension", "PC-9"), "PROTECTION", "numeroPension");

        mvc.perform(get(base + "/sanctions").with(en(drhTitulaire))).andExpect(jsonPath("$.sanctions[0].acte").value("DEC-14"));
        mvc.perform(get(base + "/formations").with(en(drhTitulaire))).andExpect(jsonPath("$[0].intitule").value("Excel avancé"));
        mvc.perform(get(base + "/protection").with(en(drhTitulaire))).andExpect(jsonPath("$.fiche.numeroPension").value("PC-9"));
    }

    private void accepter(String url, Map<String, Object> saisie, String nature, String champ) throws Exception {
        long d = id(envoyer(gestionnaire, url + "/demandes-modification", Map.of("saisie", saisie))
                .andExpect(jsonPath("$.nature").value(nature)).andExpect(jsonPath("$.changements.length()").value(1))
                .andExpect(jsonPath("$.changements[0].champ").value(champ)));
        envoyer(drhTitulaire, "/api/rh/demandes-modification/" + d + "/decision", Map.of("accepter", true))
                .andExpect(status().isOk());
    }

    @Test
    void l_agent_voit_ses_rubriques_l_apercu_de_l_administrateur_les_masque() throws Exception {
        envoyer(gestionnaire, base + "/sanctions", sanction("BLAME", LocalDate.now())).andExpect(status().isCreated());
        envoyer(gestionnaire, base + "/protection", Map.of("assureur", "OFATMA")).andExpect(status().isCreated());
        envoyer(gestionnaire, base + "/prets", Map.of("type", "INTERNE", "montant", 100)).andExpect(status().isCreated());
        Utilisateur lui = agent("lui", comptabilite);
        for (String rubrique : List.of("/sanctions", "/formations", "/protection", "/prets")) {
            mvc.perform(get(base + rubrique).with(en(lui))).andExpect(status().isNotFound());
        }
        remplacer(drhTitulaire, base + "/compte", Map.of("utilisateurId", lui.getId())).andExpect(status().isOk());
        mvc.perform(get(base + "/sanctions").with(en(lui))).andExpect(jsonPath("$.masquee").value(false))
                .andExpect(jsonPath("$.sanctions.length()").value(1));
        mvc.perform(get(base + "/formations").with(en(lui))).andExpect(status().isOk());
        envoyer(lui, base + "/sanctions", sanction("BLAME", LocalDate.now())).andExpect(status().isForbidden());

        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/utilisateurs/" + lui.getId() + "/apercu").session(session)
                .with(en(administrateur())).with(csrf())).andExpect(status().is2xxSuccessful());
        mvc.perform(get(base + "/sanctions").session(session)).andExpect(jsonPath("$.masquee").value(true))
                .andExpect(jsonPath("$.sanctions.length()").value(0));
        mvc.perform(get(base + "/prets").session(session)).andExpect(jsonPath("$.masquee").value(true))
                .andExpect(jsonPath("$.prets.length()").value(0));
        mvc.perform(get(base + "/protection").session(session)).andExpect(jsonPath("$.masquee").value(true))
                .andExpect(jsonPath("$.fiche").value(org.hamcrest.Matchers.nullValue()));
    }
}
