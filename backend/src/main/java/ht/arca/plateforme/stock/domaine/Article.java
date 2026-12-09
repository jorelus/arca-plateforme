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

/** Article du catalogue (STK-01) : commun à toute l'ARCA, suivi en quantités entières (D-32). */
@Entity
@Table(name = "article", schema = "stock")
public class Article extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 200)
    private String libelle;

    @Column(length = 500)
    private String description;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "categorie_id")
    private CategorieArticle categorie;

    @Column(nullable = false, length = 30)
    private String unite;

    /** Seuil d'alerte (STK-04) : le gestionnaire est prévenu quand la quantité l'atteint. 0 = pas d'alerte. */
    @Column(name = "seuil_alerte", nullable = false)
    private int seuilAlerte;

    @Column(nullable = false)
    private boolean actif = true;

    /** Contenant consigné (gros gallon d'eau) : les vides se rendent au fournisseur (D-47, RG-28). */
    @Column(nullable = false)
    private boolean consigne;

    /** Montant de la consigne par contenant, facultatif (D-32). */
    @Column(name = "montant_consigne", precision = 14, scale = 2)
    private java.math.BigDecimal montantConsigne;

    protected Article() {
    }

    public Article(String code, String libelle, CategorieArticle categorie, String unite, int seuilAlerte) {
        this.code = code;
        this.libelle = libelle;
        this.categorie = categorie;
        this.unite = unite;
        this.seuilAlerte = seuilAlerte;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public CategorieArticle getCategorie() { return categorie; }
    public void setCategorie(CategorieArticle categorie) { this.categorie = categorie; }
    public String getUnite() { return unite; }
    public void setUnite(String unite) { this.unite = unite; }
    public int getSeuilAlerte() { return seuilAlerte; }
    public void setSeuilAlerte(int seuilAlerte) { this.seuilAlerte = seuilAlerte; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public boolean isConsigne() { return consigne; }
    public void setConsigne(boolean consigne) { this.consigne = consigne; }
    public java.math.BigDecimal getMontantConsigne() { return montantConsigne; }
    public void setMontantConsigne(java.math.BigDecimal montantConsigne) { this.montantConsigne = montantConsigne; }
}
