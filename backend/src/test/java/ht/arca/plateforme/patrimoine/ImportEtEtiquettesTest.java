package ht.arca.plateforme.patrimoine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.LuminanceSource;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Import Excel des inventaires existants (INF-10, D-23) et étiquettes QR (INF-09, D-24). */
class ImportEtEtiquettesTest extends TestPatrimoineBase {

    @BeforeEach
    void preparer() {
        organigrammePatrimoine();
    }

    @Test
    void unFichierJusteSeVerifiePuisSImporteEnGardantLesNumeros() throws Exception {
        Utilisateur rh = avecRole("rh", "GESTIONNAIRE_RH", null);
        long dossier = creerDossier(rh, comptabilite);
        String matricule = jdbc.sql("SELECT matricule FROM rh.agent WHERE id = ?").params(dossier).query(String.class).single();
        String ancien = "INV-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String lieu = "Bureau " + System.nanoTime();
        byte[] fichier = classeur(
                List.of("N° d'inventaire", "Categorie", "Désignation", "Marque", "Date d'achat", "Lieu", "Matricule de l'agent", "Processeur"),
                List.of(ancien, "INF", "Ordinateur de bureau", "HP", "15/03/2022", lieu, matricule, "Intel i7"),
                List.of("", "Matériel informatique", "Imprimante", "Canon", "2023-01-10", lieu, "", ""));

        importer(parcInfo, fichier, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes").value(2)).andExpect(jsonPath("$.erreurs.length()").value(0))
                .andExpect(jsonPath("$.numerosCrees.length()").value(0));
        assertThat(biensAuNumero(ancien)).isZero();

        importer(parcInfo, fichier, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.numerosCrees[0]").value(ancien))
                .andExpect(jsonPath("$.numerosCrees[1]").value(org.hamcrest.Matchers.startsWith("ARCA-INF-")))
                .andExpect(jsonPath("$.affectations").value(1));
        assertThat(biensAuNumero(ancien)).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM patrimoine.lieu WHERE libelle = ?").params(lieu).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void uneSeuleErreurEmpecheToutLImportEtLeRapportDitLaLigne() throws Exception {
        String ancien = "INV-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        byte[] fichier = classeur(
                List.of("Numéro d'inventaire", "Catégorie", "Désignation", "Date d'achat"),
                List.of(ancien, "INF", "Écran", "01/02/2024"),
                List.of("", "XYZ", "Clavier", ""),
                List.of(ancien, "INF", "Souris", "31/02/2024"),
                List.of("", "MOB", "Chaise", ""));
        importer(parcInfo, fichier, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.numerosCrees.length()").value(0))
                .andExpect(jsonPath("$.erreurs[0].ligne").value(3))
                .andExpect(jsonPath("$.erreurs[0].message").value(org.hamcrest.Matchers.containsString("XYZ")))
                .andExpect(jsonPath("$.erreurs[1].ligne").value(4))
                .andExpect(jsonPath("$.erreurs[2].ligne").value(5))
                .andExpect(jsonPath("$.erreurs[2].message").value(org.hamcrest.Matchers.containsString("D-25")));
        assertThat(biensAuNumero(ancien)).isZero();
    }

    @Test
    void unFichierQuiNEstPasUnClasseurEstRefuse() throws Exception {
        mvc.perform(multipart("/api/patrimoine/imports").file(new MockMultipartFile("fichier", "x.xlsx",
                        "application/octet-stream", "pas un classeur".getBytes())).with(en(parcInfo)).with(csrf()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("FICHIER_ILLISIBLE"));
        mvc.perform(get("/api/patrimoine/imports/modele").with(en(parcInfo))).andExpect(status().isOk());
    }

    @Test
    void lEtiquettePorteLeNumeroDInventaireEnCodeQr() throws Exception {
        long id = creerBien(parcInfo, "INF");
        String numero = com.jayway.jsonpath.JsonPath.read(mvc.perform(get("/api/patrimoine/biens/" + id).with(en(parcInfo)))
                .andReturn().getResponse().getContentAsString(), "$.numeroInventaire");
        String svg = mvc.perform(get("/api/patrimoine/biens/" + id + "/qr").with(en(parcInfo)))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("image/svg+xml"))
                .andReturn().getResponse().getContentAsString();
        assertThat(lireQr(svg)).isEqualTo(numero);

        envoyer(parcInfo, "/api/patrimoine/etiquettes", Map.of("biens", List.of(id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].numeroInventaire").value(numero))
                .andExpect(jsonPath("$[0].qrSvg").value(org.hamcrest.Matchers.startsWith("<svg")));
        envoyer(patrimoine, "/api/patrimoine/etiquettes", Map.of("biens", List.of(id))).andExpect(status().isNotFound());
    }

    private ResultActions importer(Utilisateur u, byte[] fichier, boolean simulation) throws Exception {
        return mvc.perform(multipart("/api/patrimoine/imports").file(new MockMultipartFile("fichier", "inventaire.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", fichier))
                .param("simulation", String.valueOf(simulation)).with(en(u)).with(csrf()));
    }

    private long biensAuNumero(String numero) {
        return jdbc.sql("SELECT count(*) FROM patrimoine.bien WHERE numero_inventaire = ?").params(numero).query(Long.class).single();
    }

    @SafeVarargs
    private static byte[] classeur(List<String>... lignes) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet f = wb.createSheet("Inventaire");
            for (int r = 0; r < lignes.length; r++) {
                Row row = f.createRow(r);
                for (int c = 0; c < lignes[r].size(); c++) {
                    if (!lignes[r].get(c).isEmpty()) {
                        row.createCell(c).setCellValue(lignes[r].get(c));
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    /** Décode le SVG rendu en image (un module = 4 pixels). */
    private static String lireQr(String svg) throws Exception {
        var vb = svg.replaceAll("(?s).*viewBox=\"0 0 (\\d+) (\\d+)\".*", "$1");
        int taille = Integer.parseInt(vb);
        var image = new java.awt.image.BufferedImage(taille * 4, taille * 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, taille * 4, taille * 4);
        g.setColor(java.awt.Color.BLACK);
        var m = java.util.regex.Pattern.compile("M(\\d+) (\\d+)h1v1h-1z").matcher(svg);
        while (m.find()) {
            g.fillRect(Integer.parseInt(m.group(1)) * 4, Integer.parseInt(m.group(2)) * 4, 4, 4);
        }
        int[] pixels = image.getRGB(0, 0, taille * 4, taille * 4, null, 0, taille * 4);
        LuminanceSource source = new com.google.zxing.RGBLuminanceSource(taille * 4, taille * 4, pixels);
        return new com.google.zxing.qrcode.QRCodeReader()
                .decode(new BinaryBitmap(new com.google.zxing.common.HybridBinarizer(source))).getText();
    }
}
