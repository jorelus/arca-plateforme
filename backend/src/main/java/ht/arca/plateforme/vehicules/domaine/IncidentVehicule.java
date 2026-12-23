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

/** Accident ou panne d'un véhicule ; ouvert tant que la logistique ne l'a pas clos. */
@Entity
@Table(name = "incident_vehicule", schema = "vehicules")
public class IncidentVehicule extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeIncident type;

    @Column(name = "date_incident", nullable = false)
    private LocalDate date;

    @Column(length = 200)
    private String lieu;

    @Column(name = "conducteur_id")
    private Long conducteurId;

    @Column(name = "conducteur_nom", length = 150)
    private String conducteurNom;

    @Column(nullable = false, length = 2000)
    private String circonstances;

    @Column(length = 2000)
    private String degats;

    @Column(length = 500)
    private String tiers;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AssuranceIncident assurance;

    @Column(name = "declaree_le")
    private LocalDate declareeLe;

    @Column(name = "reference_assurance", length = 100)
    private String referenceAssurance;

    private BigDecimal indemnite;

    private BigDecimal cout;

    @Column(name = "entretien_id")
    private Long entretienId;

    @Column(length = 1000)
    private String suite;

    @Column(name = "clos_le")
    private LocalDate closLe;

    protected IncidentVehicule() {
    }

    public IncidentVehicule(Long vehiculeId) {
        this.vehiculeId = vehiculeId;
    }

    public void clore(String suite, LocalDate jour) {
        this.suite = suite;
        this.closLe = jour;
    }

    public void rouvrir() {
        clore(null, null);
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public TypeIncident getType() { return type; }
    public void setType(TypeIncident type) { this.type = type; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public String getLieu() { return lieu; }
    public void setLieu(String lieu) { this.lieu = lieu; }
    public Long getConducteurId() { return conducteurId; }
    public void setConducteurId(Long conducteurId) { this.conducteurId = conducteurId; }
    public String getConducteurNom() { return conducteurNom; }
    public void setConducteurNom(String conducteurNom) { this.conducteurNom = conducteurNom; }
    public String getCirconstances() { return circonstances; }
    public void setCirconstances(String circonstances) { this.circonstances = circonstances; }
    public String getDegats() { return degats; }
    public void setDegats(String degats) { this.degats = degats; }
    public String getTiers() { return tiers; }
    public void setTiers(String tiers) { this.tiers = tiers; }
    public AssuranceIncident getAssurance() { return assurance; }
    public void setAssurance(AssuranceIncident assurance) { this.assurance = assurance; }
    public LocalDate getDeclareeLe() { return declareeLe; }
    public void setDeclareeLe(LocalDate declareeLe) { this.declareeLe = declareeLe; }
    public String getReferenceAssurance() { return referenceAssurance; }
    public void setReferenceAssurance(String referenceAssurance) { this.referenceAssurance = referenceAssurance; }
    public BigDecimal getIndemnite() { return indemnite; }
    public void setIndemnite(BigDecimal indemnite) { this.indemnite = indemnite; }
    public BigDecimal getCout() { return cout; }
    public void setCout(BigDecimal cout) { this.cout = cout; }
    public Long getEntretienId() { return entretienId; }
    public void setEntretienId(Long entretienId) { this.entretienId = entretienId; }
    public String getSuite() { return suite; }
    public LocalDate getClosLe() { return closLe; }
}
