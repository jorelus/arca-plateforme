package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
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

/** Le DGA ne décide que ce que le DG l'autorise à décider (Orelus, 29 déc. 2026). */
class PouvoirsDgaTest extends TestRhBase {

    private static final String URL = "/api/pouvoirs-dga";

    @Autowired TitulairesRequetes titulaires;
    @Autowired DecisionDirectionGenerale directionGenerale;

    Utilisateur dg, dga;

    @BeforeEach
    void preparer() {
        organigramme();
        dg = avecRole("pdg", "DIRECTION_GENERALE", null);
        dga = avecRole("pdga", "DGA", null);
    }

    private ResultActions autoriser(Utilisateur u, LocalDate du, LocalDate au, String... pouvoirs) throws Exception {
        Map<String, Object> m = new HashMap<>(Map.of("pouvoirs", List.of(pouvoirs), "limites", "Aucune"));
        m.put("du", du == null ? null : du.toString());
        m.put("au", au == null ? null : au.toString());
        return envoyer(u, URL, m);
    }

    private boolean peut(String pouvoir) {
        return droits.charger(utilisateurs.findById(dga.getId()).orElseThrow()).aPermission(pouvoir);
    }

    private long autorisation(String pouvoir) throws Exception {
        List<Integer> ids = JsonPath.read(mvc.perform(get(URL).with(en(dg))).andReturn().getResponse().getContentAsString(),
                "$.pouvoirs[?(@.code == '" + pouvoir + "')].autorisation.id");
        return ids.getFirst();
    }

