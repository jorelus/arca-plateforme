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
import java.time.LocalDate;

/**
 * Affectation d'un bien à un agent, à une entité ou à un lieu (INF-02, RG-25). Une seule est en
 * cours par bien (RG-22) ; les affectations closes forment l'historique.
 */
@Entity
@Table(name = "affectation", schema = "patrimoine")
public class Affectation extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bien_id", nullable = false)
    private Long bienId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_beneficiaire", nullable = false, length = 10)
    private TypeBeneficiaire typeBeneficiaire;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(name = "direction_id")
    private Long directionId;

    @Column(name = "lieu_id")
    private Long lieuId;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(length = 500)
    private String observations;

    @Column(name = "observations_fin", length = 500)
    private String observationsFin;

    protected Affectation() {
    }

    public Affectation(Long bienId, TypeBeneficiaire type, Long beneficiaireId, LocalDate dateDebut, String observations) {
        this.bienId = bienId;
        this.typeBeneficiaire = type;
        switch (type) {
            case AGENT -> this.agentId = beneficiaireId;
            case DIRECTION -> this.directionId = beneficiaireId;
            case LIEU -> this.lieuId = beneficiaireId;
        }
        this.dateDebut = dateDebut;
        this.observations = observations;
    }

    public boolean estEnCours() {
        return dateFin == null;
    }

    public void clore(LocalDate date, String observations) {
        this.dateFin = date;
        this.observationsFin = observations;
    }

    public Long getId() { return id; }
    public Long getBienId() { return bienId; }
    public TypeBeneficiaire getTypeBeneficiaire() { return typeBeneficiaire; }
    public Long getAgentId() { return agentId; }
    public Long getDirectionId() { return directionId; }
    public Long getLieuId() { return lieuId; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public String getObservations() { return observations; }
    public String getObservationsFin() { return observationsFin; }
}
