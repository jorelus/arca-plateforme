package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Photo du véhicule, une seule, montrée sur sa fiche. */
@Entity
@Table(name = "photo_vehicule", schema = "vehicules")
public class PhotoVehicule extends FichierJoint {

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    protected PhotoVehicule() {
    }

    public PhotoVehicule(Long vehiculeId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.vehiculeId = vehiculeId;
    }

    public Long getVehiculeId() { return vehiculeId; }
}
