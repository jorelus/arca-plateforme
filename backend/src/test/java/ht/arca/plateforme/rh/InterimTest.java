package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.service.InterimService;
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

/** Intérim d'un responsable en congé : proposé par SIGA, décidé par le DG ou le DGA, activé par l'administrateur. */
class InterimTest extends TestRhBase {

    @Autowired InterimService interims;

    Utilisateur rh, dg, dga, admin, directeur, autreDirecteur, employe;
    long annuel;

    @BeforeEach
    void preparer() {
        fixerLeJourDesConges();
        organigramme();
        rh = avecRole("rh", "DIRECTEUR_RH", null);
        dg = avecRole("dg", "DIRECTION_GENERALE", null);
        dga = avecRole("dga", "DGA", null);
        admin = avecRole("admin", "ADMIN_PLATEFORME", null);
        directeur = responsable("dir", da);
        autreDirecteur = responsable("dir2", autreDirection);
        employe = avecDossier(agent("employe", comptabilite));
        annuel = jdbc.sql("SELECT id FROM rh.type_conge WHERE code = 'ANNUEL'").query(Long.class).single();
    }

    /** Directeur à la tête de son entité, avec son rôle et son dossier. */
    private Utilisateur responsable(String prefixe, Direction entite) {
        Utilisateur u = avecRole(prefixe, "DIRECTEUR", entite);
        u.setNom(identifiantUnique("Nom")); // les autres tests laissent leurs congés dans la base
        avecDossier(utilisateurs.save(u));
        Direction d = directions.findById(entite.getId()).orElseThrow();
        d.setResponsableId(u.getId());
        directions.save(d);
        return u;
    }

    private long demander(Utilisateur u, String debut, String fin) throws Exception {
        String r = envoyer(u, "/api/rh/conges", Map.of("typeId", annuel, "dateDebut", debut, "dateFin", fin,
                "signature", "MotDePasse-2026")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.demande.id")).longValue();
    }

    /** Congé d'un directeur, du lundi au vendredi, accordé par la Direction générale. Reprise le lundi 18. */
    private long congeAccorde(Utilisateur u, Utilisateur decideur) throws Exception {
        long id = demander(u, "2027-01-11", "2027-01-15");
        if (!u.equals(directeur) && !u.equals(autreDirecteur)) { // le DG et le DGA passent par le contrôle de la DRH
            envoyer(rh, "/api/rh/conges/" + id + "/traitement", Map.of("avis", "FAVORABLE", "signature", "MotDePasse-2026"))
                    .andExpect(status().isOk());
        }
        envoyer(decideur, "/api/rh/conges/" + id + "/traitement", Map.of("avis", "FAVORABLE", "signature", "MotDePasse-2026",
                "derogation", "Accordé")).andExpect(status().isOk()).andExpect(jsonPath("$.demande.statut").value("ACCORDEE"));
        return id;
    }

    private ResultActions designer(Utilisateur par, long conge, Utilisateur remplacant, String motif) throws Exception {
        Map<String, Object> m = new HashMap<>(Map.of("remplacantId", remplacant.getId()));
        m.put("motif", motif);
        return envoyer(par, "/api/rh/interims/" + conge + "/designation", m);
    }

    private long roleDe(Utilisateur u) {
        return attributions.historique(u.getId()).getFirst().getId();
    }

    private ResultActions activer(Utilisateur par, long conge, Utilisateur absent) throws Exception {
        return envoyer(par, "/api/rh/interims/" + conge + "/activation", Map.of("attributionIds", List.of(roleDe(absent))));
    }

    private boolean peutDirigerLaDa(Utilisateur u) {
        return droits.titulaires("RH_CONGE_AVIS_DIRECTION", da.getId()).contains(u.getId());
    }

    private long notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }

