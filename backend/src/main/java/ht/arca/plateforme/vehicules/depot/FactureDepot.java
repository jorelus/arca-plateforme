package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.Facture;
import ht.arca.plateforme.vehicules.domaine.NatureAchat;
import org.springframework.data.jpa.repository.JpaRepository;

/** Factures jointes aux achats, hors réparations. */
public interface FactureDepot extends JpaRepository<Facture, Long> {

    /** Nombre de factures d'un achat : il ne se supprime plus dès qu'il en a une. */
    long countByNatureAndObjetId(NatureAchat nature, Long objetId);
}
