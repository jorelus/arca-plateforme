package ht.arca.plateforme.socle.domaine;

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
import java.time.LocalDate;
import java.time.ZoneId;

/** Une entité de l'organigramme : Direction générale, direction, unité, service ou section (annexe A.2). */
@Entity
@Table(name = "direction", schema = "socle")
public class Direction extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 150)
    private String libelle;

    @Column(length = 20)
    private String sigle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeDirection type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Direction parent;

    @Column(name = "responsable_id")
    private Long responsableId;

    /** Directeur général adjoint : seulement sur la Direction générale. */
    @Column(name = "adjoint_id")
    private Long adjointId;

    /** Implantation hors du siège ; vide = celle de l'entité de rattachement. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Departement departement;

    @Column(length = 100)
    private String localite;

    @Column(nullable = false)
    private boolean actif = true;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut = LocalDate.now(ZoneId.of("America/Port-au-Prince"));

    @Column(name = "date_fin")
    private LocalDate dateFin;

    protected Direction() {
    }

    public Departement getDepartement() { return departement; }
    public void setDepartement(Departement departement) { this.departement = departement; }
    public String getLocalite() { return localite; }
    public void setLocalite(String localite) { this.localite = localite; }

    /** Département effectif : le sien, sinon celui de l'entité de rattachement (vide pour le siège). */
    public Departement departementEffectif() {
        // Accesseurs, pas les champs : le parent peut être un mandataire Hibernate.
        for (Direction d = this; d != null; d = d.getParent()) {
            if (d.getDepartement() != null) {
                return d.getDepartement();
            }
        }
        return null;
    }

    public Direction(String code, String libelle, TypeDirection type, Direction parent) {
        this.code = code;
        this.libelle = libelle;
        this.type = type;
        this.parent = parent;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getSigle() { return sigle; }
    public void setSigle(String sigle) { this.sigle = sigle; }
    public TypeDirection getType() { return type; }
    public void setType(TypeDirection type) { this.type = type; }
    public Direction getParent() { return parent; }
    public void setParent(Direction parent) { this.parent = parent; }
    public Long getResponsableId() { return responsableId; }
    public void setResponsableId(Long responsableId) { this.responsableId = responsableId; }
    public Long getAdjointId() { return adjointId; }
    public void setAdjointId(Long adjointId) { this.adjointId = adjointId; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
}
