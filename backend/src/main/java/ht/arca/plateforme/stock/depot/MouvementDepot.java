package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Mouvement;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux mouvements de stock. */
public interface MouvementDepot extends JpaRepository<Mouvement, Long> {

    /** Recherche dans les mouvements d'un magasin ; un filtre vide ne filtre rien. */
    @Query(value = """
            select m from Mouvement m join fetch m.article
            where m.magasin.id = ?1
              and (?2 is null or m.article.id = ?2)
              and (?3 is null or m.type = ?3)
              and (cast(?4 as Instant) is null or m.dateMouvement >= ?4)
              and (cast(?5 as Instant) is null or m.dateMouvement < ?5)
            order by m.dateMouvement desc, m.id desc
            """,
            countQuery = """
            select count(m) from Mouvement m
            where m.magasin.id = ?1
              and (?2 is null or m.article.id = ?2)
              and (?3 is null or m.type = ?3)
              and (cast(?4 as Instant) is null or m.dateMouvement >= ?4)
              and (cast(?5 as Instant) is null or m.dateMouvement < ?5)
            """)
    Page<Mouvement> rechercher(Long magasinId, Long articleId, TypeMouvement type, Instant du, Instant au,
                               Pageable page);

    /** Mouvements créés par une entrée. */
    @Query("select m from Mouvement m join fetch m.article where m.entreeId = ?1 order by m.id")
    List<Mouvement> deLEntree(Long entreeId);

    boolean existsByMagasinId(Long magasinId);
}
