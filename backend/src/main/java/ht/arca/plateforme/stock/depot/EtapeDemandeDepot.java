package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.EtapeDemande;
import org.springframework.data.jpa.repository.JpaRepository;

/** Étapes des demandes ; celles de service se signent à la réception. */
public interface EtapeDemandeDepot extends JpaRepository<EtapeDemande, Long> {
}
