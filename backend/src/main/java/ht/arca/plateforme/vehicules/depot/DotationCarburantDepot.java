package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Dotations mensuelles de bons de carburant. */
public interface DotationCarburantDepot extends JpaRepository<DotationCarburant, Long> {

    List<DotationCarburant> findByMois(LocalDate mois);

    /** Dotations remises pendant la période ; celles qui restent à remettre ne comptent pas. */
    List<DotationCarburant> findByDateRemiseBetween(LocalDate du, LocalDate au);

    List<DotationCarburant> findByMoisGreaterThanEqualAndDirectionIdIsNotNullOrderByMoisDescIdDesc(LocalDate mois);

    List<DotationCarburant> findByMoisGreaterThanEqualAndAgentIdOrderByMoisDesc(LocalDate mois, Long agentId);

    /** Vrai si ce bénéficiaire a déjà une dotation pour ce mois. */
    @Query("""
            select count(d) > 0 from DotationCarburant d
            where d.mois = ?1 and (d.directionId = ?2 or d.agentId = ?3 or lower(d.membreConseil) = lower(?4))
            """)
    boolean dejaDotee(LocalDate mois, Long directionId, Long agentId, String membreConseil);

    /** Vrai si ce bénéficiaire a déjà, pour ce mois, une dotation encore modifiable : pas encore signée. */
    @Query("""
            select count(d) > 0 from DotationCarburant d
            where d.mois = ?1 and d.signee = false and (d.directionId = ?2 or d.agentId = ?3 or lower(d.membreConseil) = lower(?4))
            """)
    boolean dotationEnCours(LocalDate mois, Long directionId, Long agentId, String membreConseil);

    /** Bons effectivement remis aux entités, toutes périodes confondues. */
    @Query("""
            select new ht.arca.plateforme.vehicules.depot.TotalBons(d.directionId, key(c), sum(value(c)))
            from DotationCarburant d join d.coupures c
            where d.directionId is not null and d.dateRemise is not null
            group by d.directionId, key(c)
            """)
    List<TotalBons> remisAuxEntites();
}
