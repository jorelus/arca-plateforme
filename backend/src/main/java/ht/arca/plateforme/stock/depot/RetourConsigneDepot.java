package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.RetourConsigne;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux retours de contenants consignés. */
public interface RetourConsigneDepot extends JpaRepository<RetourConsigne, Long> {

    /** Retours d'un magasin, du plus récent au plus ancien. */
    @Query("select r from RetourConsigne r where r.magasin.id = ?1 order by r.dateRetour desc, r.id desc")
    Page<RetourConsigne> duMagasin(Long magasinId, Pageable page);
}
