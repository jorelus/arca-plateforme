package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Entree;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EntreeDepot extends JpaRepository<Entree, Long> {

    @Query("select e from Entree e where e.magasin.id = ?1 order by e.dateReception desc, e.id desc")
    Page<Entree> duMagasin(Long magasinId, Pageable page);
}
