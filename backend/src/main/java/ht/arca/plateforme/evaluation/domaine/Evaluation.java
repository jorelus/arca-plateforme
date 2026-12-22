package ht.arca.plateforme.evaluation.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Fiche individuelle d'évaluation d'un agent pour un exercice (décret, art. 71.2). */
@Entity
@Table(name = "evaluation", schema = "evaluation")
public class Evaluation extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campagne_id", nullable = false)
    private Long campagneId;

    @Column(name = "exercice", nullable = false)
    private int exercice;

    @Column(name = "agent_id", nullable = false)
    private Long agentId;

    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Column(name = "evaluateur_id")
    private Long evaluateurId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatutEvaluation statut;

    @Column(name = "agent_soumis_le")
    private Instant agentSoumisLe;

    @Column(name = "entretien_le")
    private LocalDate entretienLe;

    @Column(name = "appreciation", length = 4000)
    private String appreciation;

    @Column(name = "objectifs", length = 4000)
    private String objectifs;

    @Column(name = "besoins_formation", length = 4000)
    private String besoinsFormation;

    @Column(name = "note_moyenne", precision = 3, scale = 2)
    private BigDecimal noteMoyenne;

    @Column(name = "evalue_le")
    private Instant evalueLe;

    @Column(name = "signataire", length = 300)
    private String signataire;

    @Column(name = "code_signature", length = 9)
    private String codeSignature;

    @Column(name = "connaissance_le")
    private Instant connaissanceLe;

    @Column(name = "connaissance_par")
    private Long connaissancePar;

    @Column(name = "signataire_agent", length = 300)
    private String signataireAgent;

    @Column(name = "code_agent", length = 9)
    private String codeAgent;

    @Column(name = "observations_agent", length = 4000)
    private String observationsAgent;

    @Column(name = "mention_drh", length = 500)
    private String mentionDrh;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "evaluation_id", nullable = false, updatable = false)
    @OrderBy("ordre")
    private List<QuestionPosee> questions = new ArrayList<>();

    protected Evaluation() {
    }

    public Evaluation(Campagne campagne, Long agentId, Long directionId, Long evaluateurId, StatutEvaluation statut) {
        this.campagneId = campagne.getId();
        this.exercice = campagne.getExercice();
        this.agentId = agentId;
        this.directionId = directionId;
        this.evaluateurId = evaluateurId;
        this.statut = statut;
    }

    /** Le supérieur a rendu son évaluation : l'agent peut la voir. */
    public boolean estRendue() {
        return statut == StatutEvaluation.A_SIGNER || statut == StatutEvaluation.CLOTUREE;
    }

    public Long getId() { return id; }
    public List<QuestionPosee> getQuestions() { return questions; }
    public Long getCampagneId() { return campagneId; }
    public int getExercice() { return exercice; }
    public Long getAgentId() { return agentId; }
    public Long getDirectionId() { return directionId; }
    public Long getEvaluateurId() { return evaluateurId; }
    public void setEvaluateurId(Long evaluateurId) { this.evaluateurId = evaluateurId; }
    public StatutEvaluation getStatut() { return statut; }
    public void setStatut(StatutEvaluation statut) { this.statut = statut; }
    public Instant getAgentSoumisLe() { return agentSoumisLe; }
    public void setAgentSoumisLe(Instant agentSoumisLe) { this.agentSoumisLe = agentSoumisLe; }
    public LocalDate getEntretienLe() { return entretienLe; }
    public void setEntretienLe(LocalDate entretienLe) { this.entretienLe = entretienLe; }
    public String getAppreciation() { return appreciation; }
    public void setAppreciation(String appreciation) { this.appreciation = appreciation; }
    public String getObjectifs() { return objectifs; }
    public void setObjectifs(String objectifs) { this.objectifs = objectifs; }
    public String getBesoinsFormation() { return besoinsFormation; }
    public void setBesoinsFormation(String besoinsFormation) { this.besoinsFormation = besoinsFormation; }
    public BigDecimal getNoteMoyenne() { return noteMoyenne; }
    public void setNoteMoyenne(BigDecimal noteMoyenne) { this.noteMoyenne = noteMoyenne; }
    public Instant getEvalueLe() { return evalueLe; }
    public void setEvalueLe(Instant evalueLe) { this.evalueLe = evalueLe; }
    public String getSignataire() { return signataire; }
    public void setSignataire(String signataire) { this.signataire = signataire; }
    public String getCodeSignature() { return codeSignature; }
    public void setCodeSignature(String codeSignature) { this.codeSignature = codeSignature; }
    public Instant getConnaissanceLe() { return connaissanceLe; }
    public void setConnaissanceLe(Instant connaissanceLe) { this.connaissanceLe = connaissanceLe; }
    public Long getConnaissancePar() { return connaissancePar; }
    public void setConnaissancePar(Long connaissancePar) { this.connaissancePar = connaissancePar; }
    public String getSignataireAgent() { return signataireAgent; }
    public void setSignataireAgent(String signataireAgent) { this.signataireAgent = signataireAgent; }
    public String getCodeAgent() { return codeAgent; }
    public void setCodeAgent(String codeAgent) { this.codeAgent = codeAgent; }
    public String getObservationsAgent() { return observationsAgent; }
    public void setObservationsAgent(String observationsAgent) { this.observationsAgent = observationsAgent; }
    public String getMentionDrh() { return mentionDrh; }
    public void setMentionDrh(String mentionDrh) { this.mentionDrh = mentionDrh; }
}
