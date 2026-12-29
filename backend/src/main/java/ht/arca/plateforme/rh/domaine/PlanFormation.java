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
import java.time.Instant;
import java.time.LocalDate;

/** Plan de formation d'un exercice fiscal (décret du 17 mai 2005, art. 45). */
@Entity
@Table(name = "plan_formation", schema = "rh")
public class PlanFormation extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Année où commence l'exercice. */
    @Column(nullable = false, updatable = false, unique = true)
    private int exercice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 11)
    private EtatPlanFormation etat = EtatPlanFormation.PREPARATION;

    @Column(name = "soumis_par")
    private Long soumisPar;

    @Column(name = "soumis_le")
    private Instant soumisLe;

    /** Le DG s'est réservé le plan : le DGA le voit, mais ne décide plus. */
    @Column(name = "reserve_par")
    private Long reservePar;

    @Column(name = "decide_par")
    private Long decidePar;

    @Column(name = "decide_le")
    private Instant decideLe;

    @Column(name = "decide_a", length = 3)
    private String decideA;

    @Column(name = "motif_renvoi", length = 500)
    private String motifRenvoi;

    @Column(name = "omrh_le")
    private LocalDate omrhLe;

    @Column(name = "omrh_reference", length = 150)
    private String omrhReference;

    protected PlanFormation() {
    }

    public PlanFormation(int exercice) {
        this.exercice = exercice;
    }

    public void soumettre(Long par, Instant le) {
        this.etat = EtatPlanFormation.SOUMIS;
        this.soumisPar = par;
        this.soumisLe = le;
        this.reservePar = null;
    }

    /** Décision du DG ou du DGA ; {@code renvoi} vide : approuvé, sinon le plan revient à la RH avec ce motif. */
    public void decider(Long par, Instant le, String titre, String renvoi) {
        this.etat = renvoi == null ? EtatPlanFormation.APPROUVE : EtatPlanFormation.PREPARATION;
        this.decidePar = par;
        this.decideLe = le;
        this.decideA = titre;
        this.motifRenvoi = renvoi;
    }

    public void transmettre(LocalDate le, String reference) {
        this.omrhLe = le;
        this.omrhReference = reference;
    }

    public Long getId() { return id; }
    public int getExercice() { return exercice; }
    public EtatPlanFormation getEtat() { return etat; }
    public void setEtat(EtatPlanFormation etat) { this.etat = etat; }
    public Long getSoumisPar() { return soumisPar; }
    public Instant getSoumisLe() { return soumisLe; }
    public Long getReservePar() { return reservePar; }
    public void setReservePar(Long reservePar) { this.reservePar = reservePar; }
    public Long getDecidePar() { return decidePar; }
    public Instant getDecideLe() { return decideLe; }
    public String getDecideA() { return decideA; }
    public String getMotifRenvoi() { return motifRenvoi; }
    public LocalDate getOmrhLe() { return omrhLe; }
    public String getOmrhReference() { return omrhReference; }
}
