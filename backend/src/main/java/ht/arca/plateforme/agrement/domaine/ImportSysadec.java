package ht.arca.plateforme.agrement.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Un passage de l'import SYSADEC (la nuit, ou lancé par un agent). */
@Entity
@Table(name = "import_sysadec", schema = "agrement")
public class ImportSysadec {

    public static final String EN_COURS = "EN_COURS";
    public static final String REUSSI = "REUSSI";
    public static final String ECHEC = "ECHEC";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String source;

    @Column(nullable = false)
    private Instant debut;

    private Instant fin;

    @Column(nullable = false, length = 20)
    private String statut = EN_COURS;

    private int lues;
    private int nouveautes;
    private int changements;
    private int disparues;

    @Column(length = 1000)
    private String message;

    @Column(name = "lance_par")
    private Long lancePar;

    protected ImportSysadec() {
    }

    public ImportSysadec(String source, Instant debut, Long lancePar) {
        this.source = source;
        this.debut = debut;
        this.lancePar = lancePar;
    }

    public void terminer(String statut, Instant fin, String message) {
        this.statut = statut;
        this.fin = fin;
        this.message = message == null || message.length() <= 1000 ? message : message.substring(0, 1000);
    }

    /** Enregistre le bilan du lot. */
    public void compter(int lues, int nouveautes, int changements, int disparues) {
        this.lues = lues;
        this.nouveautes = nouveautes;
        this.changements = changements;
        this.disparues = disparues;
    }

    public Long getId() { return id; }
    public String getSource() { return source; }
    public Instant getDebut() { return debut; }
    public Instant getFin() { return fin; }
    public String getStatut() { return statut; }
    public int getLues() { return lues; }
    public int getNouveautes() { return nouveautes; }
    public int getChangements() { return changements; }
    public int getDisparues() { return disparues; }
    public String getMessage() { return message; }
    public Long getLancePar() { return lancePar; }
}
