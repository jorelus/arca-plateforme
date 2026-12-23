package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Entretien dû au premier des deux, kilomètres ou mois ; problèmes signalés ; consommation anormale. */
class EntretiensReglablesTest extends TestVehiculesBase {

    long v;
    String fiche;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        v = creerVehicule(10_000);
        fiche = "/api/vehicules/parc/" + v;
    }

    @Test
    void lEntretienEstDuAuPremierDesDeuxKilometresOuMois() throws Exception {
        assertThat(etat("VIDANGE_INITIALE")).containsExactly("A_VENIR");
        envoyer(parc, fiche + "/releves", Map.of("kilometrage", 14_500)).andExpect(status().isCreated());
        assertThat(etat("VIDANGE_INITIALE")).containsExactly("PROCHE");

        // La vidange faite, le compte repart de là : 14 600 + 5 000 km, ou six mois.
        String jour = aujourdhui().toString();
        long e = id(envoyer(parc, fiche + "/entretiens", Map.of("type", "VIDANGE", "dateDebut", jour, "travaux", "Vidange", "enCours", true))
                .andExpect(status().isCreated()), "$.id");
        envoyer(parc, "/api/vehicules/entretiens/" + e + "/fin", Map.of("dateFin", jour, "kilometrage", 14_600)).andExpect(status().isOk());
        assertThat(etat("VIDANGE_INITIALE")).isEmpty();
        mvc.perform(get(fiche).with(en(parc)))
                .andExpect(jsonPath("$.echeances[?(@.nature == 'ENTRETIEN')].kilometrage").value(19_600))
                .andExpect(jsonPath("$.echeances[?(@.nature == 'ENTRETIEN')].date").value(aujourdhui().plusMonths(6).toString()));

        // Il roule peu : le délai en mois suffit.
        horloge.avancer(Duration.ofDays(190));
        assertThat(etat("ENTRETIEN")).containsExactly("DEPASSEE");
    }

    @Test
    void unVehiculeQuiSUseVitePeutAvoirSaPropreFrequence() throws Exception {
        List<Map<String, Object>> propres = List.of(Map.of("operation", "VIDANGE", "kilometres", 400, "propre", true),
                Map.of("operation", "FREINS"), Map.of("operation", "PNEUS"), Map.of("operation", "BATTERIE", "propre", true));
        remplacer(parc, fiche + "/intervalles", propres).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kilometres").value(400)).andExpect(jsonPath("$[0].mois").isEmpty())
                .andExpect(jsonPath("$[1].propre").value(false)).andExpect(jsonPath("$[1].kilometres").value(20_000));
        assertThat(etat("VIDANGE_INITIALE")).containsExactly("PROCHE");
        assertThat(etat("BATTERIE")).isEmpty();
        remplacer(directeurDj, fiche + "/intervalles", propres).andExpect(status().isForbidden());
        refuse(remplacer(parc, fiche + "/intervalles", propres.subList(0, 2)), "CHAMP_OBLIGATOIRE");

        remplacer(parc, fiche + "/intervalles", List.of(Map.of("operation", "VIDANGE"), Map.of("operation", "FREINS"),
                Map.of("operation", "PNEUS"), Map.of("operation", "BATTERIE"))).andExpect(status().isOk());
        assertThat(etat("VIDANGE_INITIALE")).containsExactly("A_VENIR");
    }

    @Test
    void unProblemeSignaleMetLeVehiculeDansLaListeAEntretenir() throws Exception {
        Utilisateur chauffeur = agent("ch", logistique);
        Map<String, Object> s = Map.of("type", "VOYANT", "description", "Voyant d'huile");
        envoyer(chauffeur, fiche + "/signalements", s).andExpect(status().isNotFound());
        envoyer(parc, fiche + "/affectation", Map.of("type", "AGENT", "agentId", dossierDe(chauffeur))).andExpect(status().isOk());
        long id = id(envoyer(chauffeur, fiche + "/signalements", s).andExpect(status().isCreated()), "$.id");
        assertThat(notifications(parc, "PROBLEME_VEHICULE")).isEqualTo(1);
        assertThat(etat("SIGNALEMENT")).containsExactly("DEPASSEE");
        String jour = aujourdhui().toString();
        mvc.perform(get("/api/vehicules/rapport?du=" + jour + "&au=" + jour).with(en(directeurDa)))
                .andExpect(jsonPath("$.services[?(@.vehiculeId == " + v + ")].etat").value("SIGNALE"));

        envoyer(chauffeur, "/api/vehicules/signalements/" + id + "/traitement", Map.of("suite", "Ok")).andExpect(status().isForbidden());
        refuse(envoyer(parc, "/api/vehicules/signalements/" + id + "/traitement", Map.of()), "CHAMP_OBLIGATOIRE");
        envoyer(parc, "/api/vehicules/signalements/" + id + "/traitement", Map.of("suite", "Huile ajoutée")).andExpect(status().isOk());
        assertThat(notifications(chauffeur, "SIGNALEMENT_TRAITE")).isEqualTo(1);
        assertThat(etat("SIGNALEMENT")).isEmpty();
        refuse(envoyer(parc, "/api/vehicules/signalements/" + id + "/traitement", Map.of("suite", "Encore")), "DEJA_TRAITE");
    }

    @Test
    void leSecretariatSignalePourLesVehiculesDeSonEntite() throws Exception {
        Utilisateur secretaire = avecRole("sec", "SECRETAIRE", autreDirection);
        Map<String, Object> s = Map.of("type", "FUITE", "description", "Fuite sous le moteur");
        envoyer(secretaire, fiche + "/signalements", s).andExpect(status().isNotFound());
        envoyer(parc, fiche + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId())).andExpect(status().isOk());
        envoyer(secretaire, fiche + "/signalements", s).andExpect(status().isCreated());
    }

    @Test
    void uneConsommationAnormaleEstSignaleeUneFoisLesPleinsSuffisants() throws Exception {
        int km = 10_000;
        for (int i = 0; i < 5; i++) {
            plein(km += 200, 10);
        }
        plein(km += 200, 10);
        assertThat(notifications(parc, "CONSOMMATION_ANORMALE")).isZero();
        // 20 km par gallon d'habitude ; les trois derniers pleins tombent à 600 km pour 50 gallons.
        plein(km + 200, 30);
        assertThat(notifications(parc, "CONSOMMATION_ANORMALE")).isEqualTo(1);
        String jour = aujourdhui().toString();
        mvc.perform(get("/api/vehicules/rapport?du=" + jour + "&au=" + jour).with(en(parc)))
                .andExpect(jsonPath("$.parVehicule[?(@.id == " + v + ")].consommation.habituelle").value(20.0))
                .andExpect(jsonPath("$.parVehicule[?(@.id == " + v + ")].consommation.recente").value(12.0))
                .andExpect(jsonPath("$.parVehicule[?(@.id == " + v + ")].consommation.anormale").value(true));
    }

    private void plein(int km, int gallons) throws Exception {
        envoyer(parc, "/api/vehicules/bons", new HashMap<>(Map.of("vehiculeId", v, "date", aujourdhui().toString(), "carburant", "DIESEL",
                "coupures", Map.of("1000", 1), "kilometrage", km, "gallons", gallons))).andExpect(status().isCreated());
    }

    private List<String> etat(String nature) throws Exception {
        String r = mvc.perform(get(fiche).with(en(parc))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(r, "$.echeances[?(@.nature == '" + nature + "')].etat");
    }
}
