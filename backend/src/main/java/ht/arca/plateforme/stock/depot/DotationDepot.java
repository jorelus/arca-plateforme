package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Dotation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux dotations régulières. */
public interface DotationDepot extends JpaRepository<Dotation, Long> {

    /** Dotations d'un magasin, par entité puis par article. */
    @Query("select d from Dotation d where d.magasin.id = ?1 order by d.directionId, d.article.libelle")
    List<Dotation> duMagasin(Long magasinId);

    /** La dotation d'une entité pour un article. */
    @Query("select d from Dotation d where d.magasin.id = ?1 and d.directionId = ?2 and d.article.id = ?3")
    Optional<Dotation> trouver(Long magasinId, Long directionId, Long articleId);
}
