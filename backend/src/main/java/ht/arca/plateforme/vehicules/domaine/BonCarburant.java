package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

/** Bon de carburant d'un véhicule ou d'une génératrice : gallons et montant (Orelus, 22 déc. 2026). */
@Entity
@Table(name = "bon_carburant", schema = "vehicules")
public class BonCarburant extends EntiteBons {

    public static final String EMIS = "EMIS";
    public static final String ANNULE = "ANNULE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String numero;

    /** Génératrice du Patrimoine ; vide pour un véhicule. */
    @Column(name = "bien_id")
    private Long bienId;

    @Column(name = "vehicule_id")
    private Long vehiculeId;

    /** Entité dont les bons ont servi ; vide quand la logistique les remet elle-même. */
    @Column(name = "direction_id")
    private Long directionId;

    /** Plein d'un véhicule payé à la station, sans bons de valeur : il a sa propre facture. */
    @Column(name = "achat_direct", nullable = false)
    private boolean achatDirect;

    /** Pris dans la réserve de carburant : la facture est celle de l'achat en gros. */
    @Column(name = "de_reserve", nullable = false)
    private boolean deReserve;

    /** Compteur du véhicule au moment du plein. */
    private Integer kilometrage;

    @Column(name = "date_bon", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Carburant carburant;

    /** Obligatoires pour une génératrice ; pour un véhicule, saisis au plus tard au retour du chauffeur. */
    private BigDecimal gallons;

    @Column(nullable = false)
    private BigDecimal montant;

    /** Nombre de bons remis par valeur, en gourdes ; vide quand le montant est saisi librement. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "bon_coupure", schema = "vehicules", joinColumns = @JoinColumn(name = "bon_id"))
    @MapKeyColumn(name = "valeur")
    @Column(name = "nombre", nullable = false)
    private Map<Integer, Integer> coupures = new TreeMap<>();

    @Column(length = 150)
    private String station;

    @Column(name = "retire_par", length = 150)
    private String retirePar;

    /** Dossier RH de celui qui a retiré les bons ; vide pour une personne extérieure ou un ancien bon. */
    @Column(name = "retire_par_id")
    private Long retireParId;

    @Column(length = 500)
    private String observations;

    @Column(nullable = false, length = 10)
    private String statut = EMIS;

    @Column(name = "motif_annulation", length = 500)
    private String motifAnnulation;

    protected BonCarburant() {
    }

    /** Nouveau bon pour une génératrice, qui est un bien du Patrimoine. */
    public static BonCarburant pourGeneratrice(String numero, Long bienId) {
        BonCarburant b = new BonCarburant();
        b.numero = numero;
        b.bienId = bienId;
        return b;
    }

    /** Nouveau bon pour un véhicule ; la direction est donnée quand le bon vient de sa dotation. */
    public static BonCarburant pourVehicule(String numero, Long vehiculeId, Long directionId, Integer kilometrage) {
        BonCarburant b = new BonCarburant();
        b.numero = numero;
        b.vehiculeId = vehiculeId;
        b.directionId = directionId;
        b.kilometrage = kilometrage;
        return b;
    }

    /** Plein d'un véhicule payé directement ; le compteur est connu, puisque le plein est fait. */
    public static BonCarburant pleinPaye(String numero, Long vehiculeId, Integer kilometrage) {
        BonCarburant b = pourVehicule(numero, vehiculeId, null, kilometrage);
        b.achatDirect = true;
        return b;
    }

    /** Ce bon sort de la réserve de carburant ; à dire avant de l'enregistrer. */
    public void prendreDansLaReserve() { deReserve = true; }

    /** Le chauffeur est revenu : ce qu'il a pris et ce qu'indiquait le compteur. */
    public void completer(Integer kilometrage, BigDecimal gallons) {
        this.kilometrage = kilometrage;
        this.gallons = gallons;
    }

    /** Bon d'un véhicule dont les gallons ou le kilométrage ne sont pas encore connus. */
    public boolean isRetourAttendu() { return vehiculeId != null && !isAnnule() && (gallons == null || kilometrage == null); }

    public void annuler(String motif) {
        this.statut = ANNULE;
        this.motifAnnulation = motif;
    }

    public Long getId() { return id; }
    public String getNumero() { return numero; }
    public Long getBienId() { return bienId; }
    public void setBienId(Long bienId) { this.bienId = bienId; }
    public Long getVehiculeId() { return vehiculeId; }
    @Override
    public Long getDirectionId() { return directionId; }
    public boolean isDeReserve() { return deReserve; }
    public boolean isAchatDirect() { return achatDirect; }
    public Integer getKilometrage() { return kilometrage; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public Carburant getCarburant() { return carburant; }
    public void setCarburant(Carburant carburant) { this.carburant = carburant; }
    public BigDecimal getGallons() { return gallons; }
    public void setGallons(BigDecimal gallons) { this.gallons = gallons; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    @Override
    public Map<Integer, Integer> getCoupures() { return coupures; }
    public void setCoupures(Map<Integer, Integer> nouvelles) {
        coupures.clear();
        coupures.putAll(nouvelles);
    }
    public String getStation() { return station; }
    public void setStation(String station) { this.station = station; }
    public String getRetirePar() { return retirePar; }
    public Long getRetireParId() { return retireParId; }
    /** {@code agentId} est vide pour une personne extérieure. */
    public void setRetirePar(Long agentId, String nom) {
        retireParId = agentId;
        retirePar = nom;
    }

    /** Un plein payé directement ou pris dans la réserve n'a pas de bons à signer. */
    @Override
    public boolean isASigner() { return !isAnnule() && !isSignee() && !coupures.isEmpty(); }

    @Override
    public void signer(String signataire, boolean aVerifier) {
        super.signer(signataire, aVerifier);
        if (retirePar == null) {
            retirePar = signataire;
        }
    }

    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
    public boolean isAnnule() { return ANNULE.equals(statut); }
    public String getStatut() { return statut; }
    public String getMotifAnnulation() { return motifAnnulation; }
}
