package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Relevé du compteur d'un véhicule (VEH-08, D-48). */
@Entity
@Table(name = "releve_kilometrage", schema = "vehicules")
public class ReleveKilometrage extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Column(name = "date_releve", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private int kilometrage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrigineReleve origine;

    @Column(length = 500)
    private String motif;

    protected ReleveKilometrage() {
    }

    public ReleveKilometrage(Long vehiculeId, LocalDate date,
                             int kilometrage, OrigineReleve origine, String motif) {
        this.vehiculeId = vehiculeId;
        this.date = date;
        this.kilometrage = kilometrage;
        this.origine = origine;
        this.motif = motif;
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public LocalDate getDate() { return date; }
    public int getKilometrage() { return kilometrage; }
    public OrigineReleve getOrigine() { return origine; }
    public String getMotif() { return motif; }
}
