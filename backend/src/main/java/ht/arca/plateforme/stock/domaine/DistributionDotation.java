package ht.arca.plateforme.stock.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Remise d'une dotation pour une période : une seule par dotation et par période (D-50). */
@Entity
@Table(name = "distribution_dotation", schema = "stock")
public class DistributionDotation extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dotation_id")
    private Dotation dotation;

    @Column(nullable = false, length = 10)
    private String periode;

    @Column(nullable = false)
    private int quantite;

    @Column(length = 500)
    private String observations;

    protected DistributionDotation() {
    }

    public DistributionDotation(Dotation dotation, String periode, int quantite, String observations) {
        this.dotation = dotation;
        this.periode = periode;
        this.quantite = quantite;
        this.observations = observations;
    }

    public Long getId() { return id; }
    public Dotation getDotation() { return dotation; }
    public String getPeriode() { return periode; }
    public int getQuantite() { return quantite; }
    public String getObservations() { return observations; }
}
