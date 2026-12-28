package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.FactureEntree;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Factures des livraisons ; une facture retirée reste en base. */
public interface FactureEntreeDepot extends JpaRepository<FactureEntree, Long> {

    List<FactureEntree> findByEntreeIdInAndRetireeLeIsNullOrderById(Collection<Long> entreeIds);

    Optional<FactureEntree> findByIdAndEntreeIdAndRetireeLeIsNull(Long id, Long entreeId);
}
