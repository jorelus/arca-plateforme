package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Remplacement d'une batterie ou d'un pneu (VEH-07, D-46). */
@Entity
@Table(name = "remplacement_piece", schema = "vehicules")
public class RemplacementPiece extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeRemplacement type;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PositionPneu position;

    @Column(name = "date_remplacement", nullable = false)
    private LocalDate date;

    private Integer kilometrage;

    @Column(length = 100)
    private String reference;

    @Column(length = 150)
    private String fournisseur;

    private BigDecimal cout;

    @Column(name = "prochain_kilometrage")
    private Integer prochainKilometrage;

    @Column(name = "prochaine_date")
    private LocalDate prochaineDate;

    protected RemplacementPiece() {
    }

    public RemplacementPiece(Long vehiculeId) {
        this.vehiculeId = vehiculeId;
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public TypeRemplacement getType() { return type; }
    public void setType(TypeRemplacement type) { this.type = type; }
    public PositionPneu getPosition() { return position; }
    public void setPosition(PositionPneu position) { this.position = position; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public Integer getKilometrage() { return kilometrage; }
    public void setKilometrage(Integer kilometrage) { this.kilometrage = kilometrage; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getFournisseur() { return fournisseur; }
    public void setFournisseur(String fournisseur) { this.fournisseur = fournisseur; }
    public BigDecimal getCout() { return cout; }
    public void setCout(BigDecimal cout) { this.cout = cout; }
    public Integer getProchainKilometrage() { return prochainKilometrage; }
    public void setProchainKilometrage(Integer prochainKilometrage) { this.prochainKilometrage = prochainKilometrage; }
    public LocalDate getProchaineDate() { return prochaineDate; }
    public void setProchaineDate(LocalDate prochaineDate) { this.prochaineDate = prochaineDate; }
}
