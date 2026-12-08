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
import java.time.LocalDate;

/**
 * Attribution d'un rôle à un utilisateur, avec sa portée (une direction ou toute l'ARCA)
 * et sa période (annexe A.5). Une date de fin couvre les intérims (D-13).
 */
@Entity
@Table(name = "utilisateur_role", schema = "socle")
public class AttributionRole extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "role_id")
    private Role role;

    /** Vide : toute l'ARCA. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "direction_id")
    private Direction direction;

    @Column(name = "inclut_sous_directions", nullable = false)
    private boolean inclutSousDirections = true;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(name = "attribue_par")
    private Long attribuePar;

    @Column(length = 255)
    private String motif;

    @Column(name = "retiree_le")
    private java.time.Instant retireeLe;

    @Column(name = "retiree_par")
    private Long retireePar;

    protected AttributionRole() {
    }

    public AttributionRole(Utilisateur utilisateur, Role role, Direction direction, LocalDate dateDebut) {
        this.utilisateur = utilisateur;
        this.role = role;
        this.direction = direction;
        this.dateDebut = dateDebut;
    }

    /** Vrai si l'attribution est en vigueur à la date donnée (bornes incluses) et n'a pas été retirée. */
    public boolean estActiveLe(LocalDate jour) {
        return retireeLe == null && !dateDebut.isAfter(jour) && (dateFin == null || !dateFin.isBefore(jour));
    }

    public void retirer(java.time.Instant le, Long par) {
        this.retireeLe = le;
        this.retireePar = par;
    }

    public boolean estRetiree() { return retireeLe != null; }
    public java.time.Instant getRetireeLe() { return retireeLe; }
    public Long getRetireePar() { return retireePar; }

    public Long getId() { return id; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public Role getRole() { return role; }
    public Direction getDirection() { return direction; }
    public boolean isInclutSousDirections() { return inclutSousDirections; }
    public void setInclutSousDirections(boolean inclutSousDirections) { this.inclutSousDirections = inclutSousDirections; }
    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public Long getAttribuePar() { return attribuePar; }
    public void setAttribuePar(Long attribuePar) { this.attribuePar = attribuePar; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
}
