package ht.arca.plateforme.evaluation.domaine;

import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Campagne annuelle d'évaluation (décret, art. 71) : un exercice, un questionnaire, deux échéances. */
@Entity
@Table(name = "campagne", schema = "evaluation")
public class Campagne extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String libelle;

    @Column(nullable = false)
    private int exercice;

    @Column(name = "questionnaire_id", nullable = false)
    private Long questionnaireId;

    /** Passé ce jour, le supérieur peut évaluer même si l'agent n'a pas répondu. */
    @Column(name = "date_limite_agent", nullable = false)
    private LocalDate dateLimiteAgent;

    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    /** Statuts d'emploi évalués, séparés par des virgules. */
    @Column(name = "statuts_emploi", nullable = false, length = 100)
    private String statutsEmploi;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatutCampagne statut = StatutCampagne.BROUILLON;

    @Column(name = "ouverte_le")
    private Instant ouverteLe;

    public Long getId() { return id; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public int getExercice() { return exercice; }
    public void setExercice(int exercice) { this.exercice = exercice; }
    public Long getQuestionnaireId() { return questionnaireId; }
    public void setQuestionnaireId(Long questionnaireId) { this.questionnaireId = questionnaireId; }
    public LocalDate getDateLimiteAgent() { return dateLimiteAgent; }
    public void setDateLimiteAgent(LocalDate dateLimiteAgent) { this.dateLimiteAgent = dateLimiteAgent; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public StatutCampagne getStatut() { return statut; }
    public void setStatut(StatutCampagne statut) { this.statut = statut; }
    public Instant getOuverteLe() { return ouverteLe; }
    public void setOuverteLe(Instant ouverteLe) { this.ouverteLe = ouverteLe; }

    public Set<StatutEmploi> getStatutsEmploi() {
        return Arrays.stream(statutsEmploi.split(",")).map(StatutEmploi::valueOf).collect(Collectors.toSet());
    }

    public void setStatutsEmploi(Set<StatutEmploi> statuts) {
        this.statutsEmploi = statuts.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }
}
