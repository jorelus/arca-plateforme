package ht.arca.plateforme.patrimoine.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Étiquettes des biens (INF-09, D-24) : un code QR qui porte le numéro d'inventaire, lisible par
 * n'importe quel téléphone, et le numéro écrit en clair dessous. Le code QR est rendu en SVG, net à
 * toutes les tailles d'impression.
 */
@Service
public class EtiquetteService {

    private static final int MAX_PAR_PLANCHE = 200;

    private final BienService biens;
    private final JournalAudit audit;

    public EtiquetteService(BienService biens, JournalAudit audit) {
        this.biens = biens;
        this.audit = audit;
    }

    public record Etiquette(Long id, String numeroInventaire, String libelle, String categorie, String qrSvg) {
    }

    @Transactional(readOnly = true)
    public String qr(Long bienId) {
        return svg(biens.visible(bienId).getNumeroInventaire());
    }

    /** Planche d'étiquettes des biens choisis (biens que l'agent gère). L'impression est tracée. */
    @Transactional
    public List<Etiquette> planche(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new ErreurMetier("AUCUN_BIEN", "Choisissez au moins un bien.");
        }
        if (ids.size() > MAX_PAR_PLANCHE) {
            throw new ErreurMetier("TROP_DE_BIENS", MAX_PAR_PLANCHE + " étiquettes au plus par planche.");
        }
        List<Etiquette> etiquettes = ids.stream().distinct().map(biens::gere).map(EtiquetteService::etiquette).toList();
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.IMPRESSION,
                        "Impression de " + etiquettes.size() + " étiquette(s) de biens")
                .apres(Map.of("biens", etiquettes.stream().map(Etiquette::numeroInventaire).toList()))
                .construire());
        return etiquettes;
    }

    private static Etiquette etiquette(Bien b) {
        return new Etiquette(b.getId(), b.getNumeroInventaire(), b.getLibelle(), b.getCategorie().getLibelle(),
                svg(b.getNumeroInventaire()));
    }

    /** Code QR en SVG : un carré par module, marge de 2 modules. */
    static String svg(String contenu) {
        BitMatrix m;
        try {
            m = new QRCodeWriter().encode(contenu, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 2,
                            EncodeHintType.CHARACTER_SET, "UTF-8"));
        } catch (WriterException e) {
            throw new IllegalStateException("Code QR impossible pour « " + contenu + " »", e);
        }
        int w = m.getWidth();
        int h = m.getHeight();
        StringBuilder chemin = new StringBuilder();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (m.get(x, y)) {
                    chemin.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + w + " " + h
                + "\" shape-rendering=\"crispEdges\"><rect width=\"100%\" height=\"100%\" fill=\"#fff\"/>"
                + "<path fill=\"#000\" d=\"" + chemin + "\"/></svg>";
    }
}
