package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.StockArticle;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Accès aux quantités en stock, par article et par magasin. */
public interface StockArticleDepot extends JpaRepository<StockArticle, Long> {

    /** Ligne verrouillée jusqu'à la fin de la transaction : deux sorties simultanées ne peuvent pas vider deux fois le stock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StockArticle s where s.article.id = ?1 and s.magasin.id = ?2")
    Optional<StockArticle> verrouiller(Long articleId, Long magasinId);

    /** Quantité d'un article dans un magasin, sans verrou. */
    @Query("select s from StockArticle s where s.article.id = ?1 and s.magasin.id = ?2")
    Optional<StockArticle> trouver(Long articleId, Long magasinId);

    /** Quantités de plusieurs articles dans un magasin. */
    @Query("select s from StockArticle s where s.magasin.id = ?1 and s.article.id in ?2")
    List<StockArticle> pourArticles(Long magasinId, List<Long> articleIds);
}
