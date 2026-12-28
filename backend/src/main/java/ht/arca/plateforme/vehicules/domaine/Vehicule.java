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

/** Véhicule du parc (VEH-01). Il ne se supprime pas : sorti du parc, il est réformé. */
@Entity
@Table(name = "vehicule", schema = "vehicules")
public class Vehicule extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String immatriculation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeVehicule type;

    @Column(nullable = false, length = 100)
    private String marque;

    @Column(nullable = false, length = 100)
    private String modele;

    private Integer annee;

    @Column(length = 50)
    private String couleur;

    @Column(name = "numero_chassis", length = 50)
    private String numeroChassis;

    @Column(name = "numero_moteur", length = 50)
    private String numeroMoteur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Carburant carburant;

    private Integer places;

    @Column(nullable = false)
    private int kilometrage;

    @Column(name = "date_acquisition")
    private LocalDate dateAcquisition;

    @Column(length = 150)
    private String fournisseur;

    @Column(name = "valeur_acquisition")
    private BigDecimal valeurAcquisition;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutVehicule statut;

    @Column(length = 500)
    private String observations;

    @Column(name = "date_reforme")
    private LocalDate dateReforme;

    @Column(name = "decision_reforme", length = 150)
    private String decisionReforme;

    @Column(name = "motif_reforme", length = 500)
    private String motifReforme;

    /** Vides quand le véhicule n'est pas hors service, ou l'est depuis avant ce suivi. */
    @Column(name = "hors_service_le")
    private LocalDate horsServiceLe;

    @Column(name = "hors_service_motif", length = 500)
    private String horsServiceMotif;

    /** Décision du directeur dont relève le parc. */
    @Column(name = "hors_service_dab", nullable = false)
    private boolean horsServiceDab;

    /** Vide pour un véhicule enregistré avant le suivi des réceptions. */
    @Enumerated(EnumType.STRING)
    @Column(name = "mode_acquisition", length = 20)
    private ModeAcquisition modeAcquisition;

    @Column(name = "date_reception")
    private LocalDate dateReception;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat_reception", length = 10)
    private EtatReception etatReception;

    /** Dossier RH de l'agent qui a reçu le véhicule. */
    @Column(name = "recu_par_id")
    private Long recuParId;

    /** Reçu avant sa plaque : l'immatriculation est un repère tiré du châssis. */
    @Column(name = "plaque_en_attente", nullable = false)
    private boolean plaqueEnAttente;

    protected Vehicule() {
    }

    public Vehicule(String immatriculation, int kilometrage) {
        this.immatriculation = immatriculation;
        this.kilometrage = kilometrage;
    }

    /** Sortie définitive du parc, sur décision. */
    public void reformer(LocalDate date, String decision, String motif) {
        this.statut = StatutVehicule.REFORME;
        this.dateReforme = date;
        this.decisionReforme = decision;
        this.motifReforme = motif;
    }

    /** Retire le véhicule de l'usage et retient si la décision vient du directeur. */
    public void mettreHorsService(LocalDate date, String motif, boolean parLeDirecteur) {
        this.statut = StatutVehicule.HORS_SERVICE;
        this.horsServiceLe = date;
        this.horsServiceMotif = motif;
        this.horsServiceDab = parLeDirecteur;
    }

    /** Remet le véhicule en service et efface la mise hors service. */
    public void remettreEnService() {
        this.statut = StatutVehicule.EN_SERVICE;
        this.horsServiceLe = null;
        this.horsServiceMotif = null;
        this.horsServiceDab = false;
    }

    /** Une réparation ne lève pas la décision du directeur. */
    public void sortirDuGarage() {
        if (horsServiceDab) {
            this.statut = StatutVehicule.HORS_SERVICE;
        } else {
            remettreEnService();
        }
    }

    /** « AA-12345 · Toyota Hilux », pour les listes et les messages. */
    public String getLibelle() {
        return immatriculation + " · " + marque + " " + modele;
    }

    /** Arrivée à l'ARCA. */
    public void recevoir(ModeAcquisition mode, LocalDate date, EtatReception etat, Long recuParId) {
        this.modeAcquisition = mode;
        this.dateReception = date;
        this.etatReception = etat;
        this.recuParId = recuParId;
    }

    public ModeAcquisition getModeAcquisition() { return modeAcquisition; }
    public LocalDate getDateReception() { return dateReception; }
    public EtatReception getEtatReception() { return etatReception; }
    public Long getRecuParId() { return recuParId; }
    public boolean isPlaqueEnAttente() { return plaqueEnAttente; }
    public void setPlaqueEnAttente(boolean plaqueEnAttente) { this.plaqueEnAttente = plaqueEnAttente; }
    public Long getId() { return id; }
    public String getImmatriculation() { return immatriculation; }
    public void setImmatriculation(String immatriculation) { this.immatriculation = immatriculation; }
    public TypeVehicule getType() { return type; }
    public void setType(TypeVehicule type) { this.type = type; }
    public String getMarque() { return marque; }
    public void setMarque(String marque) { this.marque = marque; }
    public String getModele() { return modele; }
    public void setModele(String modele) { this.modele = modele; }
    public Integer getAnnee() { return annee; }
    public void setAnnee(Integer annee) { this.annee = annee; }
    public String getCouleur() { return couleur; }
    public void setCouleur(String couleur) { this.couleur = couleur; }
    public String getNumeroChassis() { return numeroChassis; }
    public void setNumeroChassis(String numeroChassis) { this.numeroChassis = numeroChassis; }
    public String getNumeroMoteur() { return numeroMoteur; }
    public void setNumeroMoteur(String numeroMoteur) { this.numeroMoteur = numeroMoteur; }
    public Carburant getCarburant() { return carburant; }
    public void setCarburant(Carburant carburant) { this.carburant = carburant; }
    public Integer getPlaces() { return places; }
    public void setPlaces(Integer places) { this.places = places; }
    public int getKilometrage() { return kilometrage; }
    public void setKilometrage(int kilometrage) { this.kilometrage = kilometrage; }
    public LocalDate getDateAcquisition() { return dateAcquisition; }
    public void setDateAcquisition(LocalDate dateAcquisition) { this.dateAcquisition = dateAcquisition; }
    public String getFournisseur() { return fournisseur; }
    public void setFournisseur(String fournisseur) { this.fournisseur = fournisseur; }
    public BigDecimal getValeurAcquisition() { return valeurAcquisition; }
    public void setValeurAcquisition(BigDecimal valeurAcquisition) { this.valeurAcquisition = valeurAcquisition; }
    public StatutVehicule getStatut() { return statut; }
    public void setStatut(StatutVehicule statut) { this.statut = statut; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
    public LocalDate getDateReforme() { return dateReforme; }
    public String getDecisionReforme() { return decisionReforme; }
    public String getMotifReforme() { return motifReforme; }
    public LocalDate getHorsServiceLe() { return horsServiceLe; }
    public String getHorsServiceMotif() { return horsServiceMotif; }
    public boolean isHorsServiceDab() { return horsServiceDab; }
}
