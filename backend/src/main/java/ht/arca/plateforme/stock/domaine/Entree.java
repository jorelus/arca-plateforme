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
import java.time.LocalDate;

/** Une livraison reçue au magasin (STK-02) ; chaque ligne devient un mouvement d'entrée. */
@Entity
@Table(name = "entree", schema = "stock")
public class Entree extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "magasin_id")
    private Magasin magasin;

    @Column(nullable = false, length = 200)
    private String fournisseur;

    @Column(name = "numero_bon_livraison", length = 50)
    private String numeroBonLivraison;

    @Column(name = "date_reception", nullable = false)
    private LocalDate dateReception;

    @Column(length = 500)
    private String observations;

    protected Entree() {
    }

    public Entree(Magasin magasin, String fournisseur, String numeroBonLivraison, LocalDate dateReception,
                  String observations) {
        this.magasin = magasin;
        this.fournisseur = fournisseur;
        this.numeroBonLivraison = numeroBonLivraison;
        this.dateReception = dateReception;
        this.observations = observations;
    }

    public Long getId() { return id; }
    public Magasin getMagasin() { return magasin; }
    public String getFournisseur() { return fournisseur; }
    public String getNumeroBonLivraison() { return numeroBonLivraison; }
    public LocalDate getDateReception() { return dateReception; }
    public String getObservations() { return observations; }
}
