package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.CategorieArticle;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CategorieArticleDepot extends JpaRepository<CategorieArticle, Long> {

    @Query("select c from CategorieArticle c where upper(c.code) = upper(?1)")
    Optional<CategorieArticle> trouverParCode(String code);

    List<CategorieArticle> findAllByOrderByLibelle();
}
