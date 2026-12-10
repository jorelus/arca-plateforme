package ht.arca.plateforme.patrimoine.depot;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Compteur des numéros d'inventaire générés, par catégorie et par année, sans trou ni doublon. */
@Repository
public class NumerotationInventaire {

    private final JdbcClient jdbc;

    public NumerotationInventaire(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Réserve le numéro suivant ; verrouille la ligne du compteur jusqu'à la fin de la transaction. */
    public int suivant(Long categorieId, int annee) {
        return jdbc.sql("""
                INSERT INTO patrimoine.compteur_inventaire (categorie_id, annee, dernier) VALUES (?, ?, 1)
                ON CONFLICT (categorie_id, annee) DO UPDATE SET dernier = patrimoine.compteur_inventaire.dernier + 1
                RETURNING dernier""")
                .params(categorieId, annee).query(Integer.class).single();
    }
}
