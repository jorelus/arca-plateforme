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
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;

/** Demande de pourvoir ou de créer un poste (Orelus, 29 déc. 2026). */
@Entity
@Table(name = "demande_poste", schema = "rh")
public class DemandePoste extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Entité du poste : borne le cloisonnement (RG-05). */
    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private NatureDemandePoste nature;

    /** Vide tant qu'une création n'est pas accordée. */
    @Column(name = "poste_prevu_id")
    private Long postePrevuId;

    @Column(nullable = false, length = 150)
    private String intitule;

    @Column(nullable = false)
    private int nombre;

    @Column(nullable = false, length = 1000)
    private String motif;

    @Column(nullable = false, length = 1000)
    private String profil;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EtatDemandePoste etat = EtatDemandePoste.DEMANDEE;

    @Column(name = "demandee_par", nullable = false, updatable = false)
    private Long demandeePar;

    @Column(name = "verifiee_par")
    private Long verifieePar;

    @Column(name = "verifiee_le")
    private Instant verifieeLe;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Recrutement recrutement;

    /** L'argent est prévu au budget (décret de 2005, art. 56). */
    @Column(name = "budget_prevu")
    private Boolean budgetPrevu;

    @Column(name = "avis_rh", length = 500)
    private String avisRh;

    /** Le DG s'est réservé la demande : le DGA la voit, mais ne décide plus. */
    @Column(name = "reserve_par")
    private Long reservePar;

    @Column(name = "decide_par")
    private Long decidePar;

    @Column(name = "decide_le")
    private Instant decideLe;

    @Column(name = "decide_a", length = 3)
    private String decideA;

    @Column(name = "motif_refus", length = 500)
    private String motifRefus;

    @Column(name = "motif_revision", length = 500)
    private String motifRevision;

    @Column(name = "omrh_le")
    private LocalDate omrhLe;

    @Column(name = "omrh_reference", length = 150)
    private String omrhReference;

    @Column(name = "pourvue_le")
    private Instant pourvueLe;

    /** Agents retenus. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "demande_poste_agent", schema = "rh", joinColumns = @JoinColumn(name = "demande_id"))
    @Column(name = "agent_id")
    private Set<Long> agents = new LinkedHashSet<>();

    protected DemandePoste() {
    }

    public DemandePoste(Long demandeePar) {
        this.demandeePar = demandeePar;
    }

    /** Ce que saisit la direction ; modifiable tant que la RH n'a pas répondu. */
    public void decrire(NatureDemandePoste nature, Long directionId, Long postePrevuId, String intitule, int nombre,
                        String motif, String profil) {
        this.nature = nature;
        this.directionId = directionId;
        this.postePrevuId = postePrevuId;
        this.intitule = intitule;
        this.nombre = nombre;
        this.motif = motif;
        this.profil = profil;
    }

    /** Réponse favorable de la RH : la demande passe au DG et au DGA. */
    public void verifier(Long par, Instant le, Recrutement recrutement, boolean budgetPrevu, String avis) {
        this.etat = EtatDemandePoste.VERIFIEE;
        this.verifieePar = par;
        this.verifieeLe = le;
        this.recrutement = recrutement;
        this.budgetPrevu = budgetPrevu;
        this.avisRh = avis;
    }

    /** Refus de la RH : la demande s'arrête. */
    public void refuserParRh(Long par, Instant le, String motif) {
        this.etat = EtatDemandePoste.REFUSEE;
        this.verifieePar = par;
        this.verifieeLe = le;
        this.motifRefus = motif;
    }

    /** Décision du DG ou du DGA ; {@code refus} vide : accordée. */
    public void decider(Long par, Instant le, String titre, String refus) {
        this.etat = refus == null ? EtatDemandePoste.ACCORDEE : EtatDemandePoste.REFUSEE;
        this.decidePar = par;
        this.decideLe = le;
        this.decideA = titre;
        this.motifRefus = refus;
    }

    /** Le DG inverse la décision du DGA. */
    public void reviser(Long par, Instant le, String motif) {
        decider(par, le, "DG", etat == EtatDemandePoste.ACCORDEE ? motif : null);
        this.motifRevision = motif;
    }

    public void transmettre(LocalDate le, String reference) {
        this.omrhLe = le;
        this.omrhReference = reference;
    }

    /** Retient un agent ; la demande est close quand toutes les places demandées sont pourvues. */
    public void pourvoir(Long agentId, Instant le) {
        agents.add(agentId);
        if (agents.size() >= nombre) {
            this.etat = EtatDemandePoste.POURVUE;
            this.pourvueLe = le;
        }
    }

    /** Places demandées et pas encore pourvues. */
    public int restant() {
        return nombre - agents.size();
    }

    public Long getId() { return id; }
    public Long getDirectionId() { return directionId; }
    public NatureDemandePoste getNature() { return nature; }
    public Long getPostePrevuId() { return postePrevuId; }
    public void setPostePrevuId(Long postePrevuId) { this.postePrevuId = postePrevuId; }
    public String getIntitule() { return intitule; }
    public int getNombre() { return nombre; }
    public String getMotif() { return motif; }
    public String getProfil() { return profil; }
    public EtatDemandePoste getEtat() { return etat; }
    public Long getDemandeePar() { return demandeePar; }
    public Long getVerifieePar() { return verifieePar; }
    public Instant getVerifieeLe() { return verifieeLe; }
    public Recrutement getRecrutement() { return recrutement; }
    public Boolean getBudgetPrevu() { return budgetPrevu; }
    public String getAvisRh() { return avisRh; }
    public Long getReservePar() { return reservePar; }
    public void setReservePar(Long reservePar) { this.reservePar = reservePar; }
    public Long getDecidePar() { return decidePar; }
    public Instant getDecideLe() { return decideLe; }
    public String getDecideA() { return decideA; }
    public String getMotifRefus() { return motifRefus; }
    public String getMotifRevision() { return motifRevision; }
    public LocalDate getOmrhLe() { return omrhLe; }
    public String getOmrhReference() { return omrhReference; }
    public Instant getPourvueLe() { return pourvueLe; }
    public Set<Long> getAgents() { return Set.copyOf(agents); }
}
