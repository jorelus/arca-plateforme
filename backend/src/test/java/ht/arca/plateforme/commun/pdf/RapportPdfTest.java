package ht.arca.plateforme.commun.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/** Mise en page d'un rapport : tableaux longs, cellules trop étroites et tableau vide. */
class RapportPdfTest {

    @Test
    void unLongTableauRepeteSesTitresSurChaquePageEtNePerdAucuneLigne() throws Exception {
        List<List<String>> lignes = IntStream.rangeClosed(1, 120).mapToObj(i -> List.of("Ligne-" + i, "x".repeat(60), "1")).toList();
        byte[] fichier;
        try (RapportPdf pdf = new RapportPdf("Essai", List.of("Période"))) {
            fichier = pdf.tableau("Long", List.of(RapportPdf.Colonne.texte("Nom", 5), RapportPdf.Colonne.texte("Étroite", 1),
                            RapportPdf.Colonne.nombre("Nombre", 1)), lignes, List.of("Total", "", "120"), "")
                    .tableau("Vide", List.of(RapportPdf.Colonne.texte("Nom", 1)), List.of(), null, "Rien à montrer.").terminer();
        }
        try (PDDocument doc = Loader.loadPDF(fichier)) {
            assertThat(doc.getNumberOfPages()).isGreaterThan(3);
            PDFTextStripper lecteur = new PDFTextStripper();
            String tout = lecteur.getText(doc);
            for (int i = 1; i <= 120; i++) {
                assertThat(tout).containsOnlyOnce("Ligne-" + i + " ");
            }
            assertThat(tout).contains("Rien à montrer.", "Page 2 sur " + doc.getNumberOfPages());
            assertThat(tout.chars().filter(c -> c == 'x').count()).isEqualTo(120 * 60);
            lecteur.setStartPage(3);
            lecteur.setEndPage(3);
            assertThat(lecteur.getText(doc)).contains("Étroite");
        }
    }
}
