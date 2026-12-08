package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Magasin;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MagasinDepot extends JpaRepository<Magasin, Long> {

    @Query("select m from Magasin m where upper(m.code) = upper(?1)")
    Optional<Magasin> trouverParCode(String code);

    List<Magasin> findAllByOrderByLibelle();

    long countByActifTrue();

    Optional<Magasin> findFirstByActifTrueOrderById();
}
