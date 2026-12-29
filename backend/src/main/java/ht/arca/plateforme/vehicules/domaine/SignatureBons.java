package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.rh.domaine.ComparaisonSignature;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * Reçu signé d'une remise de bons (Orelus, 28 déc. 2026) : qui a reçu quoi, de qui et quand, figé au moment de la
 * signature. La preuve est l'image tracée à l'écran, ou le compte avec lequel la personne a confirmé ; SIGA y appose
 * alors la signature de son dossier RH, si la RH l'a enregistrée.
 */
@Entity
@Immutable
@Table(name = "signature_bons", schema = "vehicules")
public class SignatureBons {

    /** Personne qui signe : son dossier RH si elle en a un, et le compte avec lequel elle a confirmé. */
    public record Signataire(String nom, Long agentId, Long utilisateurId, byte[] image) {
    }

    /** Signature du dossier RH apposée ou comparée, et l'avis de celui qui remet ; vides si l'agent n'en a pas. */
    public record Controle(Long signatureRhId, ComparaisonSignature comparaison, String motifDoute) {
    }

    /** Ce qui est reçu, et de qui. */
    public record Recu(String beneficiaire, String bons, long montant, String remisPar, Long remisParId) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dotation_id")
    private Long dotationId;

    @Column(name = "bon_id")
    private Long bonId;

    @Column(nullable = false, length = 150)
    private String signataire;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(name = "utilisateur_id")
    private Long utilisateurId;

    /** Image PNG ; vide quand la personne a confirmé avec son compte sans signature au dossier RH. */
    private byte[] image;

    @Column(name = "signature_rh_id")
    private Long signatureRhId;

    @Enumerated(EnumType.STRING)
    @Column(length = 12)
    private ComparaisonSignature comparaison;

    @Column(name = "motif_doute", length = 500)
    private String motifDoute;

    @Column(nullable = false, length = 300)
    private String beneficiaire;

    @Column(nullable = false, columnDefinition = "text")
    private String bons;

    @Column(nullable = false)
    private long montant;

    @Column(name = "remis_par", nullable = false, length = 150)
    private String remisPar;

    @Column(name = "remis_par_id")
    private Long remisParId;

    @Column(name = "signe_le", nullable = false)
    private Instant signeLe;

    protected SignatureBons() {
    }

    /** Une seule des deux remises est donnée : {@code dotationId} ou {@code bonId}. */
    public SignatureBons(Long dotationId, Long bonId, Signataire s, Controle c, Recu r, Instant signeLe) {
        this.dotationId = dotationId;
        this.bonId = bonId;
        this.signataire = s.nom();
        this.agentId = s.agentId();
        this.utilisateurId = s.utilisateurId();
        this.image = s.image();
        this.signatureRhId = c.signatureRhId();
        this.comparaison = c.comparaison();
        this.motifDoute = c.motifDoute();
        this.beneficiaire = r.beneficiaire();
        this.bons = r.bons();
        this.montant = r.montant();
        this.remisPar = r.remisPar();
        this.remisParId = r.remisParId();
        this.signeLe = signeLe;
    }

    public Long getId() { return id; }
    public Long getDotationId() { return dotationId; }
    public Long getBonId() { return bonId; }
    public String getSignataire() { return signataire; }
    public Long getAgentId() { return agentId; }
    public Long getUtilisateurId() { return utilisateurId; }
    public byte[] getImage() { return image; }
    public Long getSignatureRhId() { return signatureRhId; }
    public boolean isAVerifier() { return comparaison == ComparaisonSignature.A_VERIFIER; }
    public String getMotifDoute() { return motifDoute; }
    public String getBeneficiaire() { return beneficiaire; }
    public String getBons() { return bons; }
    public long getMontant() { return montant; }
    public String getRemisPar() { return remisPar; }
    public Instant getSigneLe() { return signeLe; }
}
