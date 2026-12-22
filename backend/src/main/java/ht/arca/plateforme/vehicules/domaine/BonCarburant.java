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
import java.math.BigDecimal;
import java.time.LocalDate;

/** Bon de carburant d'une génératrice : gallons et montant (Orelus, 22 déc. 2026). */
@Entity
@Table(name = "bon_carburant", schema = "vehicules")
public class BonCarburant extends EntiteSuivie {

    public static final String EMIS = "EMIS";
    public static final String ANNULE = "ANNULE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String numero;

    @Column(name = "bien_id", nullable = false)
    private Long bienId;

    @Column(name = "date_bon", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Carburant carburant;

    @Column(nullable = false)
    private BigDecimal gallons;

    @Column(nullable = false)
    private BigDecimal montant;

    @Column(length = 150)
    private String station;

    @Column(name = "retire_par", length = 150)
    private String retirePar;

    @Column(length = 500)
    private String observations;

    @Column(nullable = false, length = 10)
    private String statut = EMIS;

    @Column(name = "motif_annulation", length = 500)
    private String motifAnnulation;

    protected BonCarburant() {
    }

    public BonCarburant(String numero) {
        this.numero = numero;
    }

    public void annuler(String motif) {
        this.statut = ANNULE;
        this.motifAnnulation = motif;
    }

    public Long getId() { return id; }
    public String getNumero() { return numero; }
    public Long getBienId() { return bienId; }
    public void setBienId(Long bienId) { this.bienId = bienId; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public Carburant getCarburant() { return carburant; }
    public void setCarburant(Carburant carburant) { this.carburant = carburant; }
    public BigDecimal getGallons() { return gallons; }
    public void setGallons(BigDecimal gallons) { this.gallons = gallons; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    public String getStation() { return station; }
    public void setStation(String station) { this.station = station; }
    public String getRetirePar() { return retirePar; }
    public void setRetirePar(String retirePar) { this.retirePar = retirePar; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
    public boolean isAnnule() { return ANNULE.equals(statut); }
    public String getStatut() { return statut; }
    public String getMotifAnnulation() { return motifAnnulation; }
}
