package ht.arca.plateforme.stock;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** D-30 : un seul magasin actif en V1. */
@TestPropertySource(properties = "arca.stock.plusieurs-magasins=false")
class UnSeulMagasinTest extends TestStockBase {

    @Test
    void unSecondMagasinActifEstRefuse() throws Exception {
        organigramme();
        Utilisateur gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        magasin(logistique);  // déjà un magasin actif
        envoyer(gestionnaire, "/api/stock/magasins", Map.of("code", "M2-" + System.nanoTime() % 100000,
                "libelle", "Second magasin", "directionId", logistique.getId()))
                .andExpect(jsonPath("$.code").value("UN_SEUL_MAGASIN"));
    }
}
