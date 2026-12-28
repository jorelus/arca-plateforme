package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Pièce demandée au magasin pour un entretien, servie par le gestionnaire de stock. */
@Entity
@Table(name = "piece_entretien", schema = "vehicules")
public class PieceEntretien extends EntiteSuivie {

    public static final String DEMANDEE = "DEMANDEE";
    public static final String SERVIE = "SERVIE";
    public static final String REFUSEE = "REFUSEE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entretien_id", nullable = false) private Long entretienId;
    @Column(name = "article_id", nullable = false) private Long articleId;
    @Column(nullable = false) private int quantite;
    @Column(name = "quantite_servie", nullable = false) private int quantiteServie;
    @Column(nullable = false, length = 20) private String statut = DEMANDEE;
    @Column(name = "magasin_id") private Long magasinId;
    @Column(name = "traitee_par") private Long traiteePar;
    @Column(name = "traitee_le") private Instant traiteeLe;
    @Column(name = "motif_refus", length = 500) private String motifRefus;

    protected PieceEntretien() {
    }

    public PieceEntretien(Long entretienId, Long articleId, int quantite) {
        this.entretienId = entretienId;
        this.articleId = articleId;
        this.quantite = quantite;
    }

    /** Note la pièce servie : quantité, magasin, auteur et date. */
    public void servir(int quantite, Long magasinId, Long par, Instant quand) {
        this.quantiteServie = quantite;
        this.magasinId = magasinId;
        this.statut = SERVIE;
        this.traiteePar = par;
        this.traiteeLe = quand;
    }

    /** Note le refus de la pièce et son motif. */
    public void refuser(String motif, Long par, Instant quand) {
        this.statut = REFUSEE;
        this.motifRefus = motif;
        this.traiteePar = par;
        this.traiteeLe = quand;
    }

    public Long getId() { return id; }
    public Long getEntretienId() { return entretienId; }
    public Long getArticleId() { return articleId; }
    public int getQuantite() { return quantite; }
    public int getQuantiteServie() { return quantiteServie; }
    public String getStatut() { return statut; }
    public Long getMagasinId() { return magasinId; }
    public Long getTraiteePar() { return traiteePar; }
    public Instant getTraiteeLe() { return traiteeLe; }
    public String getMotifRefus() { return motifRefus; }
}
