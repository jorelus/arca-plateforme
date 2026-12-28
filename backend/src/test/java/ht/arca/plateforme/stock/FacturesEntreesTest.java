package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Facture de chaque livraison (Orelus, 28 déc. 2026) : jointe, consultée, retirée, jamais détruite. */
class FacturesEntreesTest extends TestStockBase {

    static final byte[] PDF = "%PDF-1.4 facture".getBytes();

    @Autowired StockageFichiers stockage;

    Utilisateur gestionnaire;
    Magasin magasin;
    long livraison;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        magasin = magasin(logistique);
        Article a = article(0);
        entrer(gestionnaire, magasin, a, 4);
        entrer(gestionnaire, magasin, a, 6);
        livraison = jdbc.sql("SELECT min(id) FROM stock.entree WHERE magasin_id = ?").param(magasin.getId())
                .query(Long.class).single();
    }

    @Test
    void laFactureSeJointEtLaLivraisonQuitteLaListeDesManquantes() throws Exception {
        manquantes(2);
        long id = jointe(gestionnaire);
        manquantes(1);
        mvc.perform(get(livraisons()).with(en(gestionnaire))).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.elements[?(@.id == " + livraison + ")].factures").value(1));
        mvc.perform(get(factures()).with(en(gestionnaire))).andExpect(jsonPath("$[0].nom").value("facture 118.pdf"));
        mvc.perform(get(factures() + "/" + id).with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf")).andExpect(content().bytes(PDF));
    }

    @Test
    void uneFactureRetireeResteEnBaseEtSurLeVolume() throws Exception {
        long id = jointe(gestionnaire);
        mvc.perform(delete(factures() + "/" + id).with(en(gestionnaire)).with(csrf())).andExpect(status().isNoContent());
        manquantes(2);
        mvc.perform(get(factures() + "/" + id).with(en(gestionnaire))).andExpect(status().isNotFound());
        String chemin = jdbc.sql("SELECT chemin FROM stock.facture_entree WHERE id = ? AND retiree_le IS NOT NULL").param(id)
                .query(String.class).single();
        assertThat(stockage.lire(chemin).contentLength()).isEqualTo(PDF.length);
        assertThat(compterAudit(gestionnaire.getIdentifiant(), "MODIFICATION", "SUCCES")).isEqualTo(2);
    }

    @Test
    void seulLeGestionnaireDuMagasinJointEtLAuditeurConsulte() throws Exception {
        long id = jointe(gestionnaire);
        Utilisateur auditeur = creerUtilisateur(identifiantUnique("audit"), "MotDePasse-2026", false);
        attribuer(auditeur, "AUDITEUR_INTERNE", null, LocalDate.now().minusDays(1), null);
        mvc.perform(get(factures() + "/" + id).with(en(auditeur))).andExpect(status().isOk());
        joindre(auditeur, "application/pdf", PDF).andExpect(status().isForbidden());
        Utilisateur ailleurs = avecRole("gest2", "GESTIONNAIRE_STOCK", autreDirection);
        mvc.perform(get(factures()).with(en(ailleurs))).andExpect(status().isNotFound());
        joindre(ailleurs, "application/pdf", PDF).andExpect(status().isNotFound());
        mvc.perform(delete(factures() + "/" + id).with(en(ailleurs)).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void unFormatInconnuOuUnFichierVideEstRefuse() throws Exception {
        joindre(gestionnaire, "text/html", "<script>".getBytes()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TYPE_REFUSE"));
        joindre(gestionnaire, "application/pdf", new byte[0]).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("FICHIER_VIDE"));
        manquantes(2);
    }

    @Test
    void uneFactureNeSeRetireQueLeJourDeSonAjout() throws Exception {
        long id = jointe(gestionnaire);
        mvc.perform(get(factures()).with(en(gestionnaire))).andExpect(jsonPath("$[0].retirable").value(true));
        jdbc.sql("UPDATE stock.facture_entree SET cree_le = cree_le - interval '2 days' WHERE id = ?").param(id).update();
        mvc.perform(get(factures()).with(en(gestionnaire))).andExpect(jsonPath("$[0].retirable").value(false));
        mvc.perform(delete(factures() + "/" + id).with(en(gestionnaire)).with(csrf())).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("FACTURE_CONSERVEE"));
    }

    private String livraisons() {
        return "/api/stock/magasins/" + magasin.getId() + "/entrees";
    }

    private String factures() {
        return "/api/stock/entrees/" + livraison + "/factures";
    }

    private void manquantes(int nombre) throws Exception {
        mvc.perform(get(livraisons()).param("sansFacture", "true").with(en(gestionnaire)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(nombre));
    }

    private ResultActions joindre(Utilisateur u, String type, byte[] contenu) throws Exception {
        return mvc.perform(multipart(factures()).file(new MockMultipartFile("fichier", "facture 118.pdf", type, contenu))
                .with(en(u)).with(csrf()));
    }

    private long jointe(Utilisateur u) throws Exception {
        return ((Number) JsonPath.read(joindre(u, "application/pdf", PDF).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
