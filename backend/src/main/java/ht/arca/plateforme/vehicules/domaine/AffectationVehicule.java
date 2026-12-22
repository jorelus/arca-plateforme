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

/** Affectation durable d'un véhicule à un agent ou à une entité (VEH-02) ; une seule en cours. */
@Entity
@Table(name = "affectation_vehicule", schema = "vehicules")
public class AffectationVehicule extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_beneficiaire", nullable = false, length = 10)
    private TypeAffectataire typeBeneficiaire;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(name = "direction_id")
    private Long directionId;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(length = 500)
    private String observations;

    @Column(name = "observations_fin", length = 500)
    private String observationsFin;

    protected AffectationVehicule() {
    }

    public AffectationVehicule(Long vehiculeId, TypeAffectataire typeBeneficiaire, Long agentId,
                               Long directionId, LocalDate dateDebut, String observations) {
        this.vehiculeId = vehiculeId;
        this.typeBeneficiaire = typeBeneficiaire;
        this.agentId = agentId;
        this.directionId = directionId;
        this.dateDebut = dateDebut;
        this.observations = observations;
    }

    public void clore(LocalDate fin, String observations) {
        this.dateFin = fin;
        this.observationsFin = observations;
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public TypeAffectataire getTypeBeneficiaire() { return typeBeneficiaire; }
    public Long getAgentId() { return agentId; }
    public Long getDirectionId() { return directionId; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public String getObservations() { return observations; }
    public String getObservationsFin() { return observationsFin; }
}
