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
import java.math.BigDecimal;
import java.time.LocalDate;

/** Maintenance d'un bien (INF-06) : entretien ou réparation, par le service ou un prestataire. */
@Entity
@Table(name = "maintenance", schema = "patrimoine")
public class Maintenance extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bien_id", nullable = false) private Long bienId;
    @Column(name = "intervention_id") private Long interventionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NatureMaintenance nature;

    @Column(name = "date_debut", nullable = false) private LocalDate dateDebut;
    @Column(name = "date_fin") private LocalDate dateFin;
    @Column(length = 150) private String prestataire;
    @Column(nullable = false, length = 2000) private String description;
    @Column(precision = 14, scale = 2) private BigDecimal cout;

    protected Maintenance() {
    }

    public Maintenance(Long bienId, Long interventionId, NatureMaintenance nature, LocalDate dateDebut, String description) {
        this.bienId = bienId;
        this.interventionId = interventionId;
        this.nature = nature;
        this.dateDebut = dateDebut;
        this.description = description;
    }

    public Long getId() { return id; }
    public Long getBienId() { return bienId; }
    public Long getInterventionId() { return interventionId; }
    public NatureMaintenance getNature() { return nature; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public String getPrestataire() { return prestataire; }
    public void setPrestataire(String prestataire) { this.prestataire = prestataire; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getCout() { return cout; }
    public void setCout(BigDecimal cout) { this.cout = cout; }
}
