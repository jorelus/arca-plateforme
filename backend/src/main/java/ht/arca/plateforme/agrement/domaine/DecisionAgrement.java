package ht.arca.plateforme.agrement.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Décision de l'administration sur l'agrément d'une compagnie, enregistrée avec sa référence
 * et sa date (CER-03, D-26). En ajout seul : un déclencheur refuse toute modification.
 */
@Entity
@Table(name = "decision_agrement", schema = "agrement")
@EntityListeners(AuditingEntityListener.class)
public class DecisionAgrement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "compagnie_id", nullable = false, updatable = false)
    private Long compagnieId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private NatureDecision nature;

    @Column(nullable = false, length = 100, updatable = false)
    private String reference;

    @Column(name = "date_decision", nullable = false, updatable = false)
    private LocalDate dateDecision;

    @Column(length = 500, updatable = false)
    private String observations;

    @CreatedDate
    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @CreatedBy
    @Column(name = "cree_par", updatable = false)
    private Long creePar;

    protected DecisionAgrement() {
    }

    public DecisionAgrement(Long compagnieId, NatureDecision nature, String reference, LocalDate dateDecision,
                            String observations) {
        this.compagnieId = compagnieId;
        this.nature = nature;
        this.reference = reference;
        this.dateDecision = dateDecision;
        this.observations = observations;
    }

    public Long getId() { return id; }
    public Long getCompagnieId() { return compagnieId; }
    public NatureDecision getNature() { return nature; }
    public String getReference() { return reference; }
    public LocalDate getDateDecision() { return dateDecision; }
    public String getObservations() { return observations; }
    public Instant getCreeLe() { return creeLe; }
    public Long getCreePar() { return creePar; }
}
