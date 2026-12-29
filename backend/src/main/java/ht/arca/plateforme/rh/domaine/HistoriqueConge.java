package ht.arca.plateforme.rh.domaine;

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

/** Ligne de l'historique d'une demande de congé (ajout seul). Remplace la signature manuscrite. */
@Entity
@Table(name = "etape_demande_conge", schema = "rh")
public class HistoriqueConge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demande_id")
    private DemandeConge demande;

    @Column(name = "etape_code", length = 30)
    private String etapeCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NatureHistorique nature;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Avis avis;

    @Column(name = "auteur_id", nullable = false)
    private Long auteurId;

    @Column(nullable = false)
    private Instant date;

    @Column(length = 500)
    private String commentaire;

    /** Nom et fonction du signataire au moment de la signature électronique. */
    @Column(length = 400)
    private String signataire;

    @Column(name = "code_verification", length = 9)
    private String codeVerification;

    protected HistoriqueConge() {
    }

    HistoriqueConge(DemandeConge demande, String etapeCode, NatureHistorique nature, Avis avis, Long auteurId,
                    Instant date, String commentaire) {
        this.demande = demande;
        this.etapeCode = etapeCode;
        this.nature = nature;
        this.avis = avis;
        this.auteurId = auteurId;
        this.date = date;
        this.commentaire = commentaire;
    }

    public Long getId() { return id; }
    public String getEtapeCode() { return etapeCode; }
    public NatureHistorique getNature() { return nature; }
    public Avis getAvis() { return avis; }
    public Long getAuteurId() { return auteurId; }
    public Instant getDate() { return date; }
    public String getCommentaire() { return commentaire; }
    public String getSignataire() { return signataire; }
    public String getCodeVerification() { return codeVerification; }

    /** Signature électronique : posée une seule fois, à l'écriture de la ligne (historique en ajout seul). */
    public void signer(String signataire, String codeVerification) {
        if (this.codeVerification != null) {
            throw new IllegalStateException("Ligne déjà signée.");
        }
        this.signataire = signataire;
        this.codeVerification = codeVerification;
    }

    /** Décision signée sur papier : le nom du signataire, sans code ; {@code auteurId} est la personne qui l'a enregistrée. */
    public void signerSurPapier(String signataire) {
        this.signataire = signataire;
    }
}
