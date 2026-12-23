package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Demande de réparation d'un véhicule (Orelus, 23 déc. 2026). Le devis dit qui l'accorde, d'après les limites en
 * vigueur le jour du dépôt. Au garage, la réparation est un entretien du véhicule, qui porte le coût réel.
 */
@Entity
@Table(name = "demande_reparation", schema = "vehicules")
public class DemandeReparation extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    /** Compte de celui qui demande. */
    @Column(name = "demandeur_id", nullable = false)
    private Long demandeurId;

    @Column(name = "date_demande", nullable = false)
    private LocalDate date;

    @Column(nullable = false, length = 2000)
    private String probleme;

    /** Le véhicule ne peut plus rouler. */
    @Column(nullable = false)
    private boolean immobilise;

    @Column(name = "incident_id")
    private Long incidentId;

    @Column(name = "signalement_id")
    private Long signalementId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReparation statut = StatutReparation.DEMANDEE;

    @Column(name = "limite_logistique")
    private BigDecimal limiteLogistique;

    @Column(name = "limite_dab")
    private BigDecimal limiteDab;

    @Column(length = 150)
    private String garage;

    @Column(length = 2000)
    private String travaux;

    private BigDecimal devis;

    /** Compte du DG qui s'est réservé la décision. */
    @Column(name = "reservee_par")
    private Long reserveePar;

    /** Titre auquel la Direction générale a décidé : DG ou DGA. */
    @Column(name = "decidee_a", length = 3)
    private String decideeA;

    @Column(name = "entretien_id")
    private Long entretienId;

    @OneToMany(mappedBy = "demande", cascade = CascadeType.ALL)
    @OrderBy("date, id")
    private List<EtapeReparation> etapes = new ArrayList<>();

    protected DemandeReparation() {
    }

    public DemandeReparation(Long vehiculeId, Long demandeurId, LocalDate date, BigDecimal limiteLogistique, BigDecimal limiteDab) {
        this.vehiculeId = vehiculeId;
        this.demandeurId = demandeurId;
        this.date = date;
        this.limiteLogistique = limiteLogistique;
        this.limiteDab = limiteDab;
    }

    public void decrire(String probleme, boolean immobilise) {
        this.probleme = probleme;
        this.immobilise = immobilise;
    }

    public void relier(Long incidentId, Long signalementId) {
        this.incidentId = incidentId;
        this.signalementId = signalementId;
    }

    public void evaluer(String garage, String travaux, BigDecimal devis) {
        this.garage = garage;
        this.travaux = travaux;
        this.devis = devis;
    }

    public void entrerAuGarage(Long entretienId) {
        this.entretienId = entretienId;
        this.statut = StatutReparation.EN_REPARATION;
    }

    /** Sans limite fixée, la logistique ne décide jamais seule. */
    public boolean logistiqueSuffit() {
        return limiteLogistique != null && devis.compareTo(limiteLogistique) <= 0;
    }

    public boolean exigeLaDirectionGenerale() {
        return limiteDab != null && devis.compareTo(limiteDab) > 0;
    }

    public void etape(NatureEtapeReparation nature, Long auteurId, Instant date, String commentaire) {
        etapes.add(new EtapeReparation(this, nature, auteurId, date, commentaire));
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public Long getDemandeurId() { return demandeurId; }
    public LocalDate getDate() { return date; }
    public String getProbleme() { return probleme; }
    public boolean isImmobilise() { return immobilise; }
    public Long getIncidentId() { return incidentId; }
    public Long getSignalementId() { return signalementId; }
    public StatutReparation getStatut() { return statut; }
    public void setStatut(StatutReparation statut) { this.statut = statut; }
    public String getGarage() { return garage; }
    public String getTravaux() { return travaux; }
    public BigDecimal getDevis() { return devis; }
    public Long getReserveePar() { return reserveePar; }
    public void setReserveePar(Long reserveePar) { this.reserveePar = reserveePar; }
    public String getDecideeA() { return decideeA; }
    public void setDecideeA(String decideeA) { this.decideeA = decideeA; }
    public Long getEntretienId() { return entretienId; }
    public List<EtapeReparation> getEtapes() { return etapes; }
}