    private ResultActions retirer(Utilisateur u, long id) throws Exception {
        return mvc.perform(delete(URL + "/" + id).with(en(u))
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()));
    }

    private static void refuse(ResultActions r, String code) throws Exception {
        r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));
    }

    private int notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Integer.class).single();
    }

    @ParameterizedTest
    @ValueSource(strings = {"RH_CONGE_DECIDER", "RH_INTERIM_DESIGNER", "RH_PRET_DECIDER", "RH_POSTE_DECIDER",
            "RH_FORMATION_DECIDER", "VEHICULES_REPARATION_DECIDER"})
    void chaque_pouvoir_suit_l_autorisation_du_dg(String pouvoir) throws Exception {
        LocalDate jour = droits.aujourdhui();
        assertThat(peut(pouvoir)).isFalse();
        assertThat(directionGenerale.decideurs(pouvoir, null)).contains(dg.getId()).doesNotContain(dga.getId());
        assertThat(titulaires.titulaires(pouvoir, comptabilite.getId(), jour)).contains(dg.getId()).doesNotContain(dga.getId());

        autoriser(dg, null, null, pouvoir).andExpect(status().isNoContent());
        assertThat(peut(pouvoir)).isTrue();
        assertThat(directionGenerale.decideurs(pouvoir, null)).contains(dg.getId(), dga.getId());
        assertThat(titulaires.titulaires(pouvoir, comptabilite.getId(), jour)).contains(dg.getId(), dga.getId());
        assertThat(notifications(dga, "DGA_AUTORISE")).isEqualTo(1);

        retirer(dg, autorisation(pouvoir)).andExpect(status().isNoContent());
        assertThat(peut(pouvoir)).isFalse();
        assertThat(directionGenerale.decideurs(pouvoir, null)).doesNotContain(dga.getId());
        assertThat(notifications(dga, "DGA_AUTORISATION_RETIREE")).isEqualTo(1);
    }

    /** Un futur pouvoir de décision du rôle DGA doit, lui aussi, passer par l'autorisation du DG. */
    @Test
    void toute_permission_sensible_du_dga_demande_l_autorisation() {
        assertThat(jdbc.sql("""
                SELECT p.code FROM socle.role r JOIN socle.role_permission rp ON rp.role_id = r.id
                JOIN socle.permission p ON p.id = rp.permission_id
                WHERE r.code = 'DGA' AND p.sensible AND p.autorisation_dg IS NULL""").query(String.class).list()).isEmpty();
    }

    @Test
    void la_periode_commence_et_finit_aux_dates_choisies() throws Exception {
        LocalDate jour = droits.aujourdhui();
        autoriser(dg, jour.plusDays(2), jour.plusDays(3), "RH_CONGE_DECIDER").andExpect(status().isNoContent());
        assertThat(peut("RH_CONGE_DECIDER")).isFalse();
        horloge.avancer(java.time.Duration.ofDays(2));
        assertThat(peut("RH_CONGE_DECIDER")).isTrue();
        horloge.avancer(java.time.Duration.ofDays(1));
        assertThat(peut("RH_CONGE_DECIDER")).isTrue();
        horloge.avancer(java.time.Duration.ofDays(1));
        assertThat(peut("RH_CONGE_DECIDER")).isFalse();
        // Échue, elle passe dans l'historique et le pouvoir peut être redonné.
        mvc.perform(get(URL).with(en(dg))).andExpect(jsonPath("$.historique[0].pouvoir").value("Congés"));
        autoriser(dg, null, null, "RH_CONGE_DECIDER").andExpect(status().isNoContent());
    }

    @Test
    void les_saisies_incorrectes_sont_refusees() throws Exception {
        LocalDate jour = droits.aujourdhui();
        refuse(autoriser(dg, null, null), "POUVOIRS_INVALIDES");
        refuse(autoriser(dg, null, null, "SOCLE_ROLE_ATTRIBUER"), "POUVOIRS_INVALIDES");
        refuse(autoriser(dg, jour.minusDays(1), null, "RH_CONGE_DECIDER"), "PERIODE_INVALIDE");
        refuse(autoriser(dg, jour, jour.minusDays(1), "RH_CONGE_DECIDER"), "PERIODE_INVALIDE");
        autoriser(dg, null, null, "RH_CONGE_DECIDER").andExpect(status().isNoContent());
        refuse(autoriser(dg, null, null, "RH_CONGE_DECIDER", "RH_PRET_DECIDER"), "DEJA_AUTORISE");
        assertThat(peut("RH_PRET_DECIDER")).isFalse();
        refuse(envoyer(dg, URL, Map.of("pouvoirs", List.of("RH_PRET_DECIDER"), "limites", " ")), "LIMITES_OBLIGATOIRES");
        long id = autorisation("RH_CONGE_DECIDER");
        retirer(dg, id).andExpect(status().isNoContent());
        refuse(retirer(dg, id), "AUTORISATION_FERMEE");
    }

    @Test
    void seul_le_dg_autorise_et_jamais_le_dga_meme_s_il_assure_l_interim_du_dg() throws Exception {
        autoriser(dga, null, null, "RH_CONGE_DECIDER").andExpect(status().isForbidden());
        for (String role : List.of("ADMIN_PLATEFORME", "DIRECTEUR_RH", "AUDITEUR_INTERNE")) {
            autoriser(avecRole("autre", role, null), null, null, "RH_CONGE_DECIDER").andExpect(status().isForbidden());
        }
        attribuer(dga, "DIRECTION_GENERALE", null, droits.aujourdhui(), droits.aujourdhui());
        assertThat(peut("RH_CONGE_DECIDER")).as("l'intérim du DG lui donne les pouvoirs du DG").isTrue();
        autoriser(dga, null, null, "RH_CONGE_DECIDER").andExpect(status().isForbidden());
        mvc.perform(get(URL).with(en(dga))).andExpect(status().isOk()).andExpect(jsonPath("$.peutAutoriser").value(false));
    }

    @Test
    void le_dga_voit_ses_pouvoirs_et_les_limites_du_dg() throws Exception {
        envoyer(dg, URL, Map.of("pouvoirs", List.of("RH_CONGE_DECIDER", "RH_PRET_DECIDER"), "limites", "Dix jours au plus"))
                .andExpect(status().isNoContent());
        mvc.perform(get(URL).with(en(dga))).andExpect(status().isOk())
                .andExpect(jsonPath("$.pouvoirs[*].nom", containsInAnyOrder("Congés", "Demandes de poste",
                        "Intérim des responsables", "Plan de formation", "Prêts internes", "Réparations de véhicules")))
                .andExpect(jsonPath("$.pouvoirs[?(@.code == 'RH_CONGE_DECIDER')].autorisation.limites").value("Dix jours au plus"))
                .andExpect(jsonPath("$.pouvoirs[?(@.code == 'RH_POSTE_DECIDER')].autorisation.id").isEmpty());
        mvc.perform(get(URL).with(en(avecRole("chef", "CHEF_SERVICE", comptabilite)))).andExpect(status().isForbidden());
    }

    @Test
    void le_dg_apprend_que_personne_ne_peut_decider_de_sa_demande() {
        directionGenerale.prevenirSansDecideur(dg.getId(), "votre demande de congé n° 1");
        assertThat(notifications(dg, "SANS_DECIDEUR")).isEqualTo(1);
    }
}
