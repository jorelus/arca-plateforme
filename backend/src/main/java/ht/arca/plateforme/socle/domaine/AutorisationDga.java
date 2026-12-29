package ht.arca.plateforme.socle.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** Pouvoir que le DG donne au DGA, pour une période ou jusqu'à son retrait. Elle vise la fonction, pas la personne. */
@Entity
@Table(name = "autorisation_dga", schema = "socle")
public class AutorisationDga {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "permission_id")
    private Permission permission;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    /** Dernier jour compris ; vide : jusqu'au retrait. */
    @Column(name = "date_fin")
    private LocalDate dateFin;

    /** Limites écrites par le DG (décret, art. 163.3) : SIGA les montre au DGA, sans pouvoir les vérifier. */
    @Column(nullable = false, length = 500)
    private String limites;

    @Column(name = "accordee_par", nullable = false)
    private Long accordeePar;

    @Column(name = "accordee_le", nullable = false)
    private Instant accordeeLe;

    @Column(name = "retiree_par")
    private Long retireePar;

    @Column(name = "retiree_le")
    private Instant retireeLe;

    protected AutorisationDga() {
    }

    public AutorisationDga(Permission permission, LocalDate dateDebut, LocalDate dateFin, String limites,
                           Long accordeePar, Instant accordeeLe) {
        this.permission = permission;
        this.dateDebut = dateDebut;
        this.dateFin = dateFin;
        this.limites = limites;
        this.accordeePar = accordeePar;
        this.accordeeLe = accordeeLe;
    }

    public void retirer(Long par, Instant le) {
        this.retireePar = par;
        this.retireeLe = le;
    }

    /** Ni retirée ni échue ; elle peut commencer plus tard. */
    public boolean ouverte(LocalDate jour) {
        return retireeLe == null && (dateFin == null || !dateFin.isBefore(jour));
    }

    public Long getId() { return id; }
    public Permission getPermission() { return permission; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public String getLimites() { return limites; }
    public Long getAccordeePar() { return accordeePar; }
    public Instant getAccordeeLe() { return accordeeLe; }
    public Long getRetireePar() { return retireePar; }
    public Instant getRetireeLe() { return retireeLe; }
}
