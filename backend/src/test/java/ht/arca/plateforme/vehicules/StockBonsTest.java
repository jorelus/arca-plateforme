package ht.arca.plateforme.vehicules;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Stock de bons numérotés : achat, remise, don au chauffeur, retour, perte et contrôle du coffre. */
class StockBonsTest extends TestVehiculesBase {

    static final String STOCK = "/api/vehicules/stock-bons";

    /** La base de test est gardée : sans cela les autres tests manqueraient de bons. */
    @BeforeEach
    @AfterEach
    void viderLeStock() {
        jdbc.sql("DELETE FROM vehicules.lot_bons").update();
    }

    @BeforeEach
    void preparer() {
        organigrammeVehicules();
    }

    @Test
    void chaqueBonEstSuiviDuStockJusquAuChauffeur() throws Exception {
        String mois = aujourdhui().toString().substring(0, 7);
        Utilisateur secretaire = avecRole("sec", "SECRETAIRE", autreDirection);
        long v = creerVehicule(10_000);
        envoyer(parc, "/api/vehicules/parc/" + v + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId()));

        // Avant le premier achat enregistré, une valeur n'est pas suivie.
        Map<String, Object> d = new HashMap<>(Map.of("mois", mois, "directionId", autreDirection.getId(), "coupures", Map.of("500", 1),
                "dateRemise", aujourdhui().toString()));
        long dot = id(envoyer(parc, "/api/vehicules/dotations", d).andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeros").isEmpty()), "$.id");

        long lot = id(acheter(500, "A098", "A105").andExpect(status().isCreated()), "$.id");
        refuse(acheter(500, "A105", "A110"), "NUMERO_DEJA_ENREGISTRE");
        refuse(acheter(500, "A200", "B210"), "NUMEROS_INVALIDES");
        refuse(acheter(500, "A210", "A200"), "NUMEROS_INVALIDES");
        acheter(1000, "A098", "A099").andExpect(status().isCreated());

        // La dotation passe de 1 à 5 : quatre bons sortent du stock, les plus anciens.
        d.put("coupures", Map.of("500", 5));
        d.put("version", 0);
        remplacer(parc, "/api/vehicules/dotations/" + dot, d).andExpect(status().isOk())
                .andExpect(jsonPath("$.numeros[0].premier").value("A098")).andExpect(jsonPath("$.numeros[0].dernier").value("A101"));
        total(500, "auStock", 4);
        total(500, "remis", 4);
        refuse(supprimer(parc, STOCK + "/achats/" + lot), "LOT_UTILISE");

        // Le secrétariat donne deux bons choisis ; un bon resté au stock n'est pas à lui.
        Map<String, Object> b = new HashMap<>(Map.of("vehiculeId", v, "directionId", autreDirection.getId(), "date", aujourdhui().toString(),
                "carburant", "DIESEL", "coupures", Map.of("500", 2), "retirePar", "Jean", "numeros", Map.of("500", "A098, A103")));
        refuse(envoyer(secretaire, "/api/vehicules/bons", b), "NUMERO_INDISPONIBLE");
        b.put("numeros", Map.of("500", "A098"));
        refuse(envoyer(secretaire, "/api/vehicules/bons", b), "NUMEROS_INVALIDES");
        b.put("numeros", Map.of("500", "A099 à A100"));
        long bon = id(envoyer(secretaire, "/api/vehicules/bons", b).andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeros[0].premier").value("A099")).andExpect(jsonPath("$.numeros[0].nombre").value(2)), "$.id");
        ou("a100", 500).andExpect(jsonPath("$[0].etat").value("DONNE"));

        // Un bon perdu ne reste plus à l'entité : 5 reçus, 2 donnés, 1 perdu.
        long perdu = idDe("A101", 500);
        refuse(envoyer(parc, STOCK + "/numeros/" + perdu + "/perte", Map.of()), "CHAMP_OBLIGATOIRE");
        envoyer(secretaire, STOCK + "/numeros/" + perdu + "/perte", Map.of("motif", "x")).andExpect(status().isForbidden());
        envoyer(parc, STOCK + "/numeros/" + perdu + "/perte", Map.of("motif", "Tombé dans la rue")).andExpect(status().isOk())
                .andExpect(jsonPath("$.etat").value("PERDU"));
        solde(secretaire, 2);
        refuse(envoyer(parc, STOCK + "/numeros/" + perdu + "/perte", Map.of("motif", "x")), "BON_DEJA_PERDU");
        envoyer(parc, STOCK + "/numeros/" + perdu + "/retrouve", Map.of()).andExpect(status().isOk()).andExpect(jsonPath("$.etat").value("REMIS"));
        solde(secretaire, 3);

        // Une dotation dont des bons sont donnés ne se reprend pas ; après annulation, si.
        d.put("coupures", Map.of("500", 1));
        d.put("version", 1);
        refuse(remplacer(parc, "/api/vehicules/dotations/" + dot, d), "BONS_DEJA_DONNES");
        envoyer(secretaire, "/api/vehicules/bons/" + bon + "/annulation", Map.of("texte", "Erreur")).andExpect(status().isOk())
                .andExpect(jsonPath("$.numeros").isEmpty());
        solde(secretaire, 5);
        supprimer(parc, "/api/vehicules/dotations/" + dot).andExpect(status().isNoContent());
        total(500, "auStock", 8);
        supprimer(parc, STOCK + "/achats/" + lot).andExpect(status().isNoContent());
    }

    @Test
    void laLogistiqueNeRemetPasPlusQueLeStockEtCompteSonCoffre() throws Exception {
        long v = creerVehicule(10_000);
        acheter(2500, "0098", "0102").andExpect(status().isCreated());
        Map<String, Object> b = new HashMap<>(Map.of("vehiculeId", v, "date", aujourdhui().toString(), "carburant", "DIESEL",
                "coupures", Map.of("2500", 6)));
        refuse(envoyer(parc, "/api/vehicules/bons", b), "STOCK_INSUFFISANT");
        b.put("coupures", Map.of("2500", 1));
        envoyer(parc, "/api/vehicules/bons", b).andExpect(status().isCreated()).andExpect(jsonPath("$.numeros[0].premier").value("0098"));

        // Le coffre contient encore 0098, déjà donné, et plus 0101.
        envoyer(parc, STOCK + "/controle", Map.of("valeur", 2500, "numeros", "0098-0100, 0102, 0500")).andExpect(status().isOk())
                .andExpect(jsonPath("$.presents").value(3))
                .andExpect(jsonPath("$.manquants.length()").value(1)).andExpect(jsonPath("$.manquants[0].numero").value("0101"))
                .andExpect(jsonPath("$.inattendus[0].numero").value("0098")).andExpect(jsonPath("$.inconnus[0]").value("0500"));
        long perdu = idDe("101", 2500);
        envoyer(parc, STOCK + "/numeros/" + perdu + "/perte", Map.of("motif", "Absent du coffre")).andExpect(status().isOk());
        total(2500, "auStock", 3);
        total(2500, "perdus", 1);
        mvc.perform(get(STOCK).with(en(parc))).andExpect(jsonPath("$.auStock[0].dernier").value("0100"))
                .andExpect(jsonPath("$.auStock[1].premier").value("0102"))
                .andExpect(jsonPath("$.lots[0].auStock").value(3));
    }

    private ResultActions acheter(int valeur, String premier, String dernier) throws Exception {
        return envoyer(parc, STOCK + "/achats", Map.of("valeur", valeur, "premier", premier, "dernier", dernier,
                "dateAchat", aujourdhui().toString()));
    }

    private void total(int valeur, String champ, int attendu) throws Exception {
        mvc.perform(get(STOCK).with(en(parc))).andExpect(jsonPath("$.totaux[?(@.valeur == " + valeur + ")]." + champ).value(attendu));
    }

    private void solde(Utilisateur u, int attendu) throws Exception {
        mvc.perform(get("/api/vehicules/mes-bons").with(en(u))).andExpect(jsonPath("$.entites[0].solde['500']").value(attendu));
    }

    private ResultActions ou(String numero, int valeur) throws Exception {
        return mvc.perform(get(STOCK + "/numeros?q=" + numero).with(en(parc))).andExpect(jsonPath("$[?(@.valeur == " + valeur + ")]").isNotEmpty());
    }

    private long idDe(String numero, int valeur) throws Exception {
        List<Number> ids = JsonPath.read(ou(numero, valeur).andReturn().getResponse().getContentAsString(), "$[?(@.valeur == " + valeur + ")].id");
        return ids.getFirst().longValue();
    }
}
