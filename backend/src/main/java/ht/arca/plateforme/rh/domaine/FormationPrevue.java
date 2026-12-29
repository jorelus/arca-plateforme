package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/** Formation inscrite ou proposée au plan d'un exercice. */
@Entity
@Table(name = "formation_prevue", schema = "rh")
public class FormationPrevue extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "plan_id", nullable = false, updatable = false)
    private Long planId;

    /** Entité qui a besoin de la formation : borne le cloisonnement (RG-05). */
    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Column(nullable = false, length = 200)
    private String intitule;

    /** Besoin du service auquel la formation répond (art. 112). */
    @Column(nullable = false, length = 1000)
    private String objectif;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private NatureFormation nature;

    @Column(nullable = false)
    private boolean etranger;

    @Column(length = 200)
    private String organisme;

    @Column(length = 150)
    private String lieu;

    @Column(nullable = false)
    private short trimestre;

    @Column(name = "date_debut")
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(nullable = false)
    private int nombre;

    /** Coût total estimé, en gourdes. */
    @Column(precision = 14, scale = 2)
    private BigDecimal cout;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EtatFormationPrevue etat = EtatFormationPrevue.PROPOSEE;

    @Column(name = "proposee_par", nullable = false, updatable = false)
    private Long proposeePar;

    @Column(length = 500)
    private String motif;

    @Column(name = "approuvee_le")
    private Instant approuveeLe;

    @Column(name = "approuvee_a", length = 7)
    private String approuveeA;

    /** Chargés avec la formation, en une seule requête pour tout le plan. */
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "formation_prevue_agent", schema = "rh", joinColumns = @JoinColumn(name = "formation_id"))
    private Set<ParticipantFormation> participants = new LinkedHashSet<>();

    protected FormationPrevue() {
    }

    public FormationPrevue(Long planId, Long proposeePar) {
        this.planId = planId;
        this.proposeePar = proposeePar;
    }

    /** Contenu saisi ; figé dès que la Direction générale a approuvé la formation. */
    public void decrire(Long directionId, String intitule, String objectif, NatureFormation nature, boolean etranger,
                        int trimestre, int nombre, BigDecimal cout) {
        this.directionId = directionId;
        this.intitule = intitule;
        this.objectif = objectif;
        this.nature = nature;
        this.etranger = etranger;
        this.trimestre = (short) trimestre;
        this.nombre = nombre;
        this.cout = cout;
    }

    /** Organisation pratique, que la RH peut encore préciser après l'approbation. */
    public void organiser(String organisme, String lieu, LocalDate debut, LocalDate fin) {
        this.organisme = organisme;
        this.lieu = lieu;
        this.dateDebut = debut;
        this.dateFin = fin;
    }

    /** Agents désignés, sans présence connue ; la liste n'est réécrite que si elle change. */
    public void designer(Collection<Long> agentIds) {
        Set<ParticipantFormation> voulus = agentIds.stream().map(a -> new ParticipantFormation(a, null))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!voulus.equals(participants)) {
            participants.clear();
            participants.addAll(voulus);
        }
    }

    public void retenir() {
        this.etat = EtatFormationPrevue.RETENUE;
        this.motif = null;
    }

    public void ecarter(String motif) {
        this.etat = EtatFormationPrevue.ECARTEE;
        this.motif = motif;
    }

    public void approuver(Instant le, String titre) {
        this.etat = EtatFormationPrevue.APPROUVEE;
        this.approuveeLe = le;
        this.approuveeA = titre;
    }

    /** Le DG revient sur l'approbation du DGA : la formation attend de nouveau une décision. */
    public void retirerApprobation() {
        this.etat = EtatFormationPrevue.RETENUE;
        this.approuveeLe = null;
        this.approuveeA = null;
    }

    public void annuler(String motif) {
        this.etat = EtatFormationPrevue.ANNULEE;
        this.motif = motif;
    }

    /** Formation faite : les présents, puis les agents désignés qui n'y sont pas allés. */
    public void realiser(Set<Long> presents) {
        Set<Long> tous = new LinkedHashSet<>(presents);
        participants.forEach(p -> tous.add(p.agentId()));
        participants.clear();
        tous.forEach(a -> participants.add(new ParticipantFormation(a, presents.contains(a))));
        this.etat = EtatFormationPrevue.REALISEE;
    }

    public Long getId() { return id; }
    public Long getPlanId() { return planId; }
    public Long getDirectionId() { return directionId; }
    public String getIntitule() { return intitule; }
    public String getObjectif() { return objectif; }
    public NatureFormation getNature() { return nature; }
    public boolean isEtranger() { return etranger; }
    public String getOrganisme() { return organisme; }
    public String getLieu() { return lieu; }
    public int getTrimestre() { return trimestre; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public int getNombre() { return nombre; }
    public BigDecimal getCout() { return cout; }
    public EtatFormationPrevue getEtat() { return etat; }
    public Long getProposeePar() { return proposeePar; }
    public String getMotif() { return motif; }
    public Instant getApprouveeLe() { return approuveeLe; }
    public String getApprouveeA() { return approuveeA; }
    public Set<ParticipantFormation> getParticipants() { return Set.copyOf(participants); }
}
