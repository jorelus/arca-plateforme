package ht.arca.plateforme.stock.domaine;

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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Mouvement de stock, en ajout seul : la base refuse toute modification ou suppression.
 * La quantité est signée (négative pour une sortie) ; {@code quantiteApres} garde la quantité
 * du magasin juste après le mouvement.
 */
@Entity
@Table(name = "mouvement", schema = "stock")
public class Mouvement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "magasin_id", updatable = false)
    private Magasin magasin;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", updatable = false)
    private Article article;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TypeMouvement type;

    @Column(nullable = false, updatable = false)
    private int quantite;

    @Column(name = "quantite_apres", nullable = false, updatable = false)
    private int quantiteApres;

    @Column(name = "prix_unitaire", precision = 14, scale = 2, updatable = false)
    private BigDecimal prixUnitaire;

    @Column(name = "entree_id", updatable = false)
    private Long entreeId;

    @Column(name = "inventaire_id", updatable = false)
    private Long inventaireId;

    @Column(name = "ligne_demande_id", updatable = false)
    private Long ligneDemandeId;

    @Column(name = "distribution_dotation_id", updatable = false)
    private Long distributionDotationId;

    @Column(name = "direction_beneficiaire_id", updatable = false)
    private Long directionBeneficiaireId;

    @Column(length = 500, updatable = false)
    private String motif;

    @Column(name = "date_mouvement", nullable = false, updatable = false)
    private Instant dateMouvement;

    @Column(name = "cree_par", updatable = false)
    private Long creePar;

    protected Mouvement() {
    }

    public Mouvement(Magasin magasin, Article article, TypeMouvement type, int quantite, int quantiteApres,
                     Instant dateMouvement, Long creePar) {
        this.magasin = magasin;
        this.article = article;
        this.type = type;
        this.quantite = quantite;
        this.quantiteApres = quantiteApres;
        this.dateMouvement = dateMouvement;
        this.creePar = creePar;
    }

    public Long getId() { return id; }
    public Magasin getMagasin() { return magasin; }
    public Article getArticle() { return article; }
    public TypeMouvement getType() { return type; }
    public int getQuantite() { return quantite; }
    public int getQuantiteApres() { return quantiteApres; }
    public BigDecimal getPrixUnitaire() { return prixUnitaire; }
    public void setPrixUnitaire(BigDecimal prixUnitaire) { this.prixUnitaire = prixUnitaire; }
    public Long getEntreeId() { return entreeId; }
    public void setEntreeId(Long entreeId) { this.entreeId = entreeId; }
    public Long getInventaireId() { return inventaireId; }
    public void setInventaireId(Long inventaireId) { this.inventaireId = inventaireId; }
    public Long getLigneDemandeId() { return ligneDemandeId; }
    public void setLigneDemandeId(Long ligneDemandeId) { this.ligneDemandeId = ligneDemandeId; }
    public Long getDirectionBeneficiaireId() { return directionBeneficiaireId; }
    public void setDirectionBeneficiaireId(Long id) { this.directionBeneficiaireId = id; }
    public Long getDistributionDotationId() { return distributionDotationId; }
    public void setDistributionDotationId(Long id) { this.distributionDotationId = id; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public Instant getDateMouvement() { return dateMouvement; }
    public Long getCreePar() { return creePar; }
}
