package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Papier de la réception d'un véhicule : procès-verbal, bon de livraison, acte de don. */
@Entity
@Table(name = "fichier_reception", schema = "vehicules")
public class FichierReception extends FichierJoint {

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    protected FichierReception() {
    }

    public FichierReception(Long vehiculeId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.vehiculeId = vehiculeId;
    }

    public Long getVehiculeId() { return vehiculeId; }
}
