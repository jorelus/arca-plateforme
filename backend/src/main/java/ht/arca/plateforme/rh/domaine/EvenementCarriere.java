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

/** Événement de carrière d'un agent : stage, titularisation, promotion, détachement, disponibilité. */
@Entity
@Table(name = "evenement_carriere", schema = "rh")
public class EvenementCarriere extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeEvenementCarriere type;

    @Column(name = "date_effet", nullable = false)
    private LocalDate dateEffet;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Enumerated(EnumType.STRING)
    @Column(name = "motif_disponibilite", length = 20)
    private MotifDisponibilite motifDisponibilite;

    @Column(length = 150)
    private String poste;

    @Column(length = 100)
    private String grade;

    @Column(length = 200)
    private String organisme;

    @Column(length = 150)
    private String acte;

    @Column(length = 500)
    private String observations;

    protected EvenementCarriere() {
    }

    public EvenementCarriere(Long agentId) {
        this.agentId = agentId;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public TypeEvenementCarriere getType() { return type; }
    public void setType(TypeEvenementCarriere type) { this.type = type; }
    public LocalDate getDateEffet() { return dateEffet; }
    public void setDateEffet(LocalDate dateEffet) { this.dateEffet = dateEffet; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public MotifDisponibilite getMotifDisponibilite() { return motifDisponibilite; }
    public void setMotifDisponibilite(MotifDisponibilite motifDisponibilite) { this.motifDisponibilite = motifDisponibilite; }
    public String getPoste() { return poste; }
    public void setPoste(String poste) { this.poste = poste; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
    public String getOrganisme() { return organisme; }
    public void setOrganisme(String organisme) { this.organisme = organisme; }
    public String getActe() { return acte; }
    public void setActe(String acte) { this.acte = acte; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
