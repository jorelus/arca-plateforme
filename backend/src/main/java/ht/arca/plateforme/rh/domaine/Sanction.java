package ht.arca.plateforme.rh.domaine;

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

/** Sanction disciplinaire inscrite au dossier d'un agent. */
@Entity
@Table(name = "sanction", schema = "rh")
public class Sanction extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TypeSanction type;

    @Column(name = "date_decision", nullable = false)
    private LocalDate dateDecision;

    @Column(name = "date_notification")
    private LocalDate dateNotification;

    @Column(nullable = false, length = 1000)
    private String motif;

    @Column(name = "date_debut")
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(name = "jours_retenus")
    private Integer joursRetenus;

    @Column(length = 150)
    private String autorite;

    @Column(length = 150)
    private String acte;

    @Column(length = 500)
    private String recours;

    protected Sanction() {
    }

    public Sanction(Long agentId) {
        this.agentId = agentId;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public TypeSanction getType() { return type; }
    public void setType(TypeSanction type) { this.type = type; }
    public LocalDate getDateDecision() { return dateDecision; }
    public void setDateDecision(LocalDate dateDecision) { this.dateDecision = dateDecision; }
    public LocalDate getDateNotification() { return dateNotification; }
    public void setDateNotification(LocalDate dateNotification) { this.dateNotification = dateNotification; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public Integer getJoursRetenus() { return joursRetenus; }
    public void setJoursRetenus(Integer joursRetenus) { this.joursRetenus = joursRetenus; }
    public String getAutorite() { return autorite; }
    public void setAutorite(String autorite) { this.autorite = autorite; }
    public String getActe() { return acte; }
    public void setActe(String acte) { this.acte = acte; }
    public String getRecours() { return recours; }
    public void setRecours(String recours) { this.recours = recours; }
}
