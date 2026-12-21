package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Droit d'un agent pour un exercice et un type de congé à solde. Les jours pris se calculent. */
@Entity
@Table(name = "solde_conge", schema = "rh")
public class SoldeConge extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false)
    private Long agentId;

    @Column(name = "type_conge_id", nullable = false)
    private Long typeCongeId;

    @Column(nullable = false)
    private int exercice;

    @Column(name = "jours_acquis", nullable = false)
    private int joursAcquis;

    @Column(name = "jours_report", nullable = false)
    private int joursReport;

    /** Jours déjà pris dans l'exercice avant SIGA (reprise des soldes), déduits comme des congés accordés. */
    @Column(name = "jours_pris_hors_siga", nullable = false)
    private int joursPrisHorsSiga;

    @Column(length = 500)
    private String observations;

    protected SoldeConge() {
    }

    public SoldeConge(Long agentId, Long typeCongeId, int exercice, int joursAcquis) {
        this.agentId = agentId;
        this.typeCongeId = typeCongeId;
        this.exercice = exercice;
        this.joursAcquis = joursAcquis;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public Long getTypeCongeId() { return typeCongeId; }
    public int getExercice() { return exercice; }
    public int getJoursAcquis() { return joursAcquis; }
    public void setJoursAcquis(int joursAcquis) { this.joursAcquis = joursAcquis; }
    public int getJoursReport() { return joursReport; }
    public void setJoursReport(int joursReport) { this.joursReport = joursReport; }
    public int getJoursPrisHorsSiga() { return joursPrisHorsSiga; }
    public void setJoursPrisHorsSiga(int jours) { this.joursPrisHorsSiga = jours; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
