package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.EcartSysadec;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux écarts entre le registre et SYSADEC. */
public interface EcartSysadecDepot extends JpaRepository<EcartSysadec, Long> {

    Optional<EcartSysadec> findBySysadecIdAndStatut(String sysadecId, EcartSysadec.Statut statut);

    List<EcartSysadec> findByStatut(EcartSysadec.Statut statut);

    Page<EcartSysadec> findByStatutOrderByNatureAscDetecteLeDesc(EcartSysadec.Statut statut, Pageable page);

    long countByStatut(EcartSysadec.Statut statut);
}
