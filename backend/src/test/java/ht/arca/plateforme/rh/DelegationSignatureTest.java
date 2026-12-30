package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** Le DGA ne signe, à la place du DG absent, que les affaires courantes déléguées (décret du 17 mai 2005, art. 167 à 170). */
class DelegationSignatureTest extends TestRhBase {

    private static final String URL = "/api/delegation-signature";
    private static final String CONGE = "RH_CONGE_DECIDER";
    private static final String REPARATION = "VEHICULES_REPARATION_DECIDER";

    @Autowired TitulairesRequetes titulaires;
    @Autowired DecisionDirectionGenerale directionGenerale;

    Utilisateur dg, dga;
    LocalDate jour;

    @BeforeEach
    void preparer() {
        organigramme();
        dg = avecRole("pdg", "DIRECTION_GENERALE", null);
        dga = avecRole("pdga", "DGA", null);
        jour = droits.aujourdhui();
    }

    private Map<String, Object> saisie(String... objets) {
        return new HashMap<>(Map.of("beneficiaireId", dga.getId(), "objets", List.of(objets), "du", jour.toString(),
                "au", jour.plusDays(4).toString(), "absence", "Mission à l'étranger", "publication", "Le Moniteur n° 12"));
    }

    private ResultActions deleguer(Utilisateur u, String... objets) throws Exception {
        return envoyer(u, URL, saisie(objets));
    }

    private void refuserAvec(String champ, Object valeur, String code) throws Exception {
        Map<String, Object> m = saisie(CONGE);
        m.put(champ, valeur);
        refuse(envoyer(dg, URL, m), code);
    }

    private boolean peut(Utilisateur u, String permission) {
        return droits.charger(utilisateurs.findById(u.getId()).orElseThrow()).aPermission(permission);
    }

    private long delegation(String objet) throws Exception {
        List<Integer> ids = JsonPath.read(mvc.perform(get(URL).with(en(dg))).andReturn().getResponse().getContentAsString(),
                "$.objets[?(@.code == '" + objet + "')].delegation.id");
        return ids.getFirst();
    }

    private ResultActions retirer(Utilisateur u, long id) throws Exception {
        return mvc.perform(delete(URL + "/" + id).with(en(u)).with(csrf()));
    }

