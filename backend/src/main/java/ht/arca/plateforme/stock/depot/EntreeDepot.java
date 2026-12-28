package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Entree;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux entrées en stock. */
public interface EntreeDepot extends JpaRepository<Entree, Long> {

    /** Livraisons du magasin, toutes ou seulement celles dont la facture manque. */
    @Query("""
            select e from Entree e
            where e.magasin.id = ?1
              and (?2 = false or not exists (
                    select f.id from FactureEntree f where f.entreeId = e.id and f.retireeLe is null))
            order by e.dateReception desc, e.id desc
            """)
    Page<Entree> duMagasin(Long magasinId, boolean sansFacture, Pageable page);
}
