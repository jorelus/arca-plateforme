package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Banque;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès à la liste des banques. */
public interface BanqueDepot extends JpaRepository<Banque, String> {

    List<Banque> findByActifTrueOrderByLibelleAsc();
}
