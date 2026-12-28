package ht.arca.plateforme.agrement.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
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
import java.time.LocalDate;

/**
 * Certificat d'agrément numéroté (CER-04). Il garde une copie de ce qui a été imprimé : une
 * réimpression reproduit l'original même si le modèle ou le signataire ont changé depuis.
 */
@Entity
@Table(name = "certificat", schema = "agrement")
public class Certificat extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30, updatable = false)
    private String numero;

    @Column(nullable = false, updatable = false)
    private int annee;

    @Column(nullable = false, updatable = false)
    private int rang;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "compagnie_id", nullable = false, updatable = false)
    private Compagnie compagnie;

    @Column(name = "decision_id", nullable = false, updatable = false)
    private Long decisionId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "type_compagnie_id", nullable = false, updatable = false)
    private TypeCompagnie type;

    @Column(name = "modele_id", nullable = false, updatable = false)
    private Long modeleId;

    @Column(name = "date_emission", nullable = false, updatable = false)
    private LocalDate dateEmission;

    @Column(name = "raison_sociale", nullable = false, length = 200, updatable = false)
    private String raisonSociale;

    @Column(nullable = false, length = 200, updatable = false)
    private String titre;

    @Column(nullable = false, length = 6000, updatable = false)
    private String texte;

    @Column(name = "mention_bas", length = 500, updatable = false)
    private String mentionBas;

    @Column(name = "signataire_nom", nullable = false, length = 150, updatable = false)
    private String signataireNom;

    @Column(name = "signataire_fonction", nullable = false, length = 150, updatable = false)
    private String signataireFonction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutCertificat statut = StatutCertificat.VALIDE;

    @Column(name = "motif_annulation", length = 500)
    private String motifAnnulation;

    @Column(name = "annule_le")
    private Instant annuleLe;

    @Column(name = "annule_par")
    private Long annulePar;

    @Column(name = "direction_id", nullable = false, updatable = false)
    private Long directionId;

    protected Certificat() {
    }

    public Certificat(String numero, int annee, int rang, Compagnie compagnie, Long decisionId, Long modeleId,
                      LocalDate dateEmission, String titre, String texte, String mentionBas, String signataireNom,
                      String signataireFonction) {
        this.numero = numero;
        this.annee = annee;
        this.rang = rang;
        this.compagnie = compagnie;
        this.decisionId = decisionId;
        this.type = compagnie.getType();
        this.modeleId = modeleId;
        this.dateEmission = dateEmission;
        this.raisonSociale = compagnie.getRaisonSociale();
        this.titre = titre;
        this.texte = texte;
        this.mentionBas = mentionBas;
        this.signataireNom = signataireNom;
        this.signataireFonction = signataireFonction;
        this.directionId = compagnie.getDirectionId();
    }

    /** Annule le certificat ; il reste au registre avec le motif, la date et l'auteur. */
    public void annuler(String motif, Instant le, Long par) {
        this.statut = StatutCertificat.ANNULE;
        this.motifAnnulation = motif;
        this.annuleLe = le;
        this.annulePar = par;
    }

    public Long getId() { return id; }
    public String getNumero() { return numero; }
    public int getAnnee() { return annee; }
    public int getRang() { return rang; }
    public Compagnie getCompagnie() { return compagnie; }
    public Long getDecisionId() { return decisionId; }
    public TypeCompagnie getType() { return type; }
    public Long getModeleId() { return modeleId; }
    public LocalDate getDateEmission() { return dateEmission; }
    public String getRaisonSociale() { return raisonSociale; }
    public String getTitre() { return titre; }
    public String getTexte() { return texte; }
    public String getMentionBas() { return mentionBas; }
    public String getSignataireNom() { return signataireNom; }
    public String getSignataireFonction() { return signataireFonction; }
    public StatutCertificat getStatut() { return statut; }
    public void setStatut(StatutCertificat statut) { this.statut = statut; }
    public String getMotifAnnulation() { return motifAnnulation; }
    public Instant getAnnuleLe() { return annuleLe; }
    public Long getAnnulePar() { return annulePar; }
    public Long getDirectionId() { return directionId; }
}
