package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Maintenance;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux maintenances des biens. */
public interface MaintenanceDepot extends JpaRepository<Maintenance, Long> {

    List<Maintenance> findByBienIdOrderByDateDebutDescIdDesc(Long bienId);
}
