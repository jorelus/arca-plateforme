package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Réglages du parc, une seule ligne : service gestionnaire et délais de rappel (D-49). */
@Entity
@Table(name = "parametres", schema = "vehicules")
public class ParametresVehicules extends EntiteSuivie {

    public static final Short UNIQUE = 1;

    @Id
    private Short id;

    @Column(name = "service_gestionnaire_id")
    private Long serviceGestionnaireId;

    @Column(name = "rappel_km", nullable = false)
    private int rappelKm;

    @Column(name = "rappel_jours", nullable = false)
    private int rappelJours;

    @Column(name = "echeance_jours", nullable = false)
    private int echeanceJours;

    /** Écart de consommation toléré, en pour cent. */
    @Column(name = "ecart_consommation", nullable = false)
    private int ecartConsommation;

    /** Devis que la logistique accorde seule ; vide : le directeur valide toute réparation. */
    @Column(name = "reparation_limite_logistique")
    private BigDecimal reparationLimiteLogistique;

    /** Devis au-delà duquel la Direction générale décide après le directeur ; vide : jamais. */
    @Column(name = "reparation_limite_dab")
    private BigDecimal reparationLimiteDab;

    /** Écart accepté au contrôle de la réserve : part des gallons sortis en 30 jours, en pour cent. */
    @Column(name = "reserve_ecart_pourcent", nullable = false)
    private BigDecimal reserveEcartPourcent;

    /** Gallons ajoutés à cette part, pour la précision de la mesure. */
    @Column(name = "reserve_ecart_gallons", nullable = false)
    private BigDecimal reserveEcartGallons;

    protected ParametresVehicules() {
    }

    public Long getServiceGestionnaireId() { return serviceGestionnaireId; }
    public void setServiceGestionnaireId(Long serviceGestionnaireId) { this.serviceGestionnaireId = serviceGestionnaireId; }
    public int getRappelKm() { return rappelKm; }
    public void setRappelKm(int rappelKm) { this.rappelKm = rappelKm; }
    public int getRappelJours() { return rappelJours; }
    public void setRappelJours(int rappelJours) { this.rappelJours = rappelJours; }
    public int getEcartConsommation() { return ecartConsommation; }
    public void setEcartConsommation(int ecartConsommation) { this.ecartConsommation = ecartConsommation; }
    public BigDecimal getReparationLimiteLogistique() { return reparationLimiteLogistique; }
    public void setReparationLimiteLogistique(BigDecimal reparationLimiteLogistique) { this.reparationLimiteLogistique = reparationLimiteLogistique; }
    public BigDecimal getReparationLimiteDab() { return reparationLimiteDab; }
    public void setReparationLimiteDab(BigDecimal reparationLimiteDab) { this.reparationLimiteDab = reparationLimiteDab; }
    public BigDecimal getReserveEcartPourcent() { return reserveEcartPourcent; }
    public void setReserveEcartPourcent(BigDecimal reserveEcartPourcent) { this.reserveEcartPourcent = reserveEcartPourcent; }
    public BigDecimal getReserveEcartGallons() { return reserveEcartGallons; }
    public void setReserveEcartGallons(BigDecimal reserveEcartGallons) { this.reserveEcartGallons = reserveEcartGallons; }
    public int getEcheanceJours() { return echeanceJours; }
    public void setEcheanceJours(int echeanceJours) { this.echeanceJours = echeanceJours; }
}
