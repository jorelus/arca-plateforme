package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Photo ou constat joint à un accident ou une panne. */
@Entity
@Table(name = "photo_incident", schema = "vehicules")
public class PhotoIncident extends FichierJoint {

    @Column(name = "incident_id", nullable = false)
    private Long incidentId;

    protected PhotoIncident() {
    }

    public PhotoIncident(Long incidentId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.incidentId = incidentId;
    }

    public Long getIncidentId() { return incidentId; }
}
