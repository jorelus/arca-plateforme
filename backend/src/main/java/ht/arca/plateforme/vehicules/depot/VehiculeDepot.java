package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Véhicules du parc. */
public interface VehiculeDepot extends JpaRepository<Vehicule, Long> {

    /** Vrai si un autre véhicule porte déjà cette plaque, sans tenir compte des majuscules. */
    @Query("select count(v) > 0 from Vehicule v where upper(v.immatriculation) = upper(?1) and (?2 is null or v.id <> ?2)")
    boolean immatriculationPrise(String immatriculation, Long saufId);

    /** Vrai si un autre véhicule porte déjà ce numéro de châssis. */
    @Query("select count(v) > 0 from Vehicule v where upper(v.numeroChassis) = upper(?1) and (?2 is null or v.id <> ?2)")
    boolean chassisPris(String numeroChassis, Long saufId);

    /** Lit le véhicule en le verrouillant, le temps d'une attribution. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicule v where v.id = ?1")
    Optional<Vehicule> verrouiller(Long id);

    List<Vehicule> findByStatutNotOrderByImmatriculation(StatutVehicule statut);

    List<Vehicule> findAllByOrderByImmatriculation();
}
