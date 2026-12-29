package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.SignatureBons;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Reçus signés des remises de bons ; la base refuse de les modifier ou de les supprimer. */
public interface SignatureBonsDepot extends JpaRepository<SignatureBons, Long> {

    Optional<SignatureBons> findByDotationId(Long dotationId);

    Optional<SignatureBons> findByBonId(Long bonId);
}
