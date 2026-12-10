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

/** Période de service d'un agent (carrière : contractuel, fonctionnaire), base de l'ancienneté. */
@Entity
@Table(name = "periode_service", schema = "rh")
public class PeriodeService extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut_emploi", nullable = false, length = 20)
    private StatutEmploi statutEmploi;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(length = 150)
    private String poste;

    @Column(name = "direction_id")
    private Long directionId;

    @Column(length = 150)
    private String acte;

    @Column(length = 500)
    private String observations;

    protected PeriodeService() {
    }

    public PeriodeService(Long agentId, StatutEmploi statutEmploi, LocalDate dateDebut) {
        this.agentId = agentId;
        this.statutEmploi = statutEmploi;
        this.dateDebut = dateDebut;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public StatutEmploi getStatutEmploi() { return statutEmploi; }
    public void setStatutEmploi(StatutEmploi statutEmploi) { this.statutEmploi = statutEmploi; }
    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public String getPoste() { return poste; }
    public void setPoste(String poste) { this.poste = poste; }
    public Long getDirectionId() { return directionId; }
    public void setDirectionId(Long directionId) { this.directionId = directionId; }
    public String getActe() { return acte; }
    public void setActe(String acte) { this.acte = acte; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
