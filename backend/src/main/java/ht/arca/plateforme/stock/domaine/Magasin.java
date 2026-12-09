package ht.arca.plateforme.stock.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Magasin de fournitures (D-30 : un seul en V1, le modèle en accepte plusieurs). */
@Entity
@Table(name = "magasin", schema = "stock")
public class Magasin extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 150)
    private String libelle;

    /** Service gestionnaire du magasin : c'est lui qui borne les droits du gestionnaire (RG-05). */
    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Column(nullable = false)
    private boolean actif = true;

    protected Magasin() {
    }

    public Magasin(String code, String libelle, Long directionId) {
        this.code = code;
        this.libelle = libelle;
        this.directionId = directionId;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public Long getDirectionId() { return directionId; }
    public void setDirectionId(Long directionId) { this.directionId = directionId; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
