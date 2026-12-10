package ht.arca.plateforme.patrimoine.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Catégorie de biens (INF-11) ; son code sert de préfixe aux numéros générés. */
@Entity
@Table(name = "categorie", schema = "patrimoine")
public class Categorie extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 10)
    private String code;

    @Column(nullable = false, length = 100)
    private String libelle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Domaine domaine;

    @Column(name = "champs_informatiques", nullable = false)
    private boolean champsInformatiques;

    @Column(nullable = false)
    private boolean actif = true;

    protected Categorie() {
    }

    public Categorie(String code, String libelle, Domaine domaine, boolean champsInformatiques) {
        this.code = code;
        this.libelle = libelle;
        this.domaine = domaine;
        this.champsInformatiques = champsInformatiques;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public Domaine getDomaine() { return domaine; }
    public boolean isChampsInformatiques() { return champsInformatiques; }
    public void setChampsInformatiques(boolean champsInformatiques) { this.champsInformatiques = champsInformatiques; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
