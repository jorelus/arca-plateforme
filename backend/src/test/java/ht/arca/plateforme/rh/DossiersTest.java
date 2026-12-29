package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.service.Anciennete;
import ht.arca.plateforme.rh.service.BiensAffectes;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

/** Dossiers du personnel : RH-01, RH-04, RH-05, RG-20, RG-26. */
class DossiersTest extends TestRhBase {

    Utilisateur gestionnaire;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("rh", "DIRECTEUR_RH", null);
    }

    @AfterEach
    void nettoyer() {
        BiensFictifs.PAR_AGENT.clear();
    }

    @Test
    void le_gestionnaire_cree_et_met_a_jour_un_dossier_meme_sans_compte() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        String r = mvc.perform(get("/api/rh/agents/" + id).with(en(gestionnaire)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.compte").doesNotExist())
                .andExpect(jsonPath("$.agent.statut").value("ACTIF"))
                .andExpect(jsonPath("$.modifiable").value(true))
                .andReturn().getResponse().getContentAsString();
        int version = JsonPath.read(r, "$.agent.version");

        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("matricule", JsonPath.read(r, "$.agent.matricule"));
        s.put("telephone", "+509 4800 0000");
        remplacer(gestionnaire, "/api/rh/agents/" + id + "?version=" + version, s)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.telephone").value("+509 4800 0000"));
        // Le journal dit quels champs ont changé, pas leur valeur.
        String apres = jdbc.sql("""
                SELECT valeurs_apres::text FROM socle.journal_audit
                WHERE entite_type = 'agent' AND entite_id = ? AND action = 'MODIFICATION'""")
                .params(String.valueOf(id)).query(String.class).single();
        assertThat(apres).contains("telephone").doesNotContain("4800");
    }

    @Test
    void un_matricule_ne_sert_qu_une_fois() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated());
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MATRICULE_PRIS"));
    }

    @Test
    void la_plateforme_attribue_le_matricule_qui_ne_change_plus() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.remove("matricule");
        String r1 = envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String r2 = envoyer(gestionnaire, "/api/rh/agents", saisieSans(comptabilite)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String m1 = JsonPath.read(r1, "$.agent.matricule");
        String m2 = JsonPath.read(r2, "$.agent.matricule");
        assertThat(m1).matches("[A-Z]{2,4}-\\d{5,}");
        assertThat(Integer.parseInt(m2.substring(m2.lastIndexOf('-') + 1))).isGreaterThan(Integer.parseInt(m1.substring(m1.lastIndexOf('-') + 1)));

        long id = ((Number) JsonPath.read(r1, "$.agent.id")).longValue();
        int version = JsonPath.read(r1, "$.agent.version");
        s.put("matricule", "AUTRE-1");
        remplacer(gestionnaire, "/api/rh/agents/" + id + "?version=" + version, s)
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("MATRICULE_FIGE"));
        s.put("matricule", m1);
        s.put("poste", "Comptable principal");
        remplacer(gestionnaire, "/api/rh/agents/" + id + "?version=" + version, s)
                .andExpect(status().isOk()).andExpect(jsonPath("$.agent.matricule").value(m1));
    }

    @Test
    void le_prefixe_vient_du_nom_et_du_prenom() {
        assertThat(ht.arca.plateforme.rh.service.DossierService.prefixeMatricule("Pierre", "Marie")).isEqualTo("PIEM");
        assertThat(ht.arca.plateforme.rh.service.DossierService.prefixeMatricule("Lé", "Élodie")).isEqualTo("LEE");
        assertThat(ht.arca.plateforme.rh.service.DossierService.prefixeMatricule("Saint-Éloi", "Jean-Marc")).isEqualTo("SAIJ");
    }

    @Test
    void le_badge_porte_le_matricule_et_son_code_barres() throws Exception {
        String r = envoyer(gestionnaire, "/api/rh/agents", saisieSans(comptabilite)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(r, "$.agent.id")).longValue();
        String matricule = JsonPath.read(r, "$.agent.matricule");
        mvc.perform(get("/api/rh/agents/" + id + "/badge").with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.matricule").value(matricule))
                .andExpect(jsonPath("$.codeBarreSvg").value(containsString("<svg")));
        mvc.perform(get("/api/rh/agents/" + id + "/badge").with(en(agent("curieux", comptabilite))))
                .andExpect(status().isForbidden());
    }

    private Map<String, Object> saisieSans(ht.arca.plateforme.socle.domaine.Direction d) {
        Map<String, Object> s = saisieAgent(d);
        s.remove("matricule");
        return s;
    }

    @Test
    void chaque_consultation_par_un_autre_que_l_agent_est_tracee() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        Utilisateur lui = agent("titulaire", comptabilite);
        remplacer(gestionnaire, "/api/rh/agents/" + id + "/compte", Map.of("utilisateurId", lui.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.agent.compte").value(lui.getIdentifiant()));
        long avant = consultations(id);

        mvc.perform(get("/api/rh/agents/" + id).with(en(gestionnaire))).andExpect(status().isOk());
        assertThat(consultations(id)).isEqualTo(avant + 1);

        // L'agent voit son propre dossier, sans trace (RG-20).
        mvc.perform(get("/api/rh/mon-dossier").with(en(lui))).andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.id").value(id))
                .andExpect(jsonPath("$.modifiable").value(false));
        mvc.perform(get("/api/rh/agents/" + id).with(en(lui))).andExpect(status().isOk());
        assertThat(consultations(id)).isEqualTo(avant + 1);
    }

    @Test
    void un_agent_sans_dossier_n_a_rien_a_voir() throws Exception {
        mvc.perform(get("/api/rh/mon-dossier").with(en(agent("seul", comptabilite)))).andExpect(status().isNoContent());
    }

    @Test
    void personne_d_autre_ne_voit_un_dossier_ni_dg_ni_auditeur_ni_admin_ni_un_collegue() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        for (Utilisateur u : List.of(avecRole("dg", "DIRECTION_GENERALE", null), avecRole("aud", "AUDITEUR_INTERNE", null),
                administrateur(), avecRole("chef", "CHEF_SERVICE", comptabilite), agent("collegue", comptabilite))) {
            mvc.perform(get("/api/rh/agents/" + id).with(en(u))).andExpect(status().isNotFound());
            mvc.perform(get("/api/rh/agents/" + id + "/pieces").with(en(u))).andExpect(status().isNotFound());
            mvc.perform(get("/api/rh/agents").with(en(u))).andExpect(status().isForbidden());
        }
    }

    @Test
    void un_gestionnaire_limite_a_une_direction_ne_voit_que_ses_agents() throws Exception {
        long ici = creerDossier(gestionnaire, comptabilite);
        long ailleurs = creerDossier(gestionnaire, autreDirection);
        Utilisateur local = avecRole("rh-da", "DIRECTEUR_RH", da);
        mvc.perform(get("/api/rh/agents/" + ici).with(en(local))).andExpect(status().isOk());
        mvc.perform(get("/api/rh/agents/" + ailleurs).with(en(local))).andExpect(status().isNotFound());
        envoyer(local, "/api/rh/agents", saisieAgent(autreDirection)).andExpect(status().isNotFound());
        mvc.perform(get("/api/rh/agents").param("taille", "100").with(en(local))).andExpect(status().isOk())
                .andExpect(jsonPath("$.elements[?(@.id == " + ailleurs + ")]").isEmpty())
                .andExpect(jsonPath("$.elements[?(@.id == " + ici + ")]", hasSize(1)));
    }

    @Test
    void un_compte_ne_se_relie_qu_a_un_seul_dossier() throws Exception {
        long a = creerDossier(gestionnaire, comptabilite);
        long b = creerDossier(gestionnaire, comptabilite);
        Utilisateur lui = agent("titulaire", comptabilite);
        mvc.perform(get("/api/rh/comptes-a-relier").param("q", lui.getIdentifiant()).with(en(gestionnaire)))
                .andExpect(jsonPath("$", hasSize(1)));
        remplacer(gestionnaire, "/api/rh/agents/" + a + "/compte", Map.of("utilisateurId", lui.getId()))
                .andExpect(status().isOk());
        remplacer(gestionnaire, "/api/rh/agents/" + b + "/compte", Map.of("utilisateurId", lui.getId()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("COMPTE_DEJA_RELIE"));
        mvc.perform(get("/api/rh/comptes-a-relier").param("q", lui.getIdentifiant()).with(en(gestionnaire)))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void l_anciennete_additionne_les_periodes_sans_compter_deux_fois_les_chevauchements() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        envoyer(gestionnaire, "/api/rh/agents/" + id + "/periodes", Map.of("statutEmploi", "CONTRACTUEL",
                "dateDebut", "2015-10-01", "dateFin", "2017-09-30")).andExpect(status().isCreated());
        envoyer(gestionnaire, "/api/rh/agents/" + id + "/periodes", Map.of("statutEmploi", "FONCTIONNAIRE",
                "dateDebut", "2017-10-01")).andExpect(status().isCreated());
        mvc.perform(get("/api/rh/agents/" + id).with(en(gestionnaire)))
                .andExpect(jsonPath("$.periodes", hasSize(2)));

        var periodes = List.<ht.arca.plateforme.rh.domaine.PeriodeService>of();
        assertThat(Anciennete.calculer(LocalDate.of(2020, 1, 1), null, periodes, LocalDate.of(2025, 6, 30)))
                .isEqualTo(new Anciennete(5, 6));
    }

    @Test
    void les_pieces_se_deposent_s_ouvrent_avec_trace_et_se_retirent() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        byte[] pdf = "%PDF-1.4 contrat".getBytes(StandardCharsets.UTF_8);
        String r = mvc.perform(multipart("/api/rh/agents/" + id + "/pieces")
                        .file(new MockMultipartFile("fichier", "contrat 2015.pdf", "application/pdf", pdf))
                        .param("categorie", "CONTRAT").param("libelle", "Contrat initial")
                        .with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long piece = ((Number) JsonPath.read(r, "$.id")).longValue();

        mvc.perform(multipart("/api/rh/agents/" + id + "/pieces")
                        .file(new MockMultipartFile("fichier", "script.html", "text/html", "<x>".getBytes()))
                        .param("categorie", "AUTRE").param("libelle", "Page").with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TYPE_REFUSE"));
        // Pièces en PDF ou en photo seulement : un document Word est refusé.
        mvc.perform(multipart("/api/rh/agents/" + id + "/pieces")
                        .file(new MockMultipartFile("fichier", "lettre.docx",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "x".getBytes()))
                        .param("categorie", "CORRESPONDANCE").param("libelle", "Lettre").with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TYPE_REFUSE"));

        long avant = jdbc.sql("SELECT count(*) FROM socle.journal_audit WHERE action = 'CONSULTATION_SENSIBLE' "
                + "AND entite_type = 'piece_jointe' AND entite_id = ?").params(String.valueOf(piece)).query(Long.class).single();
        mvc.perform(get("/api/rh/agents/" + id + "/pieces/" + piece + "/fichier").with(en(gestionnaire)))
                .andExpect(status().isOk())
                .andExpect(content().bytes(pdf))
                .andExpect(header().string("Content-Disposition", containsString("attachment")));
        long apres = jdbc.sql("SELECT count(*) FROM socle.journal_audit WHERE action = 'CONSULTATION_SENSIBLE' "
                + "AND entite_type = 'piece_jointe' AND entite_id = ?").params(String.valueOf(piece)).query(Long.class).single();
        assertThat(apres).isEqualTo(avant + 1);

        envoyer(gestionnaire, "/api/rh/agents/" + id + "/pieces/" + piece + "/retrait", Map.of())
                .andExpect(status().isUnprocessableContent());
        envoyer(gestionnaire, "/api/rh/agents/" + id + "/pieces/" + piece + "/retrait", Map.of("texte", "Doublon"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/rh/agents/" + id + "/pieces").with(en(gestionnaire))).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void rg26_le_depart_n_est_cloture_qu_apres_restitution_des_biens() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        Utilisateur lui = agent("partant", comptabilite);
        remplacer(gestionnaire, "/api/rh/agents/" + id + "/compte", Map.of("utilisateurId", lui.getId()));
        Utilisateur admin = administrateur();

        envoyer(gestionnaire, "/api/rh/agents/" + id + "/depart/cloture", Map.of())
                .andExpect(status().isUnprocessableContent());
        envoyer(gestionnaire, "/api/rh/agents/" + id + "/depart", Map.of("date", "2026-12-31", "motif", "DEMISSION"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.agent.statut").value("DEPART_EN_COURS"));

        BiensFictifs.PAR_AGENT.put(id, List.of(new BiensAffectes.Bien("PATRIMOINE", "INV-0042", "Ordinateur portable")));
        mvc.perform(get("/api/rh/agents/" + id + "/depart/biens").with(en(gestionnaire)))
                .andExpect(jsonPath("$[0].reference").value("INV-0042"));
        envoyer(gestionnaire, "/api/rh/agents/" + id + "/depart/cloture", Map.of())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BIENS_NON_RESTITUES"));

        BiensFictifs.PAR_AGENT.remove(id);
        envoyer(gestionnaire, "/api/rh/agents/" + id + "/depart/cloture", Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.agent.statut").value("SORTI"));
        // L'administrateur est prévenu de désactiver le compte (RH ne touche pas aux comptes).
        assertThat(jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'DEPART_CLOTURE'")
                .params(admin.getId()).query(Long.class).single()).isEqualTo(1);
    }

    @Autowired ht.arca.plateforme.rh.service.DepartService departs;

    @Test
    void un_agent_parti_dont_le_compte_est_ouvert_est_signale_aux_administrateurs() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        Utilisateur lui = agent("parti", comptabilite);
        remplacer(gestionnaire, "/api/rh/agents/" + id + "/compte", Map.of("utilisateurId", lui.getId()));
        Utilisateur admin = administrateur();
        LocalDate dernierJour = LocalDate.now(horloge).plusDays(3);
        envoyer(gestionnaire, "/api/rh/agents/" + id + "/depart",
                Map.of("date", dernierJour.toString(), "motif", "DEMISSION")).andExpect(status().isOk());

        // Le dernier jour, l'agent travaille encore : rien à signaler.
        horloge.avancer(java.time.Duration.ofDays(3));
        departs.rappelerComptesOuverts();
        assertThat(avisDeDepart(admin, lui)).isZero();
        mvc.perform(get("/api/rh/comptes/a-desactiver").with(en(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.utilisateurId == " + lui.getId() + ")]").isEmpty());

        // Le lendemain, un seul avis, même si la tâche repasse.
        horloge.avancer(java.time.Duration.ofDays(1));
        departs.rappelerComptesOuverts();
        departs.rappelerComptesOuverts();
        assertThat(avisDeDepart(admin, lui)).isEqualTo(1);
        mvc.perform(get("/api/rh/comptes/a-desactiver").with(en(admin)))
                .andExpect(jsonPath("$[?(@.utilisateurId == " + lui.getId() + ")]", hasSize(1)));
        mvc.perform(get("/api/rh/comptes/a-desactiver").with(en(gestionnaire))).andExpect(status().isForbidden());

        envoyer(admin, "/api/utilisateurs/" + lui.getId() + "/statut", Map.of("statut", "DESACTIVE")).andExpect(status().isOk());
        mvc.perform(get("/api/rh/comptes/a-desactiver").with(en(admin)))
                .andExpect(jsonPath("$[?(@.utilisateurId == " + lui.getId() + ")]").isEmpty());
    }

    private long avisDeDepart(Utilisateur admin, Utilisateur parti) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'DEPART_ECHU' AND lien = ?")
                .params(admin.getId(), "/administration/comptes/" + parti.getId()).query(Long.class).single();
    }
}
