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

/** Assurance ou autre document du véhicule, avec son échéance (VEH-05). */
@Entity
@Table(name = "document_vehicule", schema = "vehicules")
public class DocumentVehicule extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeDocument type;

    @Column(length = 100)
    private String numero;

    @Column(length = 150)
    private String organisme;

    @Column(name = "date_debut")
    private LocalDate dateDebut;

    @Column(name = "date_echeance", nullable = false)
    private LocalDate dateEcheance;

    private BigDecimal montant;

    @Column(length = 500)
    private String observations;

    protected DocumentVehicule() {
    }

    public DocumentVehicule(Long vehiculeId) {
        this.vehiculeId = vehiculeId;
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public TypeDocument getType() { return type; }
    public void setType(TypeDocument type) { this.type = type; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public String getOrganisme() { return organisme; }
    public void setOrganisme(String organisme) { this.organisme = organisme; }
    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
    public LocalDate getDateEcheance() { return dateEcheance; }
    public void setDateEcheance(LocalDate dateEcheance) { this.dateEcheance = dateEcheance; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
