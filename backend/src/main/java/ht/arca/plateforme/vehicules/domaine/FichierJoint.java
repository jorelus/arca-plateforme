package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;

/** Photo ou PDF joint à un dossier du parc ; le fichier est sur le volume des pièces. */
@MappedSuperclass
public abstract class FichierJoint extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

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

    protected FichierJoint() {
    }

    protected FichierJoint(String nom, String typeMime, long taille, String empreinte, String chemin) {
        this.nom = nom;
        this.typeMime = typeMime;
        this.taille = taille;
        this.empreinte = empreinte;
        this.chemin = chemin;
    }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public String getTypeMime() { return typeMime; }
    public long getTaille() { return taille; }
    public String getEmpreinte() { return empreinte; }
    public String getChemin() { return chemin; }
}
