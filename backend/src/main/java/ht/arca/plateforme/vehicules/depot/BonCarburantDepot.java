package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Bons de carburant remis pour les véhicules et les génératrices. */
public interface BonCarburantDepot extends JpaRepository<BonCarburant, Long> {

    /** Bons de la période, au besoin pour une seule génératrice ou un seul véhicule. */
    @Query("""
            select b from BonCarburant b
            where b.date between ?1 and ?2 and (?3 is null or b.bienId = ?3) and (?4 is null or b.vehiculeId = ?4)
            order by b.date desc, b.id desc
            """)
    List<BonCarburant> entre(LocalDate du, LocalDate au, Long bienId, Long vehiculeId);

    /** Bons d'un véhicule dont le chauffeur n'a pas encore rapporté les gallons et le kilométrage. */
    @Query("""
            select b from BonCarburant b
            where b.vehiculeId = ?1 and b.statut = 'EMIS' and (b.gallons is null or b.kilometrage is null)
            order by b.date, b.id
            """)
    List<BonCarburant> retoursAttendus(Long vehiculeId);

    /** Bons remis à cet agent, du plus récent au plus ancien, dont la réception n'est pas signée. */
    @Query("select b from BonCarburant b where b.retireParId = ?1 and b.statut = 'EMIS' and b.signee = false order by b.date desc, b.id desc")
    List<BonCarburant> aConfirmer(Long agentId);

    /** Bons que les entités ont donnés pour leurs véhicules, bons annulés exclus, toutes périodes confondues. */
    @Query("""
            select new ht.arca.plateforme.vehicules.depot.TotalBons(b.directionId, key(c), sum(value(c)))
            from BonCarburant b join b.coupures c
            where b.directionId is not null and b.statut = 'EMIS'
            group by b.directionId, key(c)
            """)
    List<TotalBons> donnesParLesEntites();

    /** Bons des génératrices, annulés compris. */
    List<BonCarburant> findByBienIdIsNotNull();

    /** Carburant sorti de la réserve depuis le début, bons annulés exclus. */
    @Query("""
            select new ht.arca.plateforme.vehicules.depot.TotalReserve(sum(b.gallons), sum(b.montant))
            from BonCarburant b where b.deReserve = true and b.statut = 'EMIS' and b.carburant = ?1
            """)
    TotalReserve sortiesDeReserve(Carburant carburant);

    /** Gallons sortis de la réserve pendant la période, vers les véhicules et les génératrices ; vide (null) sans sortie. */
    @Query("""
            select sum(b.gallons) from BonCarburant b
            where b.deReserve = true and b.statut = 'EMIS' and b.carburant = ?1 and b.date between ?2 and ?3
            """)
    BigDecimal gallonsSortis(Carburant carburant, LocalDate du, LocalDate au);

    /** Pleins des véhicules payés sans bons, annulés compris. */
    List<BonCarburant> findByAchatDirectTrue();
}
