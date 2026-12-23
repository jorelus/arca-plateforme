package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Fiches de carburant par direction et service (D-33) ; bons des génératrices, en gallons et en gourdes. */
class CarburantTest extends TestVehiculesBase {

    long generatrice;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        generatrice = creerBien(patrimoine, "GEN");
    }

    @Test
    void lesFichesSontDoteesPuisReconduitesLeMoisSuivant() throws Exception {
        String avant = aujourdhui().minusMonths(1).toString().substring(0, 7);
        String mois = aujourdhui().toString().substring(0, 7);
        Map<String, Object> s = new HashMap<>(Map.of("mois", avant, "directionId", da.getId(), "nombreFiches", 12));
        envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated());
        refuse(envoyer(parc, "/api/vehicules/dotations", s), "DEJA_DOTEE");
        s.put("directionId", comptabilite.getId());
        s.put("nombreFiches", 4);
        envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated());
        s.put("mois", mois);
        s.put("nombreFiches", 6);
        long c = id(envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated()), "$.id");

        envoyer(parc, "/api/vehicules/dotations/reconduction", Map.of("mois", mois)).andExpect(status().isOk());
        mvc.perform(get("/api/vehicules/dotations?mois=" + mois).with(en(directeurDa)))
                .andExpect(jsonPath("$[?(@.directionId == " + da.getId() + ")].nombreFiches").value(12))
                .andExpect(jsonPath("$[?(@.directionId == " + comptabilite.getId() + ")].nombreFiches").value(6));
        s.put("nombreFiches", 8);
        s.put("recuPar", "Jean Paul");
        remplacer(parc, "/api/vehicules/dotations/" + c, s).andExpect(jsonPath("$.nombreFiches").value(8));
        supprimer(parc, "/api/vehicules/dotations/" + c).andExpect(status().isNoContent());
        refuse(envoyer(parc, "/api/vehicules/dotations", Map.of("mois", "décembre", "directionId", da.getId(), "nombreFiches", 1)),
                "MOIS_INVALIDE");
    }

    @Test
    void leBonDUneGeneratricePorteLesGallonsEtLeMontant() throws Exception {
        Map<String, Object> s = saisieBon();
        String r = envoyer(parc, "/api/vehicules/bons", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.gallons").value(25.5)).andExpect(jsonPath("$.montant").value(17212.5))
                .andReturn().getResponse().getContentAsString();
        String numero = JsonPath.read(r, "$.numero");
        assertThat(numero).matches("BC-" + aujourdhui().getYear() + "-\\d{4}");
        int id = JsonPath.read(r, "$.id");
        for (String champ : new String[] {"gallons", "montant"}) {
            Map<String, Object> sans = saisieBon();
            sans.remove(champ);
            refuse(envoyer(parc, "/api/vehicules/bons", sans), "CHAMP_OBLIGATOIRE");
            sans.put(champ, 0);
            refuse(envoyer(parc, "/api/vehicules/bons", sans), "MONTANT_INVALIDE");
        }
        s.put("gallons", 30);
        remplacer(parc, "/api/vehicules/bons/" + id, s).andExpect(jsonPath("$.gallons").value(30));

        String mois = aujourdhui().toString().substring(0, 7);
        double avant = gallonsDuMois(mois);
        refuse(envoyer(parc, "/api/vehicules/bons/" + id + "/annulation", Map.of()), "CHAMP_OBLIGATOIRE");
        envoyer(parc, "/api/vehicules/bons/" + id + "/annulation", Map.of("texte", "Erreur de saisie"))
                .andExpect(jsonPath("$.annule").value(true));
        assertThat(avant - gallonsDuMois(mois)).isEqualTo(30);
        refuse(remplacer(parc, "/api/vehicules/bons/" + id, s), "BON_ANNULE");
        LocalDate jour = aujourdhui();
        mvc.perform(get("/api/vehicules/bons?du=" + jour + "&au=" + jour + "&bienId=" + generatrice).with(en(directeurDa)))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].numero").value(numero));
    }

    @Test
    void seuleUneGeneratriceEnServiceDuPatrimoineRecoitUnBon() throws Exception {
        Map<String, Object> s = saisieBon();
        s.put("bienId", creerBien(patrimoine, "MOB"));
        refuse(envoyer(parc, "/api/vehicules/bons", s), "GENERATRICE_INCONNUE");
        envoyer(patrimoine, "/api/patrimoine/biens/" + generatrice + "/reforme", Map.of("decision", "Note 1")).andExpect(status().isOk());
        refuse(envoyer(parc, "/api/vehicules/bons", saisieBon()), "GENERATRICE_INCONNUE");
        mvc.perform(get("/api/vehicules/generatrices").with(en(parc)))
                .andExpect(jsonPath("$[?(@.id == " + generatrice + ")].reformee").value(true));
    }

    @Test
    void leBonDUnVehiculeFaitAvancerSonCompteur() throws Exception {
        long v = creerVehicule(10_000);
        String url = "/api/vehicules/parc/" + v;
        Map<String, Object> s = saisieBon();
        s.keySet().removeAll(java.util.List.of("bienId", "gallons", "montant"));
        refuse(envoyer(parc, "/api/vehicules/bons", s), "CHAMP_OBLIGATOIRE");
        s.put("vehiculeId", v);
        s.put("kilometrage", 10_350);
        refuse(envoyer(parc, "/api/vehicules/bons", s), "CHAMP_OBLIGATOIRE");
        s.put("coupures", Map.of("300", 1));
        refuse(envoyer(parc, "/api/vehicules/bons", s), "VALEUR_DE_BON");
        s.put("coupures", Map.of("5000", 3, "250", 2, "1000", 0));
        s.put("kilometrage", 9_000);
        refuse(envoyer(parc, "/api/vehicules/bons", s), "COMPTEUR_RECULE");
        s.put("kilometrage", 10_350);
        s.put("carburant", "GAZOLINE");
        refuse(envoyer(parc, "/api/vehicules/bons", s), "CARBURANT_INVALIDE");
        s.put("carburant", "DIESEL");
        double avant = montantVehicules(aujourdhui().toString().substring(0, 7));
        long b = id(envoyer(parc, "/api/vehicules/bons", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehiculeId").value(v)).andExpect(jsonPath("$.kilometrage").value(10_350))
                .andExpect(jsonPath("$.montant").value(15_500)).andExpect(jsonPath("$.coupures['5000']").value(3))
                .andExpect(jsonPath("$.coupures.length()").value(2)), "$.id");
        mvc.perform(get(url).with(en(directeurDa))).andExpect(jsonPath("$.kilometrage").value(10_350))
                .andExpect(jsonPath("$.releves[0].origine").value("CARBURANT"));

        String mois = aujourdhui().toString().substring(0, 7);
        assertThat(montantVehicules(mois) - avant).isEqualTo(15_500);

        // Un bon de la veille, saisi en retard, ne touche pas au compteur.
        s.put("date", aujourdhui().minusDays(1).toString());
        s.put("kilometrage", 10_100);
        envoyer(parc, "/api/vehicules/bons", s).andExpect(status().isCreated());
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.kilometrage").value(10_350));

        s.put("date", aujourdhui().toString());
        s.put("coupures", Map.of("10000", 1, "2500", 2));
        s.put("gallons", 20);
        refuse(remplacer(parc, "/api/vehicules/bons/" + b, s), "BON_FIGE");
        s.put("kilometrage", 10_350);
        remplacer(parc, "/api/vehicules/bons/" + b, s).andExpect(jsonPath("$.montant").value(15_000));
        mvc.perform(get("/api/vehicules/bons?du=" + aujourdhui().minusDays(1) + "&au=" + aujourdhui() + "&vehiculeId=" + v).with(en(directeurDa)))
                .andExpect(jsonPath("$.length()").value(2));
        s.put("bienId", generatrice);
        refuse(envoyer(parc, "/api/vehicules/bons", s), "CHAMP_OBLIGATOIRE");
        envoyer(parc, url + "/reforme", Map.of("date", aujourdhui().toString(), "decision", "Note 2")).andExpect(status().isOk());
        s.remove("bienId");
        refuse(envoyer(parc, "/api/vehicules/bons", s), "VEHICULE_REFORME");
    }

    private double montantVehicules(String mois) throws Exception {
        return duMois(mois, "carburantVehicules", "montant");
    }

    private double gallonsDuMois(String mois) throws Exception {
        return duMois(mois, "generatrices", "gallons");
    }

    private double duMois(String mois, String liste, String champ) throws Exception {
        String r = mvc.perform(get("/api/vehicules/tableau-de-bord").with(en(directeurDa))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((java.util.List<Number>) JsonPath.read(r, "$." + liste + "[?(@.mois == '" + mois + "')]." + champ)).getFirst().doubleValue();
    }

    private Map<String, Object> saisieBon() {
        return new HashMap<>(Map.of("bienId", generatrice, "date", aujourdhui().toString(), "carburant", "DIESEL",
                "gallons", 25.5, "montant", 17212.5, "station", "Station de Delmas"));
    }
}
