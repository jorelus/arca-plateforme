package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.ImportSysadec;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux lots de comparaison avec SYSADEC. */
public interface ImportSysadecDepot extends JpaRepository<ImportSysadec, Long> {

    List<ImportSysadec> findTop20ByOrderByDebutDesc();
}
