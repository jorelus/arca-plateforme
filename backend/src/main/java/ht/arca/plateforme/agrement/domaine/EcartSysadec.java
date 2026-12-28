package ht.arca.plateforme.agrement.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Écart entre SYSADEC et le registre, à accepter ou rejeter par un agent habilité : rien n'est
 * écrit dans le registre sans validation (section 8.4).
 */
@Entity
@Table(name = "ecart_sysadec", schema = "agrement")
public class EcartSysadec {

    public enum Nature { NOUVELLE, CHANGEMENT, DISPARUE }

    public enum Statut { EN_ATTENTE, ACCEPTE, REJETE, DEPASSE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "import_id", nullable = false)
    private Long importId;

    @Column(name = "sysadec_id", nullable = false, length = 50)
    private String sysadecId;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Nature nature;

    @Column(name = "compagnie_id")
    private Long compagnieId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> donnees;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> differences;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut = Statut.EN_ATTENTE;

    @Column(length = 500)
    private String motif;

    @Column(name = "detecte_le", nullable = false)
    private Instant detecteLe;

    @Column(name = "traite_le")
    private Instant traiteLe;

    @Column(name = "traite_par")
    private Long traitePar;

    @Version
    @Column(nullable = false)
    private int version;

    protected EcartSysadec() {
    }

    public EcartSysadec(Long importId, String sysadecId, Nature nature, Long compagnieId, Map<String, Object> donnees,
                        Map<String, Object> differences, Instant detecteLe) {
        this.importId = importId;
        this.sysadecId = sysadecId;
        this.nature = nature;
        this.compagnieId = compagnieId;
        this.donnees = donnees;
        this.differences = differences;
        this.detecteLe = detecteLe;
    }

    /** Un nouvel import a vu la même chose, avec des données peut-être plus récentes. */
    public void actualiser(Long importId, Nature nature, Long compagnieId, Map<String, Object> donnees,
                           Map<String, Object> differences, Instant le) {
        this.importId = importId;
        this.nature = nature;
        this.compagnieId = compagnieId;
        this.donnees = donnees;
        this.differences = differences;
        this.detecteLe = le;
    }

    /** Enregistre l'issue donnée à l'écart, avec son motif, sa date et son auteur. */
    public void traiter(Statut statut, String motif, Instant le, Long par) {
        this.statut = statut;
        this.motif = motif;
        this.traiteLe = le;
        this.traitePar = par;
    }

    public Long getId() { return id; }
    public Long getImportId() { return importId; }
    public String getSysadecId() { return sysadecId; }
    public Nature getNature() { return nature; }
    public Long getCompagnieId() { return compagnieId; }
    public Map<String, Object> getDonnees() { return donnees; }
    public Map<String, Object> getDifferences() { return differences; }
    public Statut getStatut() { return statut; }
    public String getMotif() { return motif; }
    public Instant getDetecteLe() { return detecteLe; }
    public Instant getTraiteLe() { return traiteLe; }
    public Long getTraitePar() { return traitePar; }
    public int getVersion() { return version; }
}
