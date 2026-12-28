package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.vehicules.depot.FactureDepot;
import ht.arca.plateforme.vehicules.domaine.FichierJoint;
import ht.arca.plateforme.vehicules.domaine.NatureAchat;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Une facture enregistrée se garde (Orelus, 28 déc. 2026) : elle ne se retire que le jour même, pour corriger une erreur. */
@Component
public class ConservationFactures {

    private final FactureDepot depot;
    private final DroitsService droits;
    private final ZoneId fuseau;

    public ConservationFactures(FactureDepot depot, DroitsService droits, @Value("${arca.fuseau-affichage}") String fuseau) {
        this.depot = depot;
        this.droits = droits;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** Vrai le jour de l'ajout, à l'heure d'Haïti. */
    public boolean retirable(FichierJoint f) {
        return f.getCreeLe().atZone(fuseau).toLocalDate().equals(droits.aujourdhui());
    }

    /** Avant de retirer une facture. */
    void exigerRetirable(FichierJoint f) {
        if (!retirable(f)) {
            throw new ErreurMetier("FACTURE_CONSERVEE", "Une facture ne se retire que le jour où elle est ajoutée. Vous pouvez en ajouter une autre.");
        }
    }

    /** Avant de supprimer un achat. */
    void exigerSansFacture(NatureAchat nature, Long objetId) {
        if (depot.countByNatureAndObjetId(nature, objetId) > 0) {
            throw new ErreurMetier("FACTURE_ENREGISTREE", "Une facture est enregistrée pour cet achat : il ne se supprime plus.");
        }
    }
}
