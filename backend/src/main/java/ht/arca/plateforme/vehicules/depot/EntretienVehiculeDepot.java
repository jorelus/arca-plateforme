package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Entretiens prévus, en cours et terminés. */
public interface EntretienVehiculeDepot extends JpaRepository<EntretienVehicule, Long> {

    List<EntretienVehicule> findByVehiculeIdOrderByDateDebutDescIdDesc(Long vehiculeId);

    List<EntretienVehicule> findByVehiculeIdAndStatutIn(Long vehiculeId, Collection<StatutEntretien> statuts);

    /** Entretiens terminés pendant la période. */
    List<EntretienVehicule> findByDateFinBetween(LocalDate du, LocalDate au);

    List<EntretienVehicule> findByStatutOrderByDateDebut(StatutEntretien statut);
}
