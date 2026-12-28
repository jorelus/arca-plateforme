package ht.arca.plateforme.stock.depot;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** État du stock d'un magasin : tous les articles actifs, même jamais reçus (quantité 0). */
@Repository
public class EtatStockRequetes {

    private final JdbcClient jdbc;

    public EtatStockRequetes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Ligne(Long articleId, String code, String libelle, String categorie, String unite,
                        int seuilAlerte, int quantite) {
        public boolean sousSeuil() {
            return seuilAlerte > 0 && quantite <= seuilAlerte;
        }
    }

    /** Quantité de chaque article actif dans un magasin ; un article jamais reçu compte pour zéro. */
    public List<Ligne> etat(Long magasinId, String motif, Long categorieId, boolean sousSeuilSeulement) {
        return jdbc.sql("""
                SELECT a.id, a.code, a.libelle, c.libelle AS categorie, a.unite, a.seuil_alerte,
                       coalesce(s.quantite, 0) AS quantite
                FROM stock.article a
                JOIN stock.categorie_article c ON c.id = a.categorie_id
                LEFT JOIN stock.stock_article s ON s.article_id = a.id AND s.magasin_id = :magasin
                WHERE a.actif
                  AND (CAST(:motif AS text) IS NULL OR upper(a.code) LIKE CAST(:motif AS text) OR upper(a.libelle) LIKE CAST(:motif AS text))
                  AND (CAST(:categorie AS bigint) IS NULL OR a.categorie_id = CAST(:categorie AS bigint))
                  AND (NOT :sousSeuil OR (a.seuil_alerte > 0 AND coalesce(s.quantite, 0) <= a.seuil_alerte))
                ORDER BY c.libelle, a.libelle
                """)
                .param("magasin", magasinId)
                .param("motif", motif)
                .param("categorie", categorieId)
                .param("sousSeuil", sousSeuilSeulement)
                .query((rs, i) -> new Ligne(rs.getLong("id"), rs.getString("code"), rs.getString("libelle"),
                        rs.getString("categorie"), rs.getString("unite"), rs.getInt("seuil_alerte"),
                        rs.getInt("quantite")))
                .list();
    }

    public record Quantite(Long articleId, int quantite) {
    }

    /** Articles actifs déjà présents dans le magasin (même à zéro) : ceux qu'un inventaire doit compter. */
    public List<Quantite> articlesDuMagasin(Long magasinId) {
        return jdbc.sql("""
                SELECT s.article_id, s.quantite
                FROM stock.stock_article s JOIN stock.article a ON a.id = s.article_id
                WHERE s.magasin_id = ? AND a.actif
                ORDER BY a.libelle""")
                .param(magasinId)
                .query((rs, i) -> new Quantite(rs.getLong(1), rs.getInt(2)))
                .list();
    }
}
