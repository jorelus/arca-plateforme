package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Photo ou constat joint à un accident ou une panne ; le fichier est sur le volume des pièces. */
@Entity
@Table(name = "photo_incident", schema = "vehicules")
public class PhotoIncident extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "incident_id", nullable = false)
    private Long incidentId;

    @Column(nullable = false)
    private String nom;

    @Column(name = "type_mime", nullable = false, length = 100)
    private String typeMime;

    @Column(nullable = false)
    private long taille;

    @Column(nullable = false, length = 64)
    private String empreinte;

    @Column(nullable = false, length = 500)
    private String chemin;

    protected PhotoIncident() {
    }

    public PhotoIncident(Long incidentId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        this.incidentId = incidentId;
        this.nom = nom;
        this.typeMime = typeMime;
        this.taille = taille;
        this.empreinte = empreinte;
        this.chemin = chemin;
    }

    public Long getId() { return id; }
    public Long getIncidentId() { return incidentId; }
    public String getNom() { return nom; }
    public String getTypeMime() { return typeMime; }
    public long getTaille() { return taille; }
    public String getEmpreinte() { return empreinte; }
    public String getChemin() { return chemin; }
}
