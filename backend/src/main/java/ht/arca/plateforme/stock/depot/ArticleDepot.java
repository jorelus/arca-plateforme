package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Article;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux articles du catalogue. */
public interface ArticleDepot extends JpaRepository<Article, Long> {

    /** Recherche par code, sans tenir compte des majuscules. */
    @Query("select a from Article a where upper(a.code) = upper(?1)")
    Optional<Article> trouverParCode(String code);

    /** Recherche dans le catalogue ; un filtre vide ne filtre rien. */
    @Query("""
            select a from Article a
            where (?1 is null or upper(a.code) like ?1 or upper(a.libelle) like ?1)
              and (?2 is null or a.categorie.id = ?2)
              and (?3 is null or a.actif = ?3)
            """)
    Page<Article> rechercher(String motif, Long categorieId, Boolean actif, Pageable page);
}
