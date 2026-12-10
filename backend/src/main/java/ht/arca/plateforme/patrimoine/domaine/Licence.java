package ht.arca.plateforme.patrimoine.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Licence d'un logiciel : un nombre de postes achetés (RG-23) et, pour un abonnement, une expiration. */
@Entity
@Table(name = "licence", schema = "patrimoine")
public class Licence extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "logiciel_id", nullable = false)
    private Logiciel logiciel;

    @Column(length = 100) private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_licence", nullable = false, length = 20)
    private TypeLicence type;

    @Column(nullable = false) private int postes;
    @Column(name = "date_achat") private LocalDate dateAchat;
    @Column(name = "date_expiration") private LocalDate dateExpiration;
    @Column(length = 150) private String fournisseur;
    @Column(precision = 14, scale = 2) private BigDecimal cout;
    @Column(name = "direction_id", nullable = false) private Long directionId;
    @Column(length = 500) private String observations;
    @Column(nullable = false) private boolean active = true;

    protected Licence() {
    }

    public Licence(Logiciel logiciel, TypeLicence type, int postes, Long directionId) {
        this.logiciel = logiciel;
        this.type = type;
        this.postes = postes;
        this.directionId = directionId;
    }

    public Long getId() { return id; }
    public Logiciel getLogiciel() { return logiciel; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public TypeLicence getType() { return type; }
    public void setType(TypeLicence type) { this.type = type; }
    public int getPostes() { return postes; }
    public void setPostes(int postes) { this.postes = postes; }
    public LocalDate getDateAchat() { return dateAchat; }
    public void setDateAchat(LocalDate dateAchat) { this.dateAchat = dateAchat; }
    public LocalDate getDateExpiration() { return dateExpiration; }
    public void setDateExpiration(LocalDate dateExpiration) { this.dateExpiration = dateExpiration; }
    public String getFournisseur() { return fournisseur; }
    public void setFournisseur(String fournisseur) { this.fournisseur = fournisseur; }
    public BigDecimal getCout() { return cout; }
    public void setCout(BigDecimal cout) { this.cout = cout; }
    public Long getDirectionId() { return directionId; }
    public void setDirectionId(Long directionId) { this.directionId = directionId; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
