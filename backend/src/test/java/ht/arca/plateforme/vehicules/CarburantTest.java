package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Dotations en bons (D-33), bons donnés par le secrétariat, bons des véhicules et des génératrices. */
class CarburantTest extends TestVehiculesBase {

    long generatrice;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        generatrice = creerBien(patrimoine, "GEN");
    }

    @Test
    void lesBonsSontDotesPuisReconduitsLeMoisSuivant() throws Exception {
        String avant = aujourdhui().minusMonths(1).toString().substring(0, 7);
        String mois = aujourdhui().toString().substring(0, 7);
        String membre = "Membre " + da.getId();
        long dossier = dossierDe(directeurDj);
        Map<String, Object> s = dotation(avant, Map.of("500", 4, "1000", 2));
        refuse(envoyer(parc, "/api/vehicules/dotations", s), "CHAMP_OBLIGATOIRE");
        s.put("directionId", da.getId());
        envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated()).andExpect(jsonPath("$.nombreBons").value(6));
        refuse(envoyer(parc, "/api/vehicules/dotations", s), "DEJA_DOTEE");
        s.put("agentId", dossier);
        refuse(envoyer(parc, "/api/vehicules/dotations", s), "CHAMP_OBLIGATOIRE");
        s.remove("directionId");
        envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated()).andExpect(jsonPath("$.solde").isEmpty());
        s.remove("agentId");
        s.put("membreConseil", membre);
        envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated()).andExpect(jsonPath("$.beneficiaire").value(membre));
        s.put("membreConseil", membre.toUpperCase());
        refuse(envoyer(parc, "/api/vehicules/dotations", s), "DEJA_DOTEE");

        s.remove("membreConseil");
        s.put("directionId", comptabilite.getId());
        envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated());
        s.put("mois", mois);
        s.put("coupures", Map.of("2500", 1));
        long c = id(envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated()), "$.id");

        envoyer(parc, "/api/vehicules/dotations/reconduction", Map.of("mois", mois)).andExpect(status().isOk());
        mvc.perform(get("/api/vehicules/dotations?mois=" + mois).with(en(directeurDa)))
                .andExpect(jsonPath("$[?(@.directionId == " + da.getId() + ")].coupures['500']").value(4))
                .andExpect(jsonPath("$[?(@.agentId == " + dossier + ")].nombreBons").value(6))
                .andExpect(jsonPath("$[?(@.membreConseil == '" + membre + "')].nombreBons").value(6))
                .andExpect(jsonPath("$[?(@.directionId == " + comptabilite.getId() + ")].coupures['2500']").value(1));
        s.put("coupures", Map.of("2500", 3));
        remplacer(parc, "/api/vehicules/dotations/" + c, s).andExpect(jsonPath("$.nombreBons").value(3));
        supprimer(parc, "/api/vehicules/dotations/" + c).andExpect(status().isNoContent());
        s.put("mois", "décembre");
        refuse(envoyer(parc, "/api/vehicules/dotations", s), "MOIS_INVALIDE");
    }

    @Test
    void leSecretariatDonneAuChauffeurDesBonsDeSonEntite() throws Exception {
        String mois = aujourdhui().toString().substring(0, 7);
        Utilisateur secretaire = avecRole("sec", "SECRETAIRE", autreDirection);
        long v = creerVehicule(10_000);
        Map<String, Object> d = dotation(mois, Map.of("500", 4, "1000", 2));
        d.put("directionId", autreDirection.getId());
        long dot = id(envoyer(parc, "/api/vehicules/dotations", d).andExpect(status().isCreated()), "$.id");
        Map<String, Object> s = new HashMap<>(Map.of("vehiculeId", v, "directionId", autreDirection.getId(), "date",
                aujourdhui().toString(), "carburant", "DIESEL", "coupures", Map.of("500", 3), "kilometrage", 10_200, "gallons", 2));

        refuse(envoyer(secretaire, "/api/vehicules/bons", s), "VEHICULE_HORS_ENTITE");
        envoyer(parc, "/api/vehicules/parc/" + v + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId()))
                .andExpect(status().is2xxSuccessful());
        refuse(envoyer(secretaire, "/api/vehicules/bons", s), "CHAMP_OBLIGATOIRE");
        s.put("retirePar", "Jean Chauffeur");
        // Les bons préparés mais pas encore remis ne comptent pas.
        refuse(envoyer(secretaire, "/api/vehicules/bons", s), "SOLDE_INSUFFISANT");
        d.put("dateRemise", aujourdhui().toString());
        remplacer(parc, "/api/vehicules/dotations/" + dot, d).andExpect(status().isOk());
        assertThat(notifications(secretaire, "BONS_REMIS")).isEqualTo(1);

        long b = id(envoyer(secretaire, "/api/vehicules/bons", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.directionId").value(autreDirection.getId())), "$.id");
        refuse(envoyer(secretaire, "/api/vehicules/bons", s), "SOLDE_INSUFFISANT");
        mvc.perform(get("/api/vehicules/mes-bons").with(en(secretaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.entites.length()").value(1))
                .andExpect(jsonPath("$.entites[0].solde['500']").value(1)).andExpect(jsonPath("$.entites[0].solde['1000']").value(2))
                .andExpect(jsonPath("$.vehicules[0].kilometrage").value(10_200))
                .andExpect(jsonPath("$.vehicules[0].entites[0]").value(autreDirection.getId()))
                .andExpect(jsonPath("$.recus.length()").value(1)).andExpect(jsonPath("$.donnes[0].retirePar").value("Jean Chauffeur"));

        // La logistique ne peut plus reprendre des bons déjà donnés.
        d.put("coupures", Map.of("500", 2));
        refuse(remplacer(parc, "/api/vehicules/dotations/" + dot, d), "SOLDE_INSUFFISANT");
        refuse(supprimer(parc, "/api/vehicules/dotations/" + dot), "SOLDE_INSUFFISANT");

        s.put("coupures", Map.of("500", 5));
        refuse(remplacer(secretaire, "/api/vehicules/bons/" + b, s), "SOLDE_INSUFFISANT");
        s.put("coupures", Map.of("500", 4));
        remplacer(secretaire, "/api/vehicules/bons/" + b, s).andExpect(jsonPath("$.montant").value(2000));
        envoyer(directeurDa, "/api/vehicules/bons/" + b + "/annulation", Map.of("texte", "Non")).andExpect(status().isForbidden());
        envoyer(secretaire, "/api/vehicules/bons/" + b + "/annulation", Map.of("texte", "Plein reporté")).andExpect(status().isOk());
        mvc.perform(get("/api/vehicules/mes-bons").with(en(secretaire))).andExpect(jsonPath("$.entites[0].solde['500']").value(4));

        // Ni les bons d'une autre entité, ni ceux de la logistique.
        s.put("directionId", da.getId());
        envoyer(secretaire, "/api/vehicules/bons", s).andExpect(status().isForbidden());
        s.remove("directionId");
        envoyer(secretaire, "/api/vehicules/bons", s).andExpect(status().isForbidden());
    }

    @Test
    void unAgentVoitSesBonsPersonnels() throws Exception {
        long dossier = dossierDe(directeurDj);
        Map<String, Object> d = dotation(aujourdhui().toString().substring(0, 7), Map.of("5000", 2));
        d.put("agentId", dossier);
        d.put("dateRemise", aujourdhui().toString());
        envoyer(parc, "/api/vehicules/dotations", d).andExpect(status().isCreated());
        assertThat(notifications(directeurDj, "BONS_REMIS")).isEqualTo(1);
        mvc.perform(get("/api/vehicules/mes-bons").with(en(directeurDj)))
                .andExpect(jsonPath("$.personnels[0].coupures['5000']").value(2)).andExpect(jsonPath("$.entites").isEmpty());
        mvc.perform(get("/api/vehicules/mes-bons").with(en(parc))).andExpect(jsonPath("$.personnels").isEmpty());
    }

    private Map<String, Object> dotation(String mois, Map<String, Integer> coupures) {
        return new HashMap<>(Map.of("mois", mois, "coupures", coupures));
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
        s.put("gallons", 21);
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

    @Test
    void auRetourDuChauffeurLesGallonsEtLeKilometrageSontObligatoires() throws Exception {
        long v = creerVehicule(10_000);
        Map<String, Object> s = saisieBon();
        s.keySet().removeAll(java.util.List.of("bienId", "gallons", "montant"));
        s.putAll(Map.of("vehiculeId", v, "coupures", Map.of("1000", 2)));
        long b = id(envoyer(parc, "/api/vehicules/bons", s).andExpect(status().isCreated()), "$.id");
        refuse(envoyer(parc, "/api/vehicules/bons", s), "RETOUR_A_SAISIR");

        String retour = "/api/vehicules/bons/" + b + "/retour";
        refuse(envoyer(parc, retour, Map.of("gallons", 3)), "CHAMP_OBLIGATOIRE");
        refuse(envoyer(parc, retour, Map.of("kilometrage", 10_100)), "CHAMP_OBLIGATOIRE");
        refuse(envoyer(parc, retour, Map.of("kilometrage", 9_000, "gallons", 3)), "COMPTEUR_RECULE");
        refuse(envoyer(parc, retour, Map.of("kilometrage", 10_100, "gallons", 3, "date", aujourdhui().minusDays(1).toString())), "DATES_INVALIDES");
        envoyer(directeurDa, retour, Map.of("kilometrage", 10_100, "gallons", 3)).andExpect(status().isForbidden());
        envoyer(parc, retour, Map.of("kilometrage", 10_100, "gallons", 3)).andExpect(status().isOk())
                .andExpect(jsonPath("$.gallons").value(3)).andExpect(jsonPath("$.kilometrage").value(10_100));
        mvc.perform(get("/api/vehicules/parc/" + v).with(en(parc))).andExpect(jsonPath("$.kilometrage").value(10_100));
        refuse(envoyer(parc, retour, Map.of("kilometrage", 10_200, "gallons", 3)), "RETOUR_DEJA_SAISI");

        // Une fois connus, les gallons ne s'effacent plus.
        s.put("kilometrage", 10_100);
        refuse(remplacer(parc, "/api/vehicules/bons/" + b, s), "CHAMP_OBLIGATOIRE");
        envoyer(parc, "/api/vehicules/bons", s).andExpect(status().isCreated());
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
