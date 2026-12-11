package ht.arca.plateforme.rh;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Accueil du module RH : chiffres et listes bornés à la portée du gestionnaire. */
class TableauDeBordRhTest extends TestRhBase {

    Utilisateur gestionnaire;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("rhtb", "GESTIONNAIRE_RH", comptabilite);
    }

    @Test
    void compte_l_effectif_de_la_portee_et_liste_les_dossiers_a_completer() throws Exception {
        Utilisateur large = avecRole("rhlarge", "GESTIONNAIRE_RH", null);
        Map<String, Object> s = saisieAgent(comptabilite);
        envoyer(large, "/api/rh/agents", s).andExpect(status().isCreated());
        s = saisieAgent(comptabilite);
        s.put("statutEmploi", "CONSULTANT");
        s.put("sexe", "M");
        s.put("ninu", "0123456789");
        s.put("banqueCode", "BNC");
        s.put("numeroCompte", "12345");
        envoyer(large, "/api/rh/agents", s).andExpect(status().isCreated());
        // Hors de la portée du gestionnaire de la comptabilité : non compté.
        envoyer(large, "/api/rh/agents", saisieAgent(autreDirection)).andExpect(status().isCreated());

        mvc.perform(get("/api/rh/tableau-de-bord").with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.effectif").value(2))
                .andExpect(jsonPath("$.parStatutEmploi[?(@.cle == 'CONSULTANT')].nombre").value(1))
                .andExpect(jsonPath("$.parStatutEmploi[?(@.cle == 'FONCTIONNAIRE')].nombre").value(1))
                .andExpect(jsonPath("$.parSexe[?(@.cle == 'F')].nombre").value(1))
                .andExpect(jsonPath("$.parEntite[0].nombre").value(2))
                .andExpect(jsonPath("$.dossiersACompleter.total").value(2))
                .andExpect(jsonPath("$.dossiersACompleter.lignes[?(@.detail =~ /.*compte bancaire.*/)]").isNotEmpty())
                .andExpect(jsonPath("$.departs.total").value(0))
                .andExpect(jsonPath("$.demandesEnCours").value(0));
    }

    @Test
    void un_agent_sans_role_rh_n_y_a_pas_acces() throws Exception {
        mvc.perform(get("/api/rh/tableau-de-bord").with(en(agent("simple", comptabilite))))
                .andExpect(status().isForbidden());
    }
}
