package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.RemplacementPiece;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RemplacementPieceDepot extends JpaRepository<RemplacementPiece, Long> {

    List<RemplacementPiece> findByVehiculeIdOrderByDateDescIdDesc(Long vehiculeId);
}
