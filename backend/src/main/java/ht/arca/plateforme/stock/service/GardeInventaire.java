package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.stock.depot.InventaireDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import org.springframework.stereotype.Component;

/**
 * Pendant un inventaire, les entrées et les sorties du magasin sont suspendues : la quantité
 * théorique relevée à l'ouverture reste juste jusqu'à la validation (STK-05).
 */
@Component
class GardeInventaire implements MouvementsStock.Garde {

    private final InventaireDepot inventaires;

    GardeInventaire(InventaireDepot inventaires) {
        this.inventaires = inventaires;
    }

    /** Refuse les entrées et les sorties pendant un inventaire, qui fausseraient le comptage. */
    @Override
    public void verifier(Magasin magasin, Article article, TypeMouvement type) {
        if ((type == TypeMouvement.ENTREE || type == TypeMouvement.SORTIE)
                && inventaires.enCours(magasin.getId()).isPresent()) {
            throw new ErreurMetier("INVENTAIRE_EN_COURS", "Un inventaire est en cours dans ce magasin : "
                    + "les entrées et les sorties reprendront après sa validation ou son abandon.");
        }
    }
}
