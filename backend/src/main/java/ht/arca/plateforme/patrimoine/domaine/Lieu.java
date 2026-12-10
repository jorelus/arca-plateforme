package ht.arca.plateforme.patrimoine.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Lieu où se trouve un bien ou auquel il est affecté (bureau, salle, entrepôt). */
@Entity
@Table(name = "lieu", schema = "patrimoine")
public class Lieu extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 150)
    private String libelle;

    @Column(length = 100)
    private String batiment;

    @Column(length = 30)
    private String etage;

    /** Entité qui occupe le lieu, facultative. */
    @Column(name = "direction_id")
    private Long directionId;

    @Column(nullable = false)
    private boolean actif = true;

    protected Lieu() {
    }

    public Lieu(String libelle) {
        this.libelle = libelle;
    }

    public Long getId() { return id; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getBatiment() { return batiment; }
    public void setBatiment(String batiment) { this.batiment = batiment; }
    public String getEtage() { return etage; }
    public void setEtage(String etage) { this.etage = etage; }
    public Long getDirectionId() { return directionId; }
    public void setDirectionId(Long directionId) { this.directionId = directionId; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
