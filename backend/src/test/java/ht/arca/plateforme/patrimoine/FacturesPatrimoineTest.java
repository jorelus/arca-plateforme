package ht.arca.plateforme.patrimoine;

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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Factures des biens, des licences et des réparations (Orelus, 28 déc. 2026). */
class FacturesPatrimoineTest extends TestPatrimoineBase {

    static final byte[] PDF = "%PDF-1.4 facture".getBytes();

    @Autowired StockageFichiers stockage;

    long ordinateur;
    long meuble;
    long licence;
    long reparation;

    @BeforeEach
    void preparer() throws Exception {
        organigrammePatrimoine();
        Map<String, Object> achete = saisieBien("INF");
        achete.put("fournisseur", "Informatique Plus");
        achete.put("valeurAchat", 85000);
        ordinateur = id(envoyer(parcInfo, "/api/patrimoine/biens", achete));
        meuble = creerBien(patrimoine, "MOB");
        long logiciel = id(envoyer(parcInfo, "/api/patrimoine/logiciels", Map.of("nom", "Logiciel " + System.nanoTime())));
        licence = id(envoyer(parcInfo, "/api/patrimoine/licences", Map.of("logicielId", logiciel, "type", "PERPETUELLE", "postes", 3)));
        reparation = id(envoyer(parcInfo, "/api/patrimoine/biens/" + ordinateur + "/maintenances",
                Map.of("nature", "CORRECTIVE", "description", "Écran remplacé", "prestataire", "Atelier PC", "cout", 12000)));
        envoyer(parcInfo, "/api/patrimoine/biens/" + ordinateur + "/maintenances",
                Map.of("nature", "PREVENTIVE", "description", "Nettoyage")).andExpect(status().isCreated());
    }

    @Test
    void lesAchatsEtLesReparationsSansFactureSontListesPuisQuittentLaListe() throws Exception {
        // Ni le meuble sans achat renseigné, ni l'entretien fait en interne n'attendent de facture.
        assertThat(manquants(parcInfo)).containsExactlyInAnyOrder("BIEN", "LICENCE", "MAINTENANCE");
        assertThat(manquants(patrimoine)).isEmpty();
        jointe(parcInfo, "biens/" + ordinateur);
        jointe(parcInfo, "licences/" + licence);
        jointe(parcInfo, "maintenances/" + reparation);
        assertThat(manquants(parcInfo)).isEmpty();
        mvc.perform(get("/api/patrimoine/achats").with(en(parcInfo))).andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.elements[?(@.objet == 'BIEN')].fournisseur").value("Informatique Plus"))
                .andExpect(jsonPath("$.elements[?(@.factures == 1 && @.modifiable == true)].length()").isNotEmpty());
        mvc.perform(get("/api/patrimoine/licences/" + licence).with(en(parcInfo))).andExpect(jsonPath("$.factures").value(1));
        mvc.perform(get("/api/patrimoine/biens/" + ordinateur + "/maintenances").with(en(parcInfo)))
                .andExpect(jsonPath("$[?(@.id == " + reparation + ")].factures").value(1));
    }

    @Test
    void laFactureSOuvreEtRetireeElleResteSurLeVolume() throws Exception {
        String objet = "maintenances/" + reparation;
        long facture = jointe(parcInfo, objet);
        mvc.perform(get(url(objet) + "/" + facture).with(en(parcInfo))).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf")).andExpect(content().bytes(PDF));
        // Une facture ne s'ouvre que par l'objet auquel elle est jointe.
        mvc.perform(get(url("biens/" + ordinateur) + "/" + facture).with(en(parcInfo))).andExpect(status().isNotFound());
        mvc.perform(delete(url(objet) + "/" + facture).with(en(parcInfo)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(url(objet)).with(en(parcInfo))).andExpect(jsonPath("$.length()").value(0));
        String chemin = jdbc.sql("SELECT chemin FROM patrimoine.facture WHERE id = ? AND retiree_le IS NOT NULL").param(facture)
                .query(String.class).single();
        assertThat(stockage.lire(chemin).contentLength()).isEqualTo(PDF.length);
    }

    @Test
    void unBienReformeRecoitEncoreSaFacture() throws Exception {
        envoyer(patrimoine, "/api/patrimoine/biens/" + meuble + "/reforme", Map.of("decision", "Note DA-2026-02"))
                .andExpect(status().isOk());
        jointe(patrimoine, "biens/" + meuble);
        mvc.perform(get("/api/patrimoine/achats").with(en(patrimoine))).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void laLogistiqueNeVoitPasLesFacturesDeLInformatique() throws Exception {
        long facture = jointe(parcInfo, "biens/" + ordinateur);
        for (String objet : List.of("biens/" + ordinateur, "licences/" + licence, "maintenances/" + reparation)) {
            mvc.perform(get(url(objet)).with(en(patrimoine))).andExpect(status().isNotFound());
            joindre(patrimoine, objet, "application/pdf").andExpect(status().isNotFound());
        }
        mvc.perform(get(url("biens/" + ordinateur) + "/" + facture).with(en(patrimoine))).andExpect(status().isNotFound());
        joindre(parcInfo, "biens/" + ordinateur, "text/html").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TYPE_REFUSE"));
    }

    @Test
    void uneFactureNeSeRetireQueLeJourDeSonAjout() throws Exception {
        long id = jointe(parcInfo, "biens/" + ordinateur);
        mvc.perform(get(url("biens/" + ordinateur)).with(en(parcInfo))).andExpect(jsonPath("$[0].retirable").value(true));
        jdbc.sql("UPDATE patrimoine.facture SET cree_le = cree_le - interval '2 days' WHERE id = ?").param(id).update();
        mvc.perform(get(url("biens/" + ordinateur)).with(en(parcInfo))).andExpect(jsonPath("$[0].retirable").value(false));
        mvc.perform(delete(url("biens/" + ordinateur) + "/" + id).with(en(parcInfo)).with(csrf())).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("FACTURE_CONSERVEE"));
    }

    private static String url(String objet) {
        return "/api/patrimoine/" + objet + "/factures";
    }

    private List<String> manquants(Utilisateur u) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/patrimoine/achats").param("sansFacture", "true").with(en(u)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.elements[*].objet");
    }

    private ResultActions joindre(Utilisateur u, String objet, String type) throws Exception {
        return mvc.perform(multipart(url(objet)).file(new MockMultipartFile("fichier", "facture.pdf", type, PDF))
                .with(en(u)).with(csrf()));
    }

    private long jointe(Utilisateur u, String objet) throws Exception {
        return id(joindre(u, objet, "application/pdf"));
    }

    private static long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
