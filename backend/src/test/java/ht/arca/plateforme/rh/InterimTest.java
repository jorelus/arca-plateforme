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

/** Intérim d'un responsable en congé : proposé par le responsable, désigné par le DG, activé par l'administrateur. */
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
        return demander(u, debut, fin, null);
    }

    private ResultActions deposer(Utilisateur u, String debut, String fin, Utilisateur propose) throws Exception {
        Map<String, Object> m = new HashMap<>(Map.of("typeId", annuel, "dateDebut", debut, "dateFin", fin,
                "signature", "MotDePasse-2026"));
        m.put("remplacantId", propose == null ? null : propose.getId());
        return envoyer(u, "/api/rh/conges", m);
    }

    private long demander(Utilisateur u, String debut, String fin, Utilisateur propose) throws Exception {
        String r = deposer(u, debut, fin, propose).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.demande.id")).longValue();
    }

    /** Congé d'un directeur, du lundi au vendredi, accordé par la Direction générale. Reprise le lundi 18. */
    private long congeAccorde(Utilisateur u, Utilisateur decideur) throws Exception {
        return congeAccorde(u, decideur, null);
    }

    private long congeAccorde(Utilisateur u, Utilisateur decideur, Utilisateur propose) throws Exception {
        long id = demander(u, "2027-01-11", "2027-01-15", propose);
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
    void l_accord_du_conge_retient_le_remplacant_propose_jusqu_a_la_reprise() throws Exception {
        long conge = congeAccorde(directeur, dg, autreDirecteur);
        mvc.perform(get("/api/rh/interims").with(en(dg))).andExpect(status().isOk());
        assertThat(JsonPath.<List<String>>read(liste(dg), "$[?(@.demandeId == " + conge + ")].etat")).containsExactly("DESIGNE");
        assertThat(JsonPath.<List<String>>read(liste(dg), "$[?(@.demandeId == " + conge + ")].au")).containsExactly("2027-01-17");
        assertThat(JsonPath.<List<String>>read(liste(dg), "$[?(@.demandeId == " + conge + ")].decidePar"))
                .containsExactly(dg.getNomComplet());
        // Rien à désigner : le DG a vu le nom avec la demande.
        assertThat(notifications(dg, "INTERIM_A_DESIGNER")).isZero();
        assertThat(notifications(directeur, "INTERIM_A_PROPOSER")).isZero();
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
    void le_responsable_propose_quelqu_un_de_meme_rang_present_a_ces_dates() throws Exception {
        String possibles = mvc.perform(get("/api/rh/conges/remplacants?du=2027-01-11&au=2027-01-15").with(en(directeur)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responsable").value(true)).andReturn().getResponse()
                .getContentAsString();
        List<Number> ids = JsonPath.read(possibles, "$.candidats[*].utilisateurId");
        assertThat(ids).extracting(Number::longValue).contains(autreDirecteur.getId())
                .doesNotContain(employe.getId(), directeur.getId());
        mvc.perform(get("/api/rh/conges/remplacants?du=2027-01-11&au=2027-01-15").with(en(employe)))
                .andExpect(jsonPath("$.responsable").value(false)).andExpect(jsonPath("$.candidats").isEmpty());

        deposer(directeur, "2027-01-11", "2027-01-15", employe).andExpect(jsonPath("$.code").value("REMPLACANT_INCONNU"));
        deposer(employe, "2027-01-11", "2027-01-15", directeur).andExpect(jsonPath("$.code").value("PAS_RESPONSABLE"));
        congeAccorde(autreDirecteur, dg);
        deposer(directeur, "2027-01-11", "2027-01-15", autreDirecteur).andExpect(jsonPath("$.code").value("REMPLACANT_ABSENT"));
    }

    @Test
    void sans_proposition_le_responsable_est_invite_a_la_faire_jusqu_a_la_designation() throws Exception {
        long conge = congeAccorde(directeur, dg);
        assertThat(notifications(directeur, "INTERIM_A_PROPOSER")).isEqualTo(1);
        assertThat(notifications(dg, "INTERIM_A_DESIGNER")).isEqualTo(1);
        assertThat(notifications(dga, "INTERIM_A_DESIGNER")).isZero();
        mvc.perform(get("/api/rh/conges/" + conge).with(en(directeur))).andExpect(jsonPath("$.interim.modifiable").value(true));
        mvc.perform(get("/api/rh/conges/" + conge).with(en(dg))).andExpect(jsonPath("$.interim.modifiable").value(false));
        proposer(dg, conge, autreDirecteur).andExpect(status().isForbidden());
        proposer(directeur, conge, autreDirecteur).andExpect(status().isOk())
                .andExpect(jsonPath("$.interim.remplacantId").value(autreDirecteur.getId()));
        assertThat(notifications(dg, "INTERIM_PROPOSE")).isEqualTo(1);
        String choix = mvc.perform(get("/api/rh/interims/" + conge + "/candidats").with(en(dg))).andReturn().getResponse()
                .getContentAsString();
        assertThat(JsonPath.<List<Number>>read(choix, "$[?(@.propose == true)].utilisateurId")).extracting(Number::longValue)
                .containsExactly(autreDirecteur.getId());
        // La Direction générale garde le choix ; ensuite la proposition ne bouge plus.
        designer(dg, conge, employe, "Autre choix").andExpect(status().isOk());
        proposer(directeur, conge, autreDirecteur).andExpect(jsonPath("$.code").value("INTERIM_FERME"));
    }

    private ResultActions proposer(Utilisateur par, long conge, Utilisateur remplacant) throws Exception {
        return remplacer(par, "/api/rh/conges/" + conge + "/remplacant", Map.of("remplacantId", remplacant.getId()));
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
    void le_dga_accorde_le_conge_mais_le_dg_confirme_le_remplacant() throws Exception {
        deleguerLaSignature(dg, dga, "RH_CONGE_DECIDER");
        long conge = congeAccorde(directeur, dga, autreDirecteur);
        assertThat(ligne(dg, conge)).isEmpty();
        assertThat(notifications(dg, "INTERIM_A_DESIGNER")).isEqualTo(1);
        assertThat(notifications(directeur, "INTERIM_A_PROPOSER")).isZero();
        // Il signe les congés, il ne désigne personne.
        mvc.perform(get("/api/rh/interims").with(en(dga))).andExpect(status().isForbidden());
        designer(dga, conge, autreDirecteur, null).andExpect(status().isForbidden());
        envoyer(dga, "/api/rh/interims/" + conge + "/sans-interim", Map.of()).andExpect(status().isForbidden());
        designer(dg, conge, autreDirecteur, null).andExpect(status().isOk()).andExpect(jsonPath("$.etat").value("DESIGNE"));
    }

    @Test
    void un_remplacant_parti_en_conge_entre_temps_n_est_pas_retenu() throws Exception {
        long conge = demander(directeur, "2027-01-11", "2027-01-15", autreDirecteur);
        congeAccorde(autreDirecteur, dg);
        envoyer(dg, "/api/rh/conges/" + conge + "/traitement", Map.of("avis", "FAVORABLE", "signature", "MotDePasse-2026",
                "derogation", "Accordé")).andExpect(status().isOk());
        assertThat(ligne(dg, conge)).isEmpty();
        assertThat(notifications(directeur, "INTERIM_A_PROPOSER")).isEqualTo(1);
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

    /** « Le DG décide de son intérim, dans les cas courants un homologue du MEF » (Orelus, 29 déc. 2026). */
    @Test
    void le_dg_choisit_seul_son_interimaire_meme_hors_de_l_arca() throws Exception {
        avecDossier(dg);
        avecDossier(dga);
        Utilisateur interimaire = agent("dgint", comptabilite);
        attribuer(interimaire, "DIRECTION_GENERALE", null, LocalDate.now(horloge).minusDays(1), LocalDate.now(horloge).plusYears(1));
        long conge = demander(dg, "2027-01-11", "2027-01-15");
        assertThat(notifications(dg, "INTERIM_A_DESIGNER")).isEqualTo(1);
        assertThat(notifications(dg, "INTERIM_A_PROPOSER")).isZero();
        designer(interimaire, conge, directeur, "Motif").andExpect(status().isForbidden());

        // Quelqu'un d'ici d'abord, puis un homologue du MEF : il n'a pas de compte, aucun accès n'est à ouvrir.
        designer(dg, conge, dga, "Adjoint").andExpect(status().isOk());
        exterieur(dg, conge, Map.of("nom", "Paul Michel")).andExpect(jsonPath("$.code").value("EXTERIEUR_INCOMPLET"));
        Map<String, Object> homologue = Map.of("nom", "Paul Michel", "fonction", "Directeur général du Trésor, MEF", "acte", "Lettre DG-12");
        exterieur(interimaire, conge, homologue).andExpect(status().isForbidden());
        exterieur(dg, conge, homologue).andExpect(status().isOk()).andExpect(jsonPath("$.etat").value("ACTIF"))
                .andExpect(jsonPath("$.remplacant").value("Paul Michel, Directeur général du Trésor, MEF"))
                .andExpect(jsonPath("$.acte").value("Lettre DG-12")).andExpect(jsonPath("$.congeDuDg").value(true))
                .andExpect(jsonPath("$.peutDesigner").value(true)).andExpect(jsonPath("$.roles").isEmpty());
        assertThat(notifications(dga, "INTERIM_RETIRE")).isEqualTo(1);
        activer(admin, conge, dg).andExpect(jsonPath("$.code").value("INTERIM_FERME"));

        // Il peut changer d'avis ; le congé annulé emporte l'intérim.
        designer(dg, conge, dga, "Adjoint").andExpect(status().isOk()).andExpect(jsonPath("$.acte").isEmpty());
        exterieur(dg, conge, homologue).andExpect(status().isOk());
        envoyer(dg, "/api/rh/conges/" + conge + "/annulation", Map.of("texte", "Reporté")).andExpect(status().isOk());
        assertThat(ligne(dg, conge)).isEmpty();

        // Réservé au DG : un directeur se fait remplacer par quelqu'un de l'ARCA.
        long autre = congeAccorde(directeur, dg);
        exterieur(dg, autre, homologue).andExpect(jsonPath("$.code").value("EXTERIEUR_DG_SEULEMENT"));
    }

    @Test
    void le_nom_propose_par_le_dg_pour_lui_meme_vaut_designation() throws Exception {
        avecDossier(dg);
        avecDossier(dga);
        Direction siege = dg();
        Long titulaire = siege.getResponsableId();
        Long adjoint = siege.getAdjointId();
        siege.setResponsableId(dg.getId());
        siege.setAdjointId(dga.getId());
        directions.save(siege);
        try {
            long conge = demander(dg, "2027-02-08", "2027-02-10", dga);
            assertThat(JsonPath.<List<String>>read(liste(dg), "$[?(@.demandeId == " + conge + ")].decidePar"))
                    .containsExactly(dg.getNomComplet());
        } finally {
            Direction d = dg();
            d.setResponsableId(titulaire);
            d.setAdjointId(adjoint);
            directions.save(d);
        }
    }

    private ResultActions exterieur(Utilisateur par, long conge, Map<String, Object> m) throws Exception {
        return envoyer(par, "/api/rh/interims/" + conge + "/exterieur", m);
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
