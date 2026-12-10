package ht.arca.plateforme.patrimoine.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Logiciel suivi par le service informatique (INF-03). */
@Entity
@Table(name = "logiciel", schema = "patrimoine")
public class Logiciel extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String nom;

    @Column(length = 150)
    private String editeur;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private boolean actif = true;

    protected Logiciel() {
    }

    public Logiciel(String nom) {
        this.nom = nom;
    }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getEditeur() { return editeur; }
    public void setEditeur(String editeur) { this.editeur = editeur; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
