package ht.arca.plateforme.patrimoine.domaine;

import ht.arca.plateforme.socle.domaine.FichierFacture;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Facture d'un bien, d'une licence ou d'une maintenance : un seul des trois est renseigné. */
@Entity
@Table(name = "facture", schema = "patrimoine")
public class FacturePatrimoine extends FichierFacture {

    @Column(name = "bien_id", updatable = false) private Long bienId;
    @Column(name = "licence_id", updatable = false) private Long licenceId;
    @Column(name = "maintenance_id", updatable = false) private Long maintenanceId;

    protected FacturePatrimoine() {
    }

    public FacturePatrimoine(ObjetFacture objet, Long objetId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        switch (objet) {
            case BIEN -> this.bienId = objetId;
            case LICENCE -> this.licenceId = objetId;
            case MAINTENANCE -> this.maintenanceId = objetId;
        }
    }

    public Long getObjetId() {
        return bienId != null ? bienId : licenceId != null ? licenceId : maintenanceId;
    }
}
