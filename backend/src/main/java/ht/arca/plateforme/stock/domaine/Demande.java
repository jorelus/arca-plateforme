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

/**
 * Demande de fournitures d'un service (STK-03). Elle n'est servie qu'après la validation du chef
 * du service demandeur, puis du directeur (D-31, RG-15).
 */
@Entity
@Table(name = "demande", schema = "stock")
public class Demande extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Service demandeur. */
    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Column(name = "demandeur_id", nullable = false)
    private Long demandeurId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "magasin_id")
    private Magasin magasin;

    @Column(length = 500)
    private String objet;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private StatutDemande statut = StatutDemande.SOUMISE;

    @Column(name = "soumise_le", nullable = false)
    private Instant soumiseLe;

    @OneToMany(mappedBy = "demande", cascade = CascadeType.ALL, orphanRemoval = false)
    @OrderBy("id")
    private List<LigneDemande> lignes = new ArrayList<>();

    @OneToMany(mappedBy = "demande", cascade = CascadeType.ALL, orphanRemoval = false)
    @OrderBy("date, id")
    private List<EtapeDemande> etapes = new ArrayList<>();

    protected Demande() {
    }

    public Demande(Long directionId, Long demandeurId, Magasin magasin, String objet, Instant soumiseLe) {
        this.directionId = directionId;
        this.demandeurId = demandeurId;
        this.magasin = magasin;
        this.objet = objet;
        this.soumiseLe = soumiseLe;
    }

    public LigneDemande ajouterLigne(Article article, int quantite) {
        LigneDemande l = new LigneDemande(this, article, quantite);
        lignes.add(l);
        return l;
    }

    public void etape(NatureEtape nature, Long auteurId, Instant date, String commentaire) {
        etapes.add(new EtapeDemande(this, nature, auteurId, date, commentaire, null));
    }

    /** Des articles ont été remis : la personne qui les reçoit signe. */
    public void etapeDeService(Long auteurId, Instant date, String articlesRemis) {
        etapes.add(new EtapeDemande(this, NatureEtape.SERVICE, auteurId, date, null, articlesRemis));
    }

    public boolean toutServi() {
        return lignes.stream().allMatch(l -> l.getReste() == 0);
    }

    public Long getId() { return id; }
    public Long getDirectionId() { return directionId; }
    public Long getDemandeurId() { return demandeurId; }
    public Magasin getMagasin() { return magasin; }
    public String getObjet() { return objet; }
    public StatutDemande getStatut() { return statut; }
    public void setStatut(StatutDemande statut) { this.statut = statut; }
    public Instant getSoumiseLe() { return soumiseLe; }
    public List<LigneDemande> getLignes() { return lignes; }
    public List<EtapeDemande> getEtapes() { return etapes; }
}
