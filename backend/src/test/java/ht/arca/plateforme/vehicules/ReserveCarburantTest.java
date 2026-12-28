package ht.arca.plateforme.vehicules;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Réserve de carburant : achats en gros, sorties au prix moyen, contrôle, et une dépense comptée une seule fois. */
class ReserveCarburantTest extends TestVehiculesBase {

    static final String RESERVE = "/api/vehicules/reserve";
    static final String BONS = "/api/vehicules/bons";

    String jour;
    long v;
    long generatrice;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        // La base de test est gardée : chaque test part d'une réserve vide.
        jdbc.sql("DELETE FROM vehicules.mouvement_reserve").update();
        jdbc.sql("UPDATE vehicules.bon_carburant SET statut = 'ANNULE', motif_annulation = 'Test' WHERE de_reserve").update();
        jour = aujourdhui().toString();
        v = creerVehicule(10_000);
        generatrice = creerBien(patrimoine, "GEN");
    }

    @Test
    void lesSortiesPrennentLeurPartDuPrixEtLaReserveNeDevientPasNegative() throws Exception {
        acheter(100, 60_000).andExpect(status().isCreated());
        acheter(100, 80_000).andExpect(status().isCreated());
        reste(200, 140_000);
        // Prix moyen : 700 gourdes le gallon.
        refuse(envoyer(parc, BONS, sortie(10, null)), "CHAMP_OBLIGATOIRE");
        String bon = BONS + "/" + id(envoyer(parc, BONS, sortie(10, 10_200)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.montant").value(7_000.0)).andExpect(jsonPath("$.deReserve").value(true)), "$.id");
        envoyer(parc, BONS, Map.of("bienId", generatrice, "date", jour, "carburant", "DIESEL", "gallons", 50, "deReserve", true))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.montant").value(35_000.0));
        reste(140, 98_000);
        refuse(envoyer(parc, BONS, sortie(140.5, 10_300)), "RESERVE_INSUFFISANTE");

        // Corriger les gallons corrige le prix ; annuler rend le carburant.
        Map<String, Object> s = sortie(20, 10_200);
        s.put("version", 0);
        remplacer(parc, bon, s).andExpect(status().isOk()).andExpect(jsonPath("$.montant").value(14_000.0));
        reste(130, 91_000);
        envoyer(parc, bon + "/annulation", Map.of("texte", "Erreur")).andExpect(status().isOk());
        reste(150, 105_000);
    }

    @Test
    void leControleGardeLEcartSansChangerLePrixDuGallon() throws Exception {
        acheter(100, 70_000).andExpect(status().isCreated());
        envoyer(parc, RESERVE + "/controles", Map.of("date", jour, "carburant", "DIESEL", "gallons", 90)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.gallons").value(-10)).andExpect(jsonPath("$.mesure").value(90));
        reste(90, 63_000);
        envoyer(parc, BONS, sortie(90, 10_100)).andExpect(status().isCreated()).andExpect(jsonPath("$.montant").value(63_000.0));
        reste(0, 0);
    }

    @Test
    void unAchatASaFactureEtNeSeSupprimePlusUneFoisSorti() throws Exception {
        long achat = id(acheter(100, 70_000).andExpect(status().isCreated()), "$.id");
        String ligne = "$[?(@.nature == 'RESERVE' && @.objetId == " + achat + ")]";
        String factures = "/api/vehicules/factures?du=" + jour + "&au=" + jour;
        long bon = id(envoyer(parc, BONS, sortie(60, 10_100)).andExpect(status().isCreated()), "$.id");
        lire(factures).andExpect(jsonPath(ligne + ".montant").value(70_000.0)).andExpect(jsonPath(ligne + ".numero").value("F-7"))
                .andExpect(jsonPath("$[?(@.nature == 'PLEIN' && @.objetId == " + bon + ")]").isEmpty());
        lire("/api/vehicules/rapport?du=" + jour + "&au=" + jour)
                .andExpect(jsonPath("$.parVehicule[?(@.id == " + v + ")].carburant.montant").value(42_000.0))
                .andExpect(jsonPath("$.parEntite[?(@.libelle == 'Pris dans la réserve')].donnes.montant").value(42_000.0));

        refuse(supprimer(parc, RESERVE + "/achats/" + achat), "RESERVE_INSUFFISANTE");
        refuse(remplacer(parc, RESERVE + "/achats/" + achat, achat(50, 70_000)), "RESERVE_INSUFFISANTE");
        envoyer(parc, BONS + "/" + bon + "/annulation", Map.of("texte", "Erreur")).andExpect(status().isOk());
        supprimer(parc, RESERVE + "/achats/" + achat).andExpect(status().isNoContent());
        reste(0, 0);
    }

    @Test
    void laLogistiqueSeuleTientLaReserve() throws Exception {
        envoyer(directeurDa, RESERVE + "/achats", achat(10, 7_000)).andExpect(status().isForbidden());
        mvc.perform(get(RESERVE + "?du=" + jour + "&au=" + jour).with(en(directeurDa))).andExpect(status().isOk());
        mvc.perform(get(RESERVE + "?du=" + jour + "&au=" + jour).with(en(directeurDj))).andExpect(status().isForbidden());
        Map<String, Object> s = sortie(1, 10_100);
        s.put("directionId", autreDirection.getId());
        refuse(envoyer(parc, BONS, s), "SORTIE_INVALIDE");
    }

    private ResultActions acheter(int gallons, int montant) throws Exception {
        return envoyer(parc, RESERVE + "/achats", achat(gallons, montant));
    }

    private Map<String, Object> achat(int gallons, int montant) {
        return new HashMap<>(Map.of("date", jour, "carburant", "DIESEL", "gallons", gallons, "montant", montant, "fournisseur", "Total",
                "facture", "F-7", "version", 0));
    }

    private Map<String, Object> sortie(double gallons, Integer kilometrage) {
        Map<String, Object> s = new HashMap<>(Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "gallons", gallons, "deReserve", true));
        s.put("kilometrage", kilometrage);
        return s;
    }

    private void reste(double gallons, double montant) throws Exception {
        lire(RESERVE + "?du=" + jour + "&au=" + jour)
                .andExpect(jsonPath("$.restes[?(@.carburant == 'DIESEL' && @.gallons == " + gallons + " && @.montant == " + montant + ")]").isNotEmpty());
    }

    private ResultActions lire(String url) throws Exception {
        return mvc.perform(get(url).with(en(parc))).andExpect(status().isOk());
    }
}
