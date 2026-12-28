package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Demandes de véhicule et missions. */
public interface DemandeVehiculeDepot extends JpaRepository<DemandeVehicule, Long> {

    /** Lit la demande en la verrouillant : deux décisions ne se croisent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DemandeVehicule d where d.id = ?1")
    Optional<DemandeVehicule> verrouiller(Long id);

    /** Demandes faites par un agent. */
    @Query("select d from DemandeVehicule d where d.demandeurId = ?1 order by d.depart desc, d.id desc")
    Page<DemandeVehicule> duDemandeur(Long demandeurId, Pageable page);

    /** À valider par l'agent : sa direction d'abord, puis la validation finale s'il la donne ; jamais les siennes. */
    @Query("""
            select d from DemandeVehicule d
            where d.demandeurId <> ?1
              and ((d.statut = ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule.SOUMISE and (?2 = true or d.directionId in ?3))
                   or (?4 = true and d.statut = ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule.VALIDEE_DIRECTION))
            order by d.depart, d.id
            """)
    Page<DemandeVehicule> aValider(Long moi, boolean toutes, Collection<Long> directions, boolean validationFinale,
                                   Pageable page);

    Page<DemandeVehicule> findByStatutOrderByDepartAscIdAsc(StatutDemandeVehicule statut, Pageable page);

    List<DemandeVehicule> findByStatutOrderByDepartAscIdAsc(StatutDemandeVehicule statut);

    /** Demandes visibles : toutes pour qui voit le parc, sinon les siennes et celles de sa direction. */
    @Query("""
            select d from DemandeVehicule d
            where (?1 = true or d.demandeurId = ?2 or d.directionId in ?3)
              and (?4 is null or d.statut = ?4)
            order by d.depart desc, d.id desc
            """)
    Page<DemandeVehicule> visibles(boolean toutes, Long moi, Collection<Long> directions, StatutDemandeVehicule statut,
                                   Pageable page);

    /** Missions du véhicule qui occupent la période ; un retour en retard l'occupe jusqu'à maintenant. */
    @Query("""
            select d from DemandeVehicule d
            where d.statut = ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule.ATTRIBUEE and d.vehiculeId = ?1
              and d.depart < ?3 and (d.retour > ?2 or ?4 > ?2)
            order by d.depart
            """)
    List<DemandeVehicule> occupantVehicule(Long vehiculeId, Instant du, Instant au, Instant maintenant);

    /** Missions d'un chauffeur qui chevauchent la période demandée. */
    @Query("""
            select d from DemandeVehicule d
            where d.statut = ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule.ATTRIBUEE and d.conducteurId = ?1
              and d.depart < ?3 and (d.retour > ?2 or ?4 > ?2)
            order by d.depart
            """)
    List<DemandeVehicule> occupantConducteur(Long conducteurId, Instant du, Instant au, Instant maintenant);

    List<DemandeVehicule> findByVehiculeIdAndStatut(Long vehiculeId, StatutDemandeVehicule statut);

    /** Missions d'un véhicule, pour l'historique de sa fiche. */
    @Query("""
            select d from DemandeVehicule d
            where d.vehiculeId = ?1 and d.statut in (ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule.ATTRIBUEE,
                                                      ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule.CLOTUREE)
            order by d.depart desc, d.id desc
            """)
    List<DemandeVehicule> missionsDuVehicule(Long vehiculeId, Pageable page);

    /** Missions terminées pendant la période, début compris, fin exclue. */
    List<DemandeVehicule> findByStatutAndRetourEffectifGreaterThanEqualAndRetourEffectifLessThan(StatutDemandeVehicule statut,
                                                                                                Instant du, Instant au);

    List<DemandeVehicule> findByConducteurIdAndStatutOrderByDepart(Long conducteurId, StatutDemandeVehicule statut);

    /** Agents qui ont conduit ou vont conduire une mission. */
    @Query("select distinct d.conducteurId from DemandeVehicule d where d.conducteurId is not null")
    List<Long> conducteurs();
}
