package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.ParametresVehicules;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Paramètres du parc, tenus sur une seule ligne. */
public interface ParametresVehiculesDepot extends JpaRepository<ParametresVehicules, Short> {

    /**
     * Verrouille la ligne unique : les attributions, affectations et entretiens prévus passent l'un
     * après l'autre, pour qu'un véhicule ou un chauffeur ne soit jamais réservé deux fois (RG-29).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ParametresVehicules p where p.id = 1")
    Optional<ParametresVehicules> verrouiller();
}
