package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.StatutConge;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Accès aux demandes de congé. */
public interface DemandeCongeDepot extends JpaRepository<DemandeConge, Long> {

    /** Lit la demande en la verrouillant : deux personnes ne peuvent pas la traiter en même temps. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DemandeConge d where d.id = ?1")
    Optional<DemandeConge> verrouiller(Long id);

    /** Total des jours demandés par un agent pour un type de congé et un exercice, selon les statuts donnés. */
    @Query("""
            select coalesce(sum(d.joursOuvrables), 0) from DemandeConge d
            where d.agentId = ?1 and d.type.id = ?2 and d.exercice = ?3 and d.statut in ?4
            """)
    int joursDuType(Long agentId, Long typeId, int exercice, Collection<StatutConge> statuts);

    /**
     * Jours débités du solde d'un type pour un exercice : ses demandes et celles des types imputés sur
     * lui (art. 109). Une demande à cheval sur deux exercices compte sa part sur chacun.
     */
    @Query("""
            select coalesce(sum(case when d.exercice = ?3 then d.joursOuvrables - d.joursExerciceSuivant
                                     else d.joursExerciceSuivant end), 0)
            from DemandeConge d join d.type t left join t.imputeSur i
            where d.agentId = ?1 and (t.id = ?2 or i.id = ?2) and (d.exercice = ?3 or d.exercice = ?3 - 1)
              and d.statut in ?4
            """)
    int joursPris(Long agentId, Long typeId, int exercice, Collection<StatutConge> statuts);

    /** Demandes non closes ou accordées de l'agent qui chevauchent la période. */
    @Query("""
            select count(d) > 0 from DemandeConge d
            where d.agentId = ?1 and d.statut in (ht.arca.plateforme.rh.domaine.StatutConge.EN_COURS, ht.arca.plateforme.rh.domaine.StatutConge.ACCORDEE)
              and d.dateDebut <= ?3 and d.dateFin >= ?2
            """)
    boolean chevauchement(Long agentId, LocalDate debut, LocalDate fin);

    /** Comme {@link #chevauchement}, sans compter la demande {@code exclue} (modification). */
    @Query("""
            select count(d) > 0 from DemandeConge d
            where d.agentId = ?1 and d.id <> ?4 and d.statut in (ht.arca.plateforme.rh.domaine.StatutConge.EN_COURS, ht.arca.plateforme.rh.domaine.StatutConge.ACCORDEE)
              and d.dateDebut <= ?3 and d.dateFin >= ?2
            """)
    boolean chevauchementHors(Long agentId, LocalDate debut, LocalDate fin, Long exclue);

    List<DemandeConge> findByAgentIdOrderByDateDebutDescIdDesc(Long agentId);

    List<DemandeConge> findByStatutOrderBySoumiseLeAscIdAsc(StatutConge statut);

    /** Demandes des entités données, ou toutes, de la plus récente à la plus ancienne. */
    @Query("select d from DemandeConge d where d.directionId in ?1 or ?2 = true order by d.soumiseLe desc, d.id desc")
    List<DemandeConge> desDirections(Collection<Long> directions, boolean toutes);

    /** Congés accordés qui couvrent au moins un jour de la période, pour les agents donnés. */
    @Query("""
            select d from DemandeConge d
            where d.statut = ht.arca.plateforme.rh.domaine.StatutConge.ACCORDEE
              and d.agentId in ?1 and d.dateDebut <= ?3 and d.dateFin >= ?2
            """)
    List<DemandeConge> accordeesSur(Collection<Long> agentIds, LocalDate du, LocalDate au);

    /** Congés accordés ou demandés qui couvrent au moins un jour de la période, pour les agents donnés. */
    @Query("""
            select d from DemandeConge d join fetch d.type
            where d.statut in (ht.arca.plateforme.rh.domaine.StatutConge.EN_COURS, ht.arca.plateforme.rh.domaine.StatutConge.ACCORDEE)
              and d.agentId in ?1 and d.dateDebut <= ?3 and d.dateFin >= ?2
            """)
    List<DemandeConge> absencesSur(Collection<Long> agentIds, LocalDate du, LocalDate au);

    /** Congés en cours ou à venir : la reprise est après ce jour. */
    List<DemandeConge> findByStatutAndDateRepriseAfterOrderByDateDebutAscIdAsc(StatutConge statut, LocalDate jour);

    /** Congés accordés dont la reprise du travail tombe ce jour-là. */
    List<DemandeConge> findByStatutAndDateReprise(StatutConge statut, LocalDate dateReprise);
}
