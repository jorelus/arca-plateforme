package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.Intervention;
import ht.arca.plateforme.patrimoine.domaine.StatutIntervention;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux demandes d'intervention. */
public interface InterventionDepot extends JpaRepository<Intervention, Long> {

    List<Intervention> findByDemandeurIdOrderByIdDesc(Long demandeurId);

    /** File de travail d'un gestionnaire : demandes de ses domaines, urgentes d'abord. */
    @Query("""
            select i from Intervention i
            where i.domaine in ?1 and i.statut in ?2
            order by case when i.statut in (ht.arca.plateforme.patrimoine.domaine.StatutIntervention.OUVERTE,
                                            ht.arca.plateforme.patrimoine.domaine.StatutIntervention.EN_COURS)
                          then 0 else 1 end,
                     i.urgente desc, i.id desc
            """)
    List<Intervention> file(Collection<Domaine> domaines, Collection<StatutIntervention> statuts);

    List<Intervention> findByBienIdOrderByIdDesc(Long bienId);
}
