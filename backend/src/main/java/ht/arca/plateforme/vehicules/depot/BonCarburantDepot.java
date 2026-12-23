package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BonCarburantDepot extends JpaRepository<BonCarburant, Long> {

    @Query("""
            select b from BonCarburant b
            where b.date between ?1 and ?2 and (?3 is null or b.bienId = ?3) and (?4 is null or b.vehiculeId = ?4)
            order by b.date desc, b.id desc
            """)
    List<BonCarburant> entre(LocalDate du, LocalDate au, Long bienId, Long vehiculeId);
}