    @Test
    void propose_designe_active_puis_s_arrete_a_la_reprise() throws Exception {
        long conge = congeAccorde(directeur, dg);
        assertThat(notifications(dg, "INTERIM_A_DESIGNER")).isEqualTo(1);
        assertThat(notifications(dga, "INTERIM_A_DESIGNER")).isEqualTo(1);

        String propositions = mvc.perform(get("/api/rh/interims/" + conge + "/candidats").with(en(dg)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Boolean>>read(propositions, "$[?(@.utilisateurId == " + autreDirecteur.getId() + ")].propose"))
                .containsExactly(true);
        assertThat(JsonPath.<List<Boolean>>read(propositions, "$[?(@.utilisateurId == " + employe.getId() + ")].propose"))
                .containsExactly(false);
        assertThat(JsonPath.<List<Object>>read(propositions, "$[?(@.utilisateurId == " + directeur.getId() + ")]")).isEmpty();

        designer(dga, conge, autreDirecteur, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.etat").value("DESIGNE")).andExpect(jsonPath("$.au").value("2027-01-17"));
        assertThat(notifications(admin, "INTERIM_A_ACTIVER")).isEqualTo(1);
        assertThat(notifications(autreDirecteur, "INTERIM_DESIGNE")).isEqualTo(1);
        assertThat(notifications(directeur, "INTERIM_DESIGNE")).isEqualTo(1);
        assertThat(peutDirigerLaDa(autreDirecteur)).isFalse();

        activer(admin, conge, directeur).andExpect(status().isOk()).andExpect(jsonPath("$.etat").value("ACTIF"));
        // Rien avant le départ, tout pendant le congé (week-end compris), plus rien le jour de la reprise.
        assertThat(peutDirigerLaDa(autreDirecteur)).isFalse();
        horloge.regler(java.time.Instant.parse("2027-01-11T14:00:00Z"));
        assertThat(peutDirigerLaDa(autreDirecteur)).isTrue();
        horloge.regler(java.time.Instant.parse("2027-01-17T14:00:00Z"));
        assertThat(peutDirigerLaDa(autreDirecteur)).isTrue();
        horloge.regler(java.time.Instant.parse("2027-01-18T14:00:00Z"));
        assertThat(peutDirigerLaDa(autreDirecteur)).isFalse();
    }

    @Test
    void le_conge_annule_emporte_l_interim_et_ses_roles() throws Exception {
        long conge = congeAccorde(directeur, dg);
        designer(dg, conge, autreDirecteur, null).andExpect(status().isOk());
        activer(admin, conge, directeur).andExpect(status().isOk());
        envoyer(dg, "/api/rh/conges/" + conge + "/annulation", Map.of("texte", "Reporté")).andExpect(status().isOk());
        assertThat(attributions.historique(autreDirecteur.getId())).filteredOn(a -> a.estRetiree()).hasSize(1);
        // Son propre rôle de directeur reste.
        assertThat(attributions.historique(autreDirecteur.getId())).filteredOn(a -> !a.estRetiree()).hasSize(1);
        assertThat(notifications(autreDirecteur, "INTERIM_RETIRE")).isEqualTo(1);
        assertThat(ligne(dg, conge)).isEmpty();
    }

    @Test
    void un_agent_d_un_autre_rang_demande_un_motif_et_un_absent_est_refuse() throws Exception {
        long conge = congeAccorde(directeur, dg);
        designer(dg, conge, employe, null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        designer(dg, conge, employe, "Seul à connaître les dossiers").andExpect(status().isOk());
        congeAccorde(autreDirecteur, dg);
        designer(dg, conge, autreDirecteur, null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("REMPLACANT_ABSENT"));
        designer(dg, conge, directeur, null).andExpect(jsonPath("$.code").value("REMPLACANT_INCONNU"));
    }

    @Test
    void sans_interim_puis_changement_d_avis_et_arret_par_l_administrateur() throws Exception {
        long conge = congeAccorde(directeur, dg);
        envoyer(dg, "/api/rh/interims/" + conge + "/sans-interim", Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.etat").value("SANS_INTERIM"));
        activer(admin, conge, directeur).andExpect(jsonPath("$.code").value("INTERIM_FERME"));
        designer(dg, conge, autreDirecteur, null).andExpect(status().isOk());
        activer(admin, conge, directeur).andExpect(status().isOk());
        designer(dg, conge, employe, "Autre choix").andExpect(jsonPath("$.code").value("INTERIM_ACTIF"));
        envoyer(admin, "/api/rh/interims/" + conge + "/fin", Map.of()).andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(admin, "/api/rh/interims/" + conge + "/fin", Map.of("motif", "Retour anticipé")).andExpect(status().isOk())
                .andExpect(jsonPath("$.etat").value("TERMINE"));
        designer(dg, conge, employe, "Autre choix").andExpect(status().isOk());
    }

    @Test
    void le_dg_designe_son_propre_interim_mais_pas_le_dga_le_sien() throws Exception {
        avecDossier(dg);
        avecDossier(dga);
        Direction siege = dg();
        Long titulaire = siege.getResponsableId();
        Long adjoint = siege.getAdjointId();
        siege.setResponsableId(dg.getId());
        siege.setAdjointId(dga.getId());
        directions.save(siege);
        try {
            long congeDg = congeAccorde(dg, dga);
            designer(dga, congeDg, dga, null).andExpect(jsonPath("$.code").value("REMPLACANT_INCONNU"));
            designer(dg, congeDg, dga, null).andExpect(status().isOk());
            long congeDga = congeAccorde(dga, dg);
            designer(dga, congeDga, directeur, "Motif").andExpect(status().isForbidden());
        } finally {
            Direction d = dg();
            d.setResponsableId(titulaire);
            d.setAdjointId(adjoint);
            directions.save(d);
        }
    }

    @Test
    void rien_pour_un_agent_qui_n_est_pas_responsable_et_role_admin_jamais_transmis() throws Exception {
        attribuer(directeur, "ADMIN_PLATEFORME", null, LocalDate.now(horloge).minusDays(1), null);
        long conge = congeAccorde(directeur, dg);
        assertThat(JsonPath.<List<String>>read(liste(admin), "$[?(@.demandeId == " + conge + ")].roles[*].libelle"))
                .containsExactly("Directeur");
        // Une demande sans rapport avec un responsable n'apparaît pas.
        Long simple = jdbc.sql("""
                INSERT INTO rh.demande_conge (agent_id, type_conge_id, date_debut, date_fin, date_reprise, jours_ouvrables, exercice,
                    direction_id, statut, saisie_par, soumise_le)
                SELECT id, :type, DATE '2027-01-11', DATE '2027-01-15', DATE '2027-01-18', 5, 2026, direction_id, 'ACCORDEE',
                    utilisateur_id, now() FROM rh.agent WHERE utilisateur_id = :u RETURNING id""")
                .param("type", annuel).param("u", employe.getId()).query(Long.class).single();
        assertThat(ligne(dg, simple)).isEmpty();
        mvc.perform(get("/api/rh/interims").with(en(directeur))).andExpect(status().isOk()); // administrateur aussi
        mvc.perform(get("/api/rh/interims").with(en(employe))).andExpect(status().isForbidden());
    }

    @Test
    void rappel_du_matin_une_seule_fois() throws Exception {
        congeAccorde(directeur, dg);
        interims.rappeler();
        assertThat(avisDeDepart()).isEqualTo(1); // trop tôt
        horloge.regler(java.time.Instant.parse("2027-01-08T14:00:00Z"));
        interims.rappeler();
        interims.rappeler();
        assertThat(avisDeDepart()).isEqualTo(2);
    }

    /** Avis reçus par le DG au sujet de ce directeur seulement. */
    private long avisDeDepart() {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'INTERIM_A_DESIGNER' AND titre LIKE ?")
                .params(dg.getId(), "%" + directeur.getNom()).query(Long.class).single();
    }

    private String liste(Utilisateur u) throws Exception {
        return mvc.perform(get("/api/rh/interims").with(en(u))).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
    }

    private List<Object> ligne(Utilisateur u, long conge) throws Exception {
        List<Object> l = JsonPath.read(liste(u), "$[?(@.demandeId == " + conge + " && @.etat != null)]");
        return l;
    }
}
