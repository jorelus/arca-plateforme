package ht.arca.plateforme.agrement.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Une impression d'un certificat, avec l'empreinte SHA-256 du PDF remis. En ajout seul. */
@Entity
@Table(name = "impression", schema = "agrement")
public class Impression {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "certificat_id", nullable = false, updatable = false)
    private Long certificatId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private NatureImpression nature;

    @Column(length = 500, updatable = false)
    private String motif;

    @Column(name = "empreinte_sha256", nullable = false, length = 64, updatable = false)
    private String empreinteSha256;

    @Column(nullable = false, updatable = false)
    private int taille;

    @Column(name = "imprime_le", nullable = false, updatable = false)
    private Instant imprimeLe;

    @Column(name = "imprime_par", updatable = false)
    private Long imprimePar;

    protected Impression() {
    }

    public Impression(Long certificatId, NatureImpression nature, String motif, String empreinteSha256, int taille,
                      Instant imprimeLe, Long imprimePar) {
        this.certificatId = certificatId;
        this.nature = nature;
        this.motif = motif;
        this.empreinteSha256 = empreinteSha256;
        this.taille = taille;
        this.imprimeLe = imprimeLe;
        this.imprimePar = imprimePar;
    }

    public Long getId() { return id; }
    public Long getCertificatId() { return certificatId; }
    public NatureImpression getNature() { return nature; }
    public String getMotif() { return motif; }
    public String getEmpreinteSha256() { return empreinteSha256; }
    public int getTaille() { return taille; }
    public Instant getImprimeLe() { return imprimeLe; }
    public Long getImprimePar() { return imprimePar; }
}
