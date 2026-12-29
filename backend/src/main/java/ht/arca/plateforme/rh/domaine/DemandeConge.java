package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Demande de congé (RH-02) : avis successifs, contrôle et approbation de la DRH, décision de la DG (D-41). */
@Entity
@Table(name = "demande_conge", schema = "rh")
public class DemandeConge extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false)
    private Long agentId;

    /** Entité de l'agent au moment de la demande : désigne les signataires. */
    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "type_conge_id")
    private TypeConge type;

    @Column(nullable = false)
    private int exercice;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    @Column(name = "date_reprise", nullable = false)
    private LocalDate dateReprise;

    @Column(name = "jours_ouvrables", nullable = false)
    private int joursOuvrables;

    /** Jours déduits de l'exercice suivant (congé à cheval sur deux exercices) ; les autres, de {@code exercice}. */
    @Column(name = "jours_exercice_suivant", nullable = false)
    private int joursExerciceSuivant;

    @Column(length = 500)
    private String motif;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutConge statut = StatutConge.EN_COURS;

    /** Ordre de l'étape en attente ; vide une fois la demande close. */
    @Column(name = "etape_ordre")
    private Integer etapeOrdre;

    @Column(name = "saisie_par", nullable = false)
    private Long saisiePar;

    @Column(name = "pour_le_compte", nullable = false)
    private boolean pourLeCompte;

    @Column(name = "piece_jointe_id")
    private Long pieceJointeId;

    @Column(length = 500)
    private String derogation;

    @Column(name = "soumise_le", nullable = false)
    private Instant soumiseLe;

    @Column(name = "decidee_le")
    private Instant decideeLe;

    /** Compte du DG qui s'est réservé la décision (file commune DG/DGA), vide sinon. */
    @Column(name = "reservee_par")
    private Long reserveePar;

    /** À quel titre la décision finale a été prise : DG ou DGA. */
    @Column(name = "decision_titre", length = 3)
    private String decisionTitre;

    /** Compte que le responsable propose pour son intérim ; le DG ou le DGA désigne ensuite. */
    @Column(name = "remplacant_propose_id")
    private Long remplacantProposeId;

    @OneToMany(mappedBy = "demande", cascade = CascadeType.ALL)
    @OrderBy("date, id")
    private List<HistoriqueConge> historique = new ArrayList<>();

    protected DemandeConge() {
    }

    public DemandeConge(Long agentId, Long directionId, TypeConge type, int exercice, LocalDate dateDebut,
                        LocalDate dateFin, LocalDate dateReprise, int joursOuvrables, Long saisiePar,
                        boolean pourLeCompte, Instant soumiseLe) {
        this.agentId = agentId;
        this.directionId = directionId;
        this.type = type;
        this.exercice = exercice;
        this.dateDebut = dateDebut;
        this.dateFin = dateFin;
        this.dateReprise = dateReprise;
        this.joursOuvrables = joursOuvrables;
        this.saisiePar = saisiePar;
        this.pourLeCompte = pourLeCompte;
        this.soumiseLe = soumiseLe;
    }

    /** Ajoute une ligne à l'historique de la demande. */
    public HistoriqueConge tracer(String etapeCode, NatureHistorique nature, Avis avis, Long auteurId, Instant date,
                                  String commentaire) {
        HistoriqueConge h = new HistoriqueConge(this, etapeCode, nature, avis, auteurId, date, commentaire);
        historique.add(h);
        return h;
    }

    /** Nouvelle période ou nouveau type, tant qu'aucun supérieur n'a réagi. */
    public void modifier(TypeConge type, int exercice, LocalDate dateDebut, LocalDate dateFin, LocalDate dateReprise,
                         int joursOuvrables) {
        this.type = type;
        this.exercice = exercice;
        this.dateDebut = dateDebut;
        this.dateFin = dateFin;
        this.dateReprise = dateReprise;
        this.joursOuvrables = joursOuvrables;
    }

    /** Premier avis, contrôle ou décision rendu sur la demande, s'il y en a un. */
    public java.util.Optional<HistoriqueConge> premiereReaction() {
        return historique.stream().filter(h -> h.getNature() == NatureHistorique.AVIS
                || h.getNature() == NatureHistorique.CONTROLE || h.getNature() == NatureHistorique.DECISION).findFirst();
    }

    public void clore(StatutConge statut, Instant le) {
        this.statut = statut;
        this.etapeOrdre = null;
        this.decideeLe = le;
    }

    /** Le DG revient sur la décision du DGA : nouveau statut, décision désormais au titre du DG. */
    public void reviser(StatutConge statut, Instant le) {
        this.statut = statut;
        this.decideeLe = le;
        this.decisionTitre = "DG";
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public Long getDirectionId() { return directionId; }
    public TypeConge getType() { return type; }
    public int getExercice() { return exercice; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public LocalDate getDateReprise() { return dateReprise; }
    public int getJoursOuvrables() { return joursOuvrables; }
    public int getJoursExerciceSuivant() { return joursExerciceSuivant; }
    public void setJoursExerciceSuivant(int jours) { this.joursExerciceSuivant = jours; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public StatutConge getStatut() { return statut; }
    public Integer getEtapeOrdre() { return etapeOrdre; }
    public void setEtapeOrdre(Integer etapeOrdre) { this.etapeOrdre = etapeOrdre; }
    public Long getSaisiePar() { return saisiePar; }
    public boolean isPourLeCompte() { return pourLeCompte; }
    public Long getPieceJointeId() { return pieceJointeId; }
    public void setPieceJointeId(Long pieceJointeId) { this.pieceJointeId = pieceJointeId; }
    public String getDerogation() { return derogation; }
    public void setDerogation(String derogation) { this.derogation = derogation; }
    public Instant getSoumiseLe() { return soumiseLe; }
    public Instant getDecideeLe() { return decideeLe; }
    public List<HistoriqueConge> getHistorique() { return historique; }
    public Long getRemplacantProposeId() { return remplacantProposeId; }
    public void setRemplacantProposeId(Long remplacantProposeId) { this.remplacantProposeId = remplacantProposeId; }
    public Long getReserveePar() { return reserveePar; }
    public void setReserveePar(Long reserveePar) { this.reserveePar = reserveePar; }
    public String getDecisionTitre() { return decisionTitre; }
    public void setDecisionTitre(String decisionTitre) { this.decisionTitre = decisionTitre; }
}
