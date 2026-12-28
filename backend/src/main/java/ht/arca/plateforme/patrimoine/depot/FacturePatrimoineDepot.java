package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.FacturePatrimoine;
import ht.arca.plateforme.patrimoine.domaine.ObjetFacture;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacturePatrimoineDepot extends JpaRepository<FacturePatrimoine, Long> {

    List<FacturePatrimoine> findByBienIdInAndRetireeLeIsNullOrderById(Collection<Long> ids);

    List<FacturePatrimoine> findByLicenceIdInAndRetireeLeIsNullOrderById(Collection<Long> ids);

    List<FacturePatrimoine> findByMaintenanceIdInAndRetireeLeIsNullOrderById(Collection<Long> ids);

    default List<FacturePatrimoine> des(ObjetFacture objet, Collection<Long> ids) {
        return switch (objet) {
            case BIEN -> findByBienIdInAndRetireeLeIsNullOrderById(ids);
            case LICENCE -> findByLicenceIdInAndRetireeLeIsNullOrderById(ids);
            case MAINTENANCE -> findByMaintenanceIdInAndRetireeLeIsNullOrderById(ids);
        };
    }
}
