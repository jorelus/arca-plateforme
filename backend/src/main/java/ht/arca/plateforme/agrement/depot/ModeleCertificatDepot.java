package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.ModeleCertificat;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux modèles de certificat. */
public interface ModeleCertificatDepot extends JpaRepository<ModeleCertificat, Long> {

    /** Le modèle actif d'un type de compagnie. */
    @Query("select m from ModeleCertificat m where m.type.id = ?1 and m.actif = true")
    Optional<ModeleCertificat> actifDuType(Long typeId);

    /** Tous les modèles. */
    @Query("select m from ModeleCertificat m order by m.type.libelle, m.actif desc, m.id desc")
    List<ModeleCertificat> tous();
}
