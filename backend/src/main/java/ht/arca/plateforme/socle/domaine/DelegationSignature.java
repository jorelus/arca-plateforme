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

/**
 * Signature du DG déléguée à un DGA pour une affaire courante, pendant une absence (décret du 17 mai 2005, art. 167 à 170).
 * Elle vise la personne, pas la fonction, et a toujours une fin.
 */
@Entity
@Table(name = "delegation_signature", schema = "socle")
public class DelegationSignature {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "permission_id")
    private Permission permission;

    @Column(name = "beneficiaire_id", nullable = false)
    private Long beneficiaireId;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    /** Dernier jour compris. */
    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    /** Absence ou empêchement du DG, en quelques mots. */
    @Column(nullable = false, length = 200)
    private String absence;

    /** Numéro et date du Journal officiel. */
    @Column(nullable = false, length = 200)
    private String publication;

    /** Consignes du DG : SIGA les montre au DGA, sans pouvoir les vérifier. */
    @Column(length = 500)
    private String precisions;

    @Column(name = "accordee_par", nullable = false)
    private Long accordeePar;

    @Column(name = "accordee_le", nullable = false)
    private Instant accordeeLe;

    @Column(name = "retiree_par")
    private Long retireePar;

    @Column(name = "retiree_le")
    private Instant retireeLe;

    protected DelegationSignature() {
    }

    public DelegationSignature(Permission permission, Long beneficiaireId, LocalDate dateDebut, LocalDate dateFin,
                               String absence, String publication, String precisions, Long accordeePar, Instant accordeeLe) {
        this.permission = permission;
        this.beneficiaireId = beneficiaireId;
        this.dateDebut = dateDebut;
        this.dateFin = dateFin;
        this.absence = absence;
        this.publication = publication;
        this.precisions = precisions;
        this.accordeePar = accordeePar;
        this.accordeeLe = accordeeLe;
    }

    public void retirer(Long par, Instant le) {
        this.retireePar = par;
        this.retireeLe = le;
    }

    /** Ni retirée ni échue ; elle peut commencer plus tard. */
    public boolean ouverte(LocalDate jour) {
        return retireeLe == null && !dateFin.isBefore(jour);
    }

    public Long getId() { return id; }
    public Permission getPermission() { return permission; }
    public Long getBeneficiaireId() { return beneficiaireId; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public String getAbsence() { return absence; }
    public String getPublication() { return publication; }
    public String getPrecisions() { return precisions; }
    public Long getAccordeePar() { return accordeePar; }
    public Instant getAccordeeLe() { return accordeeLe; }
    public Long getRetireePar() { return retireePar; }
    public Instant getRetireeLe() { return retireeLe; }
}
