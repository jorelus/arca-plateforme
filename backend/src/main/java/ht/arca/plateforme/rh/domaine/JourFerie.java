package ht.arca.plateforme.rh.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** Jour férié, exclu du décompte des jours ouvrables. */
@Entity
@Table(name = "jour_ferie", schema = "rh")
public class JourFerie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private LocalDate date;

    @Column(nullable = false, length = 100)
    private String libelle;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    @Column(name = "cree_par")
    private Long creePar;

    protected JourFerie() {
    }

    public JourFerie(LocalDate date, String libelle, Long creePar) {
        this.date = date;
        this.libelle = libelle;
        this.creePar = creePar;
    }

    public Long getId() { return id; }
    public LocalDate getDate() { return date; }
    public String getLibelle() { return libelle; }

    /** Corrige la date ou le nom de la fête (paramètres des congés). */
    public void modifier(LocalDate date, String libelle) {
        this.date = date;
        this.libelle = libelle;
    }
}
