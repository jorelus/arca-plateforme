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

/** Entretien ou réparation (VEH-04) ; le garage fixe le prochain (D-45). */
@Entity
@Table(name = "entretien_vehicule", schema = "vehicules")
public class EntretienVehicule extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeEntretien type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutEntretien statut;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin_prevue")
    private LocalDate dateFinPrevue;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(length = 150)
    private String garage;

    @Column(nullable = false, length = 2000)
    private String travaux;

    private Integer kilometrage;

    private BigDecimal cout;

    @Column(name = "prochain_kilometrage")
    private Integer prochainKilometrage;

    @Column(name = "prochaine_date")
    private LocalDate prochaineDate;

    protected EntretienVehicule() {
    }

    public EntretienVehicule(Long vehiculeId) {
        this.vehiculeId = vehiculeId;
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public TypeEntretien getType() { return type; }
    public void setType(TypeEntretien type) { this.type = type; }
    public StatutEntretien getStatut() { return statut; }
    public void setStatut(StatutEntretien statut) { this.statut = statut; }
    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
    public LocalDate getDateFinPrevue() { return dateFinPrevue; }
    public void setDateFinPrevue(LocalDate dateFinPrevue) { this.dateFinPrevue = dateFinPrevue; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public String getGarage() { return garage; }
    public void setGarage(String garage) { this.garage = garage; }
    public String getTravaux() { return travaux; }
    public void setTravaux(String travaux) { this.travaux = travaux; }
    public Integer getKilometrage() { return kilometrage; }
    public void setKilometrage(Integer kilometrage) { this.kilometrage = kilometrage; }
    public BigDecimal getCout() { return cout; }
    public void setCout(BigDecimal cout) { this.cout = cout; }
    public Integer getProchainKilometrage() { return prochainKilometrage; }
    public void setProchainKilometrage(Integer prochainKilometrage) { this.prochainKilometrage = prochainKilometrage; }
    public LocalDate getProchaineDate() { return prochaineDate; }
    public void setProchaineDate(LocalDate prochaineDate) { this.prochaineDate = prochaineDate; }
}
