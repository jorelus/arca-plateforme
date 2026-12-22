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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Prêt d'un agent, à une banque ou interne. */
@Entity
@Table(name = "pret", schema = "rh")
public class Pret extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TypePret type;

    @Column(name = "banque_code", length = 20)
    private String banqueCode;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EtatPret etat = EtatPret.ACCORDE;

    @Column(name = "vise_par")
    private Long visePar;

    @Column(name = "vise_le")
    private Instant viseLe;

    @Column(name = "decide_par")
    private Long decidePar;

    @Column(name = "decide_le")
    private Instant decideLe;

    /** Titre de la dernière décision (DG ou DGA) ; vide si la DRH a refusé avant. */
    @Column(name = "decide_a", length = 3)
    private String decideA;

    /** Le DG s'est réservé la demande. */
    @Column(name = "reserve_par")
    private Long reservePar;

    @Column(name = "reserve_le")
    private Instant reserveLe;

    @Column(name = "motif_revision", length = 500)
    private String motifRevision;

    @Column(name = "motif_refus", length = 500)
    private String motifRefus;

    @Column(name = "date_pret")
    private LocalDate datePret;

    @Column(precision = 12, scale = 2)
    private BigDecimal mensualite;

    /** Fin prévue au contrat de prêt. */
    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(name = "solde_releve", precision = 12, scale = 2)
    private BigDecimal soldeReleve;

    @Column(name = "solde_au")
    private LocalDate soldeAu;

    @Column(name = "rembourse_le")
    private LocalDate rembourseLe;

    protected Pret() {
    }

    public Pret(Long agentId) {
        this.agentId = agentId;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public TypePret getType() { return type; }
    public void setType(TypePret type) { this.type = type; }
    public String getBanqueCode() { return banqueCode; }
    public void setBanqueCode(String banqueCode) { this.banqueCode = banqueCode; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    public EtatPret getEtat() { return etat; }
    public void setEtat(EtatPret etat) { this.etat = etat; }
    public Long getVisePar() { return visePar; }
    public Instant getViseLe() { return viseLe; }
    public Long getDecidePar() { return decidePar; }
    public Instant getDecideLe() { return decideLe; }
    public String getDecideA() { return decideA; }
    public Long getReservePar() { return reservePar; }
    public String getMotifRevision() { return motifRevision; }

    /** {@code par} nul : la demande revient à la file commune. */
    public void reserver(Long par, Instant quand) {
        this.reservePar = par;
        this.reserveLe = par == null ? null : quand;
    }

    /** Le DG inverse la décision du DGA. */
    public void reviser(Long par, Instant quand, String motif) {
        decider(par, quand, etat == EtatPret.ACCORDE ? motif : null, "DG");
        this.motifRevision = motif;
    }

    public String getMotifRefus() { return motifRefus; }

    /** Accord de la DRH : la demande passe au DG ou au DGA. */
    public void viser(Long par, Instant quand) {
        this.etat = EtatPret.VISE;
        this.visePar = par;
        this.viseLe = quand;
    }

    /** {@code motifRefus} nul : prêt accordé ; {@code titre} nul : refus de la DRH. */
    public void decider(Long par, Instant quand, String motifRefus, String titre) {
        this.decideA = titre;
        this.etat = motifRefus == null ? EtatPret.ACCORDE : EtatPret.REFUSE;
        this.decidePar = par;
        this.decideLe = quand;
        this.motifRefus = motifRefus;
    }

    public boolean enAttente() {
        return etat == EtatPret.DEMANDE || etat == EtatPret.VISE;
    }

    public LocalDate getDatePret() { return datePret; }
    public void setDatePret(LocalDate datePret) { this.datePret = datePret; }
    public BigDecimal getMensualite() { return mensualite; }
    public void setMensualite(BigDecimal mensualite) { this.mensualite = mensualite; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public BigDecimal getSoldeReleve() { return soldeReleve; }
    public void setSoldeReleve(BigDecimal soldeReleve) { this.soldeReleve = soldeReleve; }
    public LocalDate getSoldeAu() { return soldeAu; }
    public void setSoldeAu(LocalDate soldeAu) { this.soldeAu = soldeAu; }
    public LocalDate getRembourseLe() { return rembourseLe; }
    public void setRembourseLe(LocalDate rembourseLe) { this.rembourseLe = rembourseLe; }
}
