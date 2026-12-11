package ht.arca.plateforme.rh.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Banque agréée par la BRH, pour le compte bancaire de l'agent. Lecture seule. */
@Entity
@Table(name = "banque", schema = "rh")
public class Banque {

    @Id
    @Column(length = 20)
    private String code;

    @Column(nullable = false, length = 150, updatable = false)
    private String libelle;

    @Column(nullable = false, updatable = false)
    private boolean actif;

    protected Banque() {
    }

    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public boolean isActif() { return actif; }
}
