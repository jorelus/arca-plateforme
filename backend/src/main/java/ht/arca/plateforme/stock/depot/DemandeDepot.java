package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Demande;
import ht.arca.plateforme.stock.domaine.StatutDemande;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Accès aux demandes de fournitures. */
public interface DemandeDepot extends JpaRepository<Demande, Long> {

    /** Demande verrouillée : deux gestionnaires ne peuvent pas la servir en même temps. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Demande d where d.id = ?1")
    Optional<Demande> verrouiller(Long id);

    /**
     * Demandes visibles par un agent : les siennes, celles des directions qu'il valide ou consulte,
     * celles des magasins qu'il gère. Une liste vide ne couvre rien ; {@code toutes} lève le filtre.
     */
    @Query("""
            select d from Demande d
            where (?1 = true
                   or d.demandeurId = ?2
                   or d.directionId in ?3
                   or d.magasin.id in ?4)
              and d.statut in ?5
              and (?6 is null or d.directionId = ?6)
            order by d.soumiseLe desc, d.id desc
            """)
    Page<Demande> visibles(boolean toutes, Long agentId, Collection<Long> directions, Collection<Long> magasins,
                           Collection<StatutDemande> statuts, Long directionId, Pageable page);

    /** Demandes faites par un agent, selon leur statut. */
    @Query("""
            select d from Demande d
            where d.demandeurId = ?1 and d.statut in ?2
            order by d.soumiseLe desc, d.id desc
            """)
    Page<Demande> duDemandeur(Long agentId, Collection<StatutDemande> statuts, Pageable page);

    /** Demandes qui attendent l'agent, comme chef de service ou comme directeur. */
    @Query("""
            select d from Demande d
            where d.demandeurId <> ?5
              and ((d.statut = ht.arca.plateforme.stock.domaine.StatutDemande.SOUMISE
                    and (?1 = true or d.directionId in ?2))
                or (d.statut = ht.arca.plateforme.stock.domaine.StatutDemande.VALIDEE_CHEF
                    and (?3 = true or d.directionId in ?4))
                or (d.statut = ht.arca.plateforme.stock.domaine.StatutDemande.VALIDEE_DIRECTION
                    and (?3 = true or d.magasin.id in ?6)))
            order by d.soumiseLe, d.id
            """)
    Page<Demande> aValider(boolean chefPartout, Collection<Long> servicesChef, boolean directeurPartout,
                           Collection<Long> directionsDirecteur, Long agentId, Collection<Long> magasinsDirecteur,
                           Pageable page);

    /** Demandes validées, servies en partie ou pas encore, de la plus ancienne à la plus récente. */
    @Query("""
            select d from Demande d
            where d.statut in (ht.arca.plateforme.stock.domaine.StatutDemande.VALIDEE,
                               ht.arca.plateforme.stock.domaine.StatutDemande.PARTIELLEMENT_SERVIE)
              and (?1 = true or d.magasin.id in ?2)
            order by d.soumiseLe, d.id
            """)
    Page<Demande> aServir(boolean partout, Collection<Long> magasins, Pageable page);
}
