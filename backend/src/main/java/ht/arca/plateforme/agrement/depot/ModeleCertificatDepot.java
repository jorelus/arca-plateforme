package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.ModeleCertificat;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ModeleCertificatDepot extends JpaRepository<ModeleCertificat, Long> {

    @Query("select m from ModeleCertificat m where m.type.id = ?1 and m.actif = true")
    Optional<ModeleCertificat> actifDuType(Long typeId);

    @Query("select m from ModeleCertificat m order by m.type.libelle, m.actif desc, m.id desc")
    List<ModeleCertificat> tous();
}
