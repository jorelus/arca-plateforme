package ht.arca.plateforme.rh.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Badge de l'agent (Orelus, 14 déc.) : photo, nom, poste, entité et matricule, avec le code-barres
 * du matricule (Code 128, lisible par toute douchette). La RH l'imprime depuis le dossier.
 */
@Service
public class BadgeService {

    private final DossierService dossiers;
    private final DirectionDepot directions;

    public BadgeService(DossierService dossiers, DirectionDepot directions) {
        this.dossiers = dossiers;
        this.directions = directions;
    }

    public record Badge(Long agentId, String matricule, String nom, String prenom, String poste, String entite,
                        String codeBarreSvg) {
    }

    /** Les données à imprimer sur le badge, avec le code-barres du matricule. */
    @Transactional(readOnly = true)
    public Badge badge(Long agentId) {
        Agent a = dossiers.gerable(agentId);
        String entite = a.getDirectionId() == null ? null
                : directions.findById(a.getDirectionId()).map(Direction::getLibelle).orElse(null);
        return new Badge(a.getId(), a.getMatricule(), a.getNom(), a.getPrenom(), a.getPoste(), entite,
                codeBarre(a.getMatricule()));
    }

    /** Code 128 en SVG : une barre par module noir, marge blanche de 10 modules de chaque côté. */
    static String codeBarre(String contenu) {
        BitMatrix m = new Code128Writer().encode(contenu, BarcodeFormat.CODE_128, 0, 0,
                Map.of(EncodeHintType.MARGIN, 10));
        int w = m.getWidth();
        int h = 40;
        StringBuilder chemin = new StringBuilder();
        for (int x = 0; x < w; x++) {
            if (m.get(x, 0)) {
                chemin.append('M').append(x).append(" 0h1v").append(h).append("h-1z");
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + w + " " + h
                + "\" preserveAspectRatio=\"none\" shape-rendering=\"crispEdges\"><rect width=\"100%\" height=\"100%\" fill=\"#fff\"/>"
                + "<path fill=\"#000\" d=\"" + chemin + "\"/></svg>";
    }
}
