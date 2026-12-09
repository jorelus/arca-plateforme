package ht.arca.plateforme.stock;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Magasins : rattachés au service qui les gère, dans le périmètre du gestionnaire. */
class MagasinsTest extends TestStockBase {

    Utilisateur gestionnaire;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
    }

    @Test
    void leGestionnaireOuvreLeMagasinDeSonService() throws Exception {
        String code = "MC-" + System.nanoTime() % 100000;
        envoyer(gestionnaire, "/api/stock/magasins", Map.of("code", code, "libelle", "Magasin central",
                "directionId", logistique.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.directionId").value(logistique.getId()));
    }

    @Test
    void ilNePeutPasRattacherUnMagasinAUnServiceHorsDeSonPerimetre() throws Exception {
        envoyer(gestionnaire, "/api/stock/magasins", Map.of("code", "MX-" + System.nanoTime() % 100000,
                "libelle", "Magasin", "directionId", autreDirection.getId()))
                .andExpect(status().isForbidden());
    }
}
