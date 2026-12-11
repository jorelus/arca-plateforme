package ht.arca.plateforme.agrement.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Paramètres du module (une seule ligne) : signataire imprimé sur le certificat (CER-06),
 * seuil de ressemblance des noms (D-27) et format du numéro (CER-04).
 */
@Entity
@Table(name = "parametres", schema = "agrement")
@EntityListeners(AuditingEntityListener.class)
public class ParametresAgrement {

    public static final short ID = 1;

    @Id
    private Short id;

    @Column(name = "signataire_nom", length = 150)
    private String signataireNom;

    @Column(name = "signataire_fonction", length = 150)
    private String signataireFonction;

    @Column(name = "seuil_similarite", nullable = false, precision = 3, scale = 2)
    private BigDecimal seuilSimilarite;

    @Column(name = "format_numero", nullable = false, length = 30)
    private String formatNumero;

    @LastModifiedDate
    @Column(name = "modifie_le")
    private Instant modifieLe;

    @LastModifiedBy
    @Column(name = "modifie_par")
    private Long modifiePar;

    @Version
    @Column(nullable = false)
    private int version;

    protected ParametresAgrement() {
    }

    public Short getId() { return id; }
    public String getSignataireNom() { return signataireNom; }
    public void setSignataireNom(String signataireNom) { this.signataireNom = signataireNom; }
    public String getSignataireFonction() { return signataireFonction; }
    public void setSignataireFonction(String signataireFonction) { this.signataireFonction = signataireFonction; }
    public BigDecimal getSeuilSimilarite() { return seuilSimilarite; }
    public void setSeuilSimilarite(BigDecimal seuilSimilarite) { this.seuilSimilarite = seuilSimilarite; }
    public String getFormatNumero() { return formatNumero; }
    public void setFormatNumero(String formatNumero) { this.formatNumero = formatNumero; }
    public Instant getModifieLe() { return modifieLe; }
    public Long getModifiePar() { return modifiePar; }
    public int getVersion() { return version; }
}
