package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.SignalementVehicule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Problèmes signalés ; un signalement sans date de traitement reste à traiter. */
public interface SignalementVehiculeDepot extends JpaRepository<SignalementVehicule, Long> {

    List<SignalementVehicule> findByVehiculeIdAndTraiteLeIsNullOrderByDateAscIdAsc(Long vehiculeId);

    List<SignalementVehicule> findByVehiculeIdOrderByDateDescIdDesc(Long vehiculeId);
}
