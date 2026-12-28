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

/**
 * Bien durable inscrit à l'inventaire (INF-01). Son numéro est unique et ne change jamais (RG-21) ;
 * un bien ne se supprime pas : réformé, il reste à l'inventaire (INF-07).
 */
@Entity
@Table(name = "bien", schema = "patrimoine")
public class Bien extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "numero_inventaire", nullable = false, updatable = false, length = 40)
    private String numeroInventaire;

    @Column(name = "numero_repris", nullable = false, updatable = false)
    private boolean numeroRepris;

    @ManyToOne(optional = false)
    @JoinColumn(name = "categorie_id", nullable = false)
    private Categorie categorie;

    @Column(nullable = false, length = 150)
    private String designation;

    @Column(length = 100) private String marque;
    @Column(length = 100) private String modele;
    @Column(name = "numero_serie", length = 100) private String numeroSerie;
    @Column(name = "date_achat") private LocalDate dateAchat;
    @Column(length = 150) private String fournisseur;
    @Column(name = "valeur_achat", precision = 14, scale = 2) private BigDecimal valeurAchat;
    @Column(name = "fin_garantie") private LocalDate finGarantie;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutBien statut = StatutBien.EN_SERVICE;

    /** Emplacement habituel du bien. */
    @Column(name = "lieu_id") private Long lieuId;

    /** Service gestionnaire : borne les droits du gestionnaire (RG-05). */
    @Column(name = "direction_id", nullable = false) private Long directionId;

    @Column(length = 500) private String observations;

    // Matériel informatique (INF-11)
    @Column(name = "nom_reseau", length = 100) private String nomReseau;
    @Column(name = "adresse_mac", length = 30) private String adresseMac;
    @Column(name = "systeme_exploitation", length = 100) private String systemeExploitation;
    @Column(length = 100) private String processeur;
    @Column(length = 50) private String memoire;
    @Column(length = 50) private String stockage;

    // Réforme (INF-07)
    @Column(name = "date_reforme") private LocalDate dateReforme;
    @Column(name = "decision_reforme", length = 150) private String decisionReforme;
    @Column(name = "motif_reforme", length = 500) private String motifReforme;

    protected Bien() {
    }

    public Bien(String numeroInventaire, boolean numeroRepris, Categorie categorie, String designation, Long directionId) {
        this.numeroInventaire = numeroInventaire;
        this.numeroRepris = numeroRepris;
        this.categorie = categorie;
        this.designation = designation;
        this.directionId = directionId;
    }

    /** Réforme le bien : il ne sert plus, mais reste à l'inventaire avec la décision et le motif. */
    public void reformer(LocalDate date, String decision, String motif) {
        this.statut = StatutBien.REFORME;
        this.dateReforme = date;
        this.decisionReforme = decision;
        this.motifReforme = motif;
    }

    /** Désignation suivie de la marque et du modèle, pour les listes. */
    public String getLibelle() {
        StringBuilder s = new StringBuilder(designation);
        if (marque != null) {
            s.append(' ').append(marque);
        }
        if (modele != null) {
            s.append(' ').append(modele);
        }
        return s.toString();
    }

    public Long getId() { return id; }
    public String getNumeroInventaire() { return numeroInventaire; }
    public boolean isNumeroRepris() { return numeroRepris; }
    public Categorie getCategorie() { return categorie; }
    public void setCategorie(Categorie categorie) { this.categorie = categorie; }
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
    public String getMarque() { return marque; }
    public void setMarque(String marque) { this.marque = marque; }
    public String getModele() { return modele; }
    public void setModele(String modele) { this.modele = modele; }
    public String getNumeroSerie() { return numeroSerie; }
    public void setNumeroSerie(String numeroSerie) { this.numeroSerie = numeroSerie; }
    public LocalDate getDateAchat() { return dateAchat; }
    public void setDateAchat(LocalDate dateAchat) { this.dateAchat = dateAchat; }
    public String getFournisseur() { return fournisseur; }
    public void setFournisseur(String fournisseur) { this.fournisseur = fournisseur; }
    public BigDecimal getValeurAchat() { return valeurAchat; }
    public void setValeurAchat(BigDecimal valeurAchat) { this.valeurAchat = valeurAchat; }
    public LocalDate getFinGarantie() { return finGarantie; }
    public void setFinGarantie(LocalDate finGarantie) { this.finGarantie = finGarantie; }
    public StatutBien getStatut() { return statut; }
    public void setStatut(StatutBien statut) { this.statut = statut; }
    public Long getLieuId() { return lieuId; }
    public void setLieuId(Long lieuId) { this.lieuId = lieuId; }
    public Long getDirectionId() { return directionId; }
    public void setDirectionId(Long directionId) { this.directionId = directionId; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
    public String getNomReseau() { return nomReseau; }
    public void setNomReseau(String nomReseau) { this.nomReseau = nomReseau; }
    public String getAdresseMac() { return adresseMac; }
    public void setAdresseMac(String adresseMac) { this.adresseMac = adresseMac; }
    public String getSystemeExploitation() { return systemeExploitation; }
    public void setSystemeExploitation(String systemeExploitation) { this.systemeExploitation = systemeExploitation; }
    public String getProcesseur() { return processeur; }
    public void setProcesseur(String processeur) { this.processeur = processeur; }
    public String getMemoire() { return memoire; }
    public void setMemoire(String memoire) { this.memoire = memoire; }
    public String getStockage() { return stockage; }
    public void setStockage(String stockage) { this.stockage = stockage; }
    public LocalDate getDateReforme() { return dateReforme; }
    public String getDecisionReforme() { return decisionReforme; }
    public String getMotifReforme() { return motifReforme; }
}
