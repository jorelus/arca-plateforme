package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.vehicules.domaine.EtatPoint;
import ht.arca.plateforme.vehicules.domaine.PointControle;
import java.util.List;

/** Contrôle rempli autour du véhicule : la jauge en quarts (0 vide, 4 plein) et une réponse pour chaque point. */
public record SaisieControle(Integer jauge, List<Reponse> points) {

    public record Reponse(PointControle point, EtatPoint etat, String remarque) {
    }
}
