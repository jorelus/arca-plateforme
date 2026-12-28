package ht.arca.plateforme.stock.domaine;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Inventaire d'un magasin (STK-05) ou reprise de l'inventaire initial (STK-06). */
@Entity
@Table(name = "inventaire", schema = "stock")
public class Inventaire extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "magasin_id")
    private Magasin magasin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private NatureInventaire nature;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private StatutInventaire statut = StatutInventaire.EN_COURS;

    @Column(name = "ouvert_le", nullable = false)
    private Instant ouvertLe;

    @Column(name = "ouvert_par", nullable = false)
    private Long ouvertPar;

    @Column(name = "clos_le")
    private Instant closLe;

    @Column(name = "clos_par")
    private Long closPar;

    @Column(length = 500)
    private String observations;

    @Column(name = "motif_abandon", length = 500)
    private String motifAbandon;

    @OneToMany(mappedBy = "inventaire", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<LigneInventaire> lignes = new ArrayList<>();

    protected Inventaire() {
    }

    public Inventaire(Magasin magasin, NatureInventaire nature, Instant ouvertLe, Long ouvertPar, String observations) {
        this.magasin = magasin;
        this.nature = nature;
        this.ouvertLe = ouvertLe;
        this.ouvertPar = ouvertPar;
        this.observations = observations;
    }

    public LigneInventaire ajouterLigne(Article article, int quantiteTheorique) {
        LigneInventaire l = new LigneInventaire(this, article, quantiteTheorique);
        lignes.add(l);
        return l;
    }

    public Optional<LigneInventaire> ligne(Long articleId) {
        return lignes.stream().filter(l -> l.getArticle().getId().equals(articleId)).findFirst();
    }

    /** Clôt l'inventaire, validé ou abandonné. */
    public void clore(StatutInventaire statut, Instant le, Long par, String motifAbandon) {
        this.statut = statut;
        this.closLe = le;
        this.closPar = par;
        this.motifAbandon = motifAbandon;
    }

    public Long getId() { return id; }
    public Magasin getMagasin() { return magasin; }
    public NatureInventaire getNature() { return nature; }
    public StatutInventaire getStatut() { return statut; }
    public Instant getOuvertLe() { return ouvertLe; }
    public Long getOuvertPar() { return ouvertPar; }
    public Instant getClosLe() { return closLe; }
    public Long getClosPar() { return closPar; }
    public String getObservations() { return observations; }
    public String getMotifAbandon() { return motifAbandon; }
    public List<LigneInventaire> getLignes() { return lignes; }
}
