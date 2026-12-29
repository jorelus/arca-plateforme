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
import java.time.Instant;

/** Une étape de l'historique d'une demande (qui, quand, quel commentaire ou motif). */
@Entity
@Table(name = "etape_demande", schema = "stock")
public class EtapeDemande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demande_id")
    private Demande demande;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private NatureEtape nature;

    @Column(name = "auteur_id", nullable = false)
    private Long auteurId;

    @Column(name = "date_etape", nullable = false)
    private Instant date;

    @Column(length = 500)
    private String commentaire;

    /** Service seulement : ce que la personne reçoit, et lit avant de signer. */
    @Column(name = "articles_remis", columnDefinition = "text")
    private String articlesRemis;

    protected EtapeDemande() {
    }

    EtapeDemande(Demande demande, NatureEtape nature, Long auteurId, Instant date, String commentaire, String articlesRemis) {
        this.demande = demande;
        this.nature = nature;
        this.auteurId = auteurId;
        this.date = date;
        this.commentaire = commentaire;
        this.articlesRemis = articlesRemis;
    }

    public Long getId() { return id; }
    public NatureEtape getNature() { return nature; }
    public Long getAuteurId() { return auteurId; }
    public Instant getDate() { return date; }
    public Demande getDemande() { return demande; }
    public String getArticlesRemis() { return articlesRemis; }
    public String getCommentaire() { return commentaire; }
}
