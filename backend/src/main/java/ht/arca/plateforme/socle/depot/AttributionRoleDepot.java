package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.AttributionRole;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AttributionRoleDepot extends JpaRepository<AttributionRole, Long> {

    /** Attributions en vigueur à la date donnée, pour des rôles actifs, avec leurs permissions. */
    @Query("""
            select distinct a from AttributionRole a
              join fetch a.role r
              left join fetch r.permissions
              left join fetch a.direction
            where a.utilisateur.id = ?1
              and r.actif = true
              and a.dateDebut <= ?2
              and (a.dateFin is null or a.dateFin >= ?2)
            """)
    List<AttributionRole> trouverActives(Long utilisateurId, LocalDate jour);
}
