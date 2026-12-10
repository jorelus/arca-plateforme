package ht.arca.plateforme.agrement.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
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

/** Compagnie inscrite au registre des agréments (CER-03). */
@Entity
@Table(name = "compagnie", schema = "agrement")
public class Compagnie extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "raison_sociale", nullable = false, length = 200)
    private String raisonSociale;

    /** Clé de comparaison des noms (D-27) : recalculée à chaque changement de raison sociale. */
    @Column(name = "nom_normalise", nullable = false, length = 200)
    private String nomNormalise;

    @Column(length = 30)
    private String sigle;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "type_compagnie_id", nullable = false)
    private TypeCompagnie type;

    @Column(name = "identifiant_legal", length = 50)
    private String identifiantLegal;

    @Column(length = 300)
    private String adresse;

    @Column(length = 50)
    private String telephone;

    @Column(length = 150)
    private String courriel;

    @Column(length = 150)
    private String representant;

    @Column(name = "sysadec_id", unique = true, length = 50)
    private String sysadecId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutCompagnie statut = StatutCompagnie.AGREEE;

    @Column(name = "fiche_controlee", nullable = false)
    private boolean ficheControlee = true;

    @Column(name = "motif_annulation", length = 500)
    private String motifAnnulation;

    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    protected Compagnie() {
    }

    public Compagnie(String raisonSociale, String nomNormalise, TypeCompagnie type, Long directionId) {
        this.raisonSociale = raisonSociale;
        this.nomNormalise = nomNormalise;
        this.type = type;
        this.directionId = directionId;
    }

    /** Vrai si le nom de la compagnie est encore pris : toute fiche sauf une fiche annulée (D-26). */
    public boolean bloqueLeNom() {
        return statut != StatutCompagnie.ANNULEE;
    }

    public Long getId() { return id; }
    public String getRaisonSociale() { return raisonSociale; }
    public void setRaisonSociale(String raisonSociale, String nomNormalise) {
        this.raisonSociale = raisonSociale;
        this.nomNormalise = nomNormalise;
    }
    public String getNomNormalise() { return nomNormalise; }
    public String getSigle() { return sigle; }
    public void setSigle(String sigle) { this.sigle = sigle; }
    public TypeCompagnie getType() { return type; }
    public void setType(TypeCompagnie type) { this.type = type; }
    public String getIdentifiantLegal() { return identifiantLegal; }
    public void setIdentifiantLegal(String identifiantLegal) { this.identifiantLegal = identifiantLegal; }
    public String getAdresse() { return adresse; }
    public void setAdresse(String adresse) { this.adresse = adresse; }
    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }
    public String getCourriel() { return courriel; }
    public void setCourriel(String courriel) { this.courriel = courriel; }
    public String getRepresentant() { return representant; }
    public void setRepresentant(String representant) { this.representant = representant; }
    public String getSysadecId() { return sysadecId; }
    public void setSysadecId(String sysadecId) { this.sysadecId = sysadecId; }
    public StatutCompagnie getStatut() { return statut; }
    public void setStatut(StatutCompagnie statut) { this.statut = statut; }
    public boolean isFicheControlee() { return ficheControlee; }
    public void setFicheControlee(boolean ficheControlee) { this.ficheControlee = ficheControlee; }
    public String getMotifAnnulation() { return motifAnnulation; }
    public void setMotifAnnulation(String motifAnnulation) { this.motifAnnulation = motifAnnulation; }
    public Long getDirectionId() { return directionId; }
    public void setDirectionId(Long directionId) { this.directionId = directionId; }
}
