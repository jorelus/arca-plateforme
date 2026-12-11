package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.Departement;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Commune d'Haïti, avec son arrondissement et son département (lieu de naissance). Lecture seule. */
@Entity
@Table(name = "commune", schema = "rh")
public class Commune {

    @Id
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Departement departement;

    @Column(nullable = false, length = 60, updatable = false)
    private String arrondissement;

    @Column(nullable = false, length = 60, updatable = false)
    private String libelle;

    protected Commune() {
    }

    public Long getId() { return id; }
    public Departement getDepartement() { return departement; }
    public String getArrondissement() { return arrondissement; }
    public String getLibelle() { return libelle; }

    /** « Pétion-Ville (arrondissement de Port-au-Prince, Ouest) ». */
    public String decrire() {
        return libelle + " (arrondissement de " + arrondissement + ", " + departement.libelle() + ")";
    }
}