    private static void refuse(ResultActions r, String code) throws Exception {
        r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));
    }

    private int notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Integer.class).single();
    }

    @ParameterizedTest
    @ValueSource(strings = {CONGE, REPARATION})
    void le_dga_signe_seulement_sous_la_delegation_du_dg(String objet) throws Exception {
        assertThat(peut(dga, objet)).isFalse();
        assertThat(directionGenerale.decideurs(objet, null)).contains(dg.getId()).doesNotContain(dga.getId());
        assertThat(titulaires.titulaires(objet, comptabilite.getId(), jour)).contains(dg.getId()).doesNotContain(dga.getId());

        deleguer(dg, objet).andExpect(status().isNoContent());
        assertThat(peut(dga, objet)).isTrue();
        assertThat(directionGenerale.decideurs(objet, null)).contains(dg.getId(), dga.getId());
        assertThat(titulaires.titulaires(objet, comptabilite.getId(), jour)).contains(dg.getId(), dga.getId());
        assertThat(notifications(dga, "SIGNATURE_DELEGUEE")).isEqualTo(1);

        retirer(dg, delegation(objet)).andExpect(status().isNoContent());
        assertThat(peut(dga, objet)).isFalse();
        assertThat(directionGenerale.decideurs(objet, null)).doesNotContain(dga.getId());
        assertThat(notifications(dga, "SIGNATURE_RETIREE")).isEqualTo(1);
    }

    /** Ni postes, ni formation, ni prêts, ni intérims : ce ne sont pas des affaires courantes. */
    @ParameterizedTest
    @ValueSource(strings = {"RH_PRET_DECIDER", "RH_POSTE_DECIDER", "RH_FORMATION_DECIDER", "RH_INTERIM_DESIGNER", "SOCLE_ROLE_ATTRIBUER"})
    void le_reste_ne_se_delegue_pas(String objet) throws Exception {
        assertThat(peut(dga, objet)).isFalse();
        refuse(deleguer(dg, CONGE, objet), "OBJET_INVALIDE");
        assertThat(peut(dga, CONGE)).isFalse();
    }

    /** Une future permission de décision donnée au rôle DGA doit, elle aussi, passer par la signature du DG. */
    @Test
    void toute_permission_sensible_du_dga_demande_une_delegation() {
        assertThat(jdbc.sql("""
                SELECT p.code FROM socle.role r JOIN socle.role_permission rp ON rp.role_id = r.id
                JOIN socle.permission p ON p.id = rp.permission_id
                WHERE r.code = 'DGA' AND p.sensible AND p.signature_deleguee IS NULL""").query(String.class).list()).isEmpty();
    }

    @Test
    void la_delegation_est_personnelle() throws Exception {
        Utilisateur autreDga = avecRole("pdga2", "DGA", null);
        deleguer(dg, CONGE).andExpect(status().isNoContent());
        assertThat(peut(autreDga, CONGE)).isFalse();
        assertThat(directionGenerale.decideurs(CONGE, null)).doesNotContain(autreDga.getId());
        refuserAvec("beneficiaireId", avecRole("dir", "DIRECTEUR", comptabilite).getId(), "BENEFICIAIRE_INVALIDE");
    }

    @Test
    void elle_commence_et_finit_aux_dates_choisies() throws Exception {
        Map<String, Object> m = saisie(CONGE);
        m.put("du", jour.plusDays(2).toString());
        m.put("au", jour.plusDays(3).toString());
        envoyer(dg, URL, m).andExpect(status().isNoContent());
        for (boolean attendu : new boolean[] {false, false, true, true, false}) {
            assertThat(peut(dga, CONGE)).isEqualTo(attendu);
            horloge.avancer(java.time.Duration.ofDays(1));
        }
        // Échue, elle passe dans l'historique et la signature peut être déléguée de nouveau.
        mvc.perform(get(URL).with(en(dg))).andExpect(jsonPath("$.historique[0].objet").value("Congés"));
        jour = droits.aujourdhui();
        deleguer(dg, CONGE).andExpect(status().isNoContent());
    }

    /** L'objet, la durée, l'absence et la publication sont obligatoires (art. 167, 169 et 169.2). */
    @Test
    void les_saisies_incorrectes_sont_refusees() throws Exception {
        refuse(deleguer(dg), "OBJET_INVALIDE");
        refuserAvec("du", jour.minusDays(1).toString(), "PERIODE_INVALIDE");
        refuserAvec("au", jour.minusDays(1).toString(), "PERIODE_INVALIDE");
        refuserAvec("au", null, "PERIODE_INVALIDE");
        refuserAvec("absence", " ", "ABSENCE_OBLIGATOIRE");
        refuserAvec("publication", null, "PUBLICATION_OBLIGATOIRE");
        deleguer(dg, CONGE).andExpect(status().isNoContent());
        refuse(deleguer(dg, CONGE, REPARATION), "DEJA_DELEGUEE");
        assertThat(peut(dga, REPARATION)).isFalse();
        long id = delegation(CONGE);
        retirer(dg, id).andExpect(status().isNoContent());
        refuse(retirer(dg, id), "DELEGATION_FERMEE");
    }

    @Test
    void seul_le_dg_delegue_et_jamais_le_dga_meme_s_il_assure_l_interim_du_dg() throws Exception {
        deleguer(dga, CONGE).andExpect(status().isForbidden());
        for (String role : List.of("ADMIN_PLATEFORME", "DIRECTEUR_RH", "AUDITEUR_INTERNE")) {
            deleguer(avecRole("autre", role, null), CONGE).andExpect(status().isForbidden());
        }
        attribuer(dga, "DIRECTION_GENERALE", null, jour, jour);
        assertThat(peut(dga, CONGE)).as("l'intérim du DG lui donne les pouvoirs du DG").isTrue();
        deleguer(dga, CONGE).andExpect(status().isForbidden());
        mvc.perform(get(URL).with(en(dga))).andExpect(status().isOk()).andExpect(jsonPath("$.peutDeleguer").value(false));
    }

    @Test
    void le_dga_voit_ce_qu_il_peut_signer() throws Exception {
        Map<String, Object> m = saisie(CONGE);
        m.put("precisions", "Dix jours au plus");
        envoyer(dg, URL, m).andExpect(status().isNoContent());
        mvc.perform(get(URL).with(en(dga))).andExpect(status().isOk())
                .andExpect(jsonPath("$.objets[*].nom", contains("Congés", "Réparations de véhicules")))
                .andExpect(jsonPath("$.objets[0].delegation.precisions").value("Dix jours au plus"))
                .andExpect(jsonPath("$.objets[0].delegation.publication").value("Le Moniteur n° 12"))
                .andExpect(jsonPath("$.objets[1].delegation").isEmpty());
        mvc.perform(get(URL).with(en(avecRole("chef", "CHEF_SERVICE", comptabilite)))).andExpect(status().isForbidden());
    }
}
