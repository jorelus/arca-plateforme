package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

/**
 * Bons de carburant remis pour un mois à une direction ou un service (VEH-03, D-33), ou à une personne : un
 * agent, ou un membre du Conseil d'administration désigné par son nom. Un seul bénéficiaire.
 */
@Entity
@Table(name = "dotation_carburant", schema = "vehicules")
public class DotationCarburant extends EntiteBons {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate mois;

    @Column(name = "direction_id")
    private Long directionId;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(name = "membre_conseil", length = 150)
    private String membreConseil;

    @Column(name = "nombre_bons", nullable = false)
    private int nombreBons;

    /** Nombre de bons par valeur, en gourdes ; vide pour les anciennes dotations. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "dotation_coupure", schema = "vehicules", joinColumns = @JoinColumn(name = "dotation_id"))
    @MapKeyColumn(name = "valeur")
    @Column(name = "nombre", nullable = false)
    private Map<Integer, Integer> coupures = new TreeMap<>();

    @Column(name = "date_remise")
    private LocalDate dateRemise;

    @Column(name = "recu_par", length = 150)
    private String recuPar;

    @Column(length = 500)
    private String observations;

    protected DotationCarburant() {
    }

    public DotationCarburant(LocalDate mois, Long directionId, Long agentId, String membreConseil) {
        this.mois = mois;
        this.directionId = directionId;
        this.agentId = agentId;
        this.membreConseil = membreConseil;
    }

    public Long getId() { return id; }
    public LocalDate getMois() { return mois; }
    @Override
    public Long getDirectionId() { return directionId; }
    public Long getAgentId() { return agentId; }
    public String getMembreConseil() { return membreConseil; }
    public int getNombreBons() { return nombreBons; }
    @Override
    public Map<Integer, Integer> getCoupures() { return coupures; }
    public void setCoupures(Map<Integer, Integer> nouvelles) {
        coupures.clear();
        coupures.putAll(nouvelles);
        nombreBons = coupures.values().stream().mapToInt(Integer::intValue).sum();
    }
    public LocalDate getDateRemise() { return dateRemise; }
    public void setDateRemise(LocalDate dateRemise) { this.dateRemise = dateRemise; }
    public String getRecuPar() { return recuPar; }

    @Override
    public boolean isASigner() { return dateRemise != null && !isSignee() && !coupures.isEmpty(); }

    @Override
    public void signer(String signataire, boolean aVerifier) {
        super.signer(signataire, aVerifier);
        recuPar = signataire;
    }

    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
