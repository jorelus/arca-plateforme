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

/** Achat en gros ou contrôle de la réserve de carburant (Orelus, 28 déc. 2026). */
@Entity
@Table(name = "mouvement_reserve", schema = "vehicules")
public class MouvementReserve extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TypeMouvementReserve type;

    @Column(name = "date_mouvement", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Carburant carburant;

    /** Gallons achetés, ou écart du contrôle : négatif s'il en manque. */
    @Column(nullable = false)
    private BigDecimal gallons;

    @Column(nullable = false)
    private BigDecimal montant;

    /** Gallons mesurés, pour un contrôle. */
    private BigDecimal mesure;

    /** Somme des écarts sur 30 jours, ce contrôle compris ; vide pour un achat. */
    @Column(name = "ecart_cumule")
    private BigDecimal ecartCumule;

    /** Écart accepté le jour du contrôle. */
    @Column(name = "ecart_accepte")
    private BigDecimal ecartAccepte;

    /** L'écart dépasse ce qui est accepté. */
    @Column(nullable = false)
    private boolean anormal;

    @Column(length = 150)
    private String fournisseur;

    @Column(length = 100)
    private String facture;

    @Column(length = 500)
    private String observations;

    protected MouvementReserve() {
    }

    public MouvementReserve(TypeMouvementReserve type, Carburant carburant) {
        this.type = type;
        this.carburant = carburant;
    }

    public Long getId() { return id; }
    public TypeMouvementReserve getType() { return type; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public Carburant getCarburant() { return carburant; }
    public BigDecimal getGallons() { return gallons; }
    public void setGallons(BigDecimal gallons) { this.gallons = gallons; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    public BigDecimal getMesure() { return mesure; }
    public void setMesure(BigDecimal mesure) { this.mesure = mesure; }
    public BigDecimal getEcartCumule() { return ecartCumule; }
    public BigDecimal getEcartAccepte() { return ecartAccepte; }
    public boolean isAnormal() { return anormal; }

    /** Garde le jugement du jour : un réglage changé ensuite ne le modifie pas. */
    public void juger(BigDecimal cumule, BigDecimal accepte, boolean anormal) {
        this.ecartCumule = cumule;
        this.ecartAccepte = accepte;
        this.anormal = anormal;
    }

    public String getFournisseur() { return fournisseur; }
    public void setFournisseur(String fournisseur) { this.fournisseur = fournisseur; }
    public String getFacture() { return facture; }
    public void setFacture(String facture) { this.facture = facture; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
