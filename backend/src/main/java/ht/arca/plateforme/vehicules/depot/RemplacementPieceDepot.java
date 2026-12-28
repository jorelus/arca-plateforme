package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.RemplacementPiece;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Pièces changées sur les véhicules (batterie, pneus, filtres…). */
public interface RemplacementPieceDepot extends JpaRepository<RemplacementPiece, Long> {

    List<RemplacementPiece> findByDateBetween(LocalDate du, LocalDate au);

    List<RemplacementPiece> findByVehiculeIdOrderByDateDescIdDesc(Long vehiculeId);
}
