package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.vehicules.service.PermisService;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Permis des chauffeurs : enregistrement, alerte avant l'expiration, renouvellement. */
class PermisChauffeurTest extends TestVehiculesBase {

    static final String PERMIS = "/api/vehicules/permis";

    @Autowired
    PermisService service;

    Utilisateur chauffeur;
    long dossier;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        // La base de test est gardée : les permis des autres tests préviendraient aussi ce gestionnaire.
        jdbc.sql("DELETE FROM vehicules.permis_chauffeur").update();
        chauffeur = agent("ch", logistique);
        dossier = dossierDe(chauffeur);
    }

    @Test
    void leChauffeurEtLaLogistiqueSontPrevenusAvantLExpirationPuisApres() throws Exception {
        long p = id(envoyer(parc, PERMIS, saisie(60)).andExpect(status().isCreated()).andExpect(jsonPath("$.etat").value("A_VENIR")), "$.id");
        service.alerter();
        assertThat(notifications(chauffeur, "PERMIS_CHAUFFEUR")).isZero();
        horloge.avancer(Duration.ofDays(35));
        service.alerter();
        service.alerter();
        assertThat(notifications(chauffeur, "PERMIS_CHAUFFEUR")).isEqualTo(1);
        assertThat(notifications(parc, "PERMIS_CHAUFFEUR")).isEqualTo(1);
        horloge.avancer(Duration.ofDays(30));
        service.alerter();
        assertThat(notifications(chauffeur, "PERMIS_CHAUFFEUR")).isEqualTo(2);
        mvc.perform(get("/api/vehicules/mon-permis").with(en(chauffeur))).andExpect(jsonPath("$[0].etat").value("DEPASSEE"));

        remplacer(chauffeur, PERMIS + "/" + p, saisie(365)).andExpect(status().isForbidden());
        remplacer(parc, PERMIS + "/" + p, saisie(365)).andExpect(status().isOk()).andExpect(jsonPath("$.etat").value("A_VENIR"));
        service.alerter();
        assertThat(notifications(chauffeur, "PERMIS_CHAUFFEUR")).isEqualTo(2);
        supprimer(parc, PERMIS + "/" + p).andExpect(status().isNoContent());
        mvc.perform(get("/api/vehicules/mon-permis").with(en(chauffeur))).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unAgentQuiAUnVehiculeSansPermisEstSignale() throws Exception {
        long v = creerVehicule(100);
        envoyer(parc, "/api/vehicules/parc/" + v + "/affectation", Map.of("type", "AGENT", "agentId", dossier)).andExpect(status().isOk());
        String chemin = "$.manquants[?(@.agentId == " + dossier + ")]";
        mvc.perform(get(PERMIS).with(en(directeurDa))).andExpect(jsonPath(chemin).isNotEmpty());
        envoyer(parc, PERMIS, saisie(60)).andExpect(status().isCreated());
        mvc.perform(get(PERMIS).with(en(directeurDa))).andExpect(jsonPath(chemin).isEmpty());
        refuse(envoyer(parc, PERMIS, saisie(60)), "PERMIS_EXISTANT");

        Map<String, Object> inverse = saisie(-10);
        inverse.put("agentId", creerDossier(rh, logistique));
        inverse.put("dateDelivrance", aujourdhui().toString());
        refuse(envoyer(parc, PERMIS, inverse), "DATES_INVALIDES");
    }

    private Map<String, Object> saisie(int jours) {
        return new HashMap<>(Map.of("agentId", dossier, "numero", "P-100", "categorie", "B",
                "dateExpiration", aujourdhui().plusDays(jours).toString()));
    }
}
