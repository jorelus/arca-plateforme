package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.AttributionRole;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux rôles attribués aux comptes. */
public interface AttributionRoleDepot extends JpaRepository<AttributionRole, Long> {

    /** Attributions en vigueur à la date donnée, pour des rôles actifs, avec leurs permissions. */
    @Query("""
            select distinct a from AttributionRole a
              join fetch a.role r
              left join fetch r.permissions
              left join fetch a.direction
            where a.utilisateur.id = ?1
              and r.actif = true
              and a.retireeLe is null
              and a.dateDebut <= ?2
              and (a.dateFin is null or a.dateFin >= ?2)
            """)
    List<AttributionRole> trouverActives(Long utilisateurId, LocalDate jour);

    /** Historique complet des attributions d'un utilisateur, y compris échues et retirées. */
    @Query("""
            select a from AttributionRole a
              join fetch a.role
              left join fetch a.direction
            where a.utilisateur.id = ?1
            order by a.dateDebut desc, a.id desc
            """)
    List<AttributionRole> historique(Long utilisateurId);

    /** Nombre de comptes actifs ayant, ce jour, le rôle donné (protection du dernier administrateur). */
    @Query("""
            select count(distinct a.utilisateur.id) from AttributionRole a
            where a.role.code = ?1
              and a.retireeLe is null
              and a.utilisateur.statut = ht.arca.plateforme.socle.domaine.StatutUtilisateur.ACTIF
              and a.dateDebut <= ?2
              and (a.dateFin is null or a.dateFin >= ?2)
            """)
    long compterTitulairesActifs(String codeRole, LocalDate jour);

    /** Comptes actifs ayant, ce jour, le rôle donné (destinataires des alertes de contrôle). */
    @Query("""
            select distinct a.utilisateur.id from AttributionRole a
            where a.role.code = ?1
              and a.role.actif = true
              and a.retireeLe is null
              and a.utilisateur.statut = ht.arca.plateforme.socle.domaine.StatutUtilisateur.ACTIF
              and a.dateDebut <= ?2
              and (a.dateFin is null or a.dateFin >= ?2)
            """)
    List<Long> titulairesActifs(String codeRole, LocalDate jour);
}
