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

/** Fréquence d'une opération, en kilomètres et en mois : la première échéance atteinte compte. */
@Entity
@Table(name = "intervalle_entretien", schema = "vehicules")
public class IntervalleEntretien extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Vide : valeur de tout le parc. */
    @Column(name = "vehicule_id")
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OperationEntretien operation;

    private Integer kilometres;

    private Integer mois;

    protected IntervalleEntretien() {
    }

    public IntervalleEntretien(Long vehiculeId, OperationEntretien operation) {
        this.vehiculeId = vehiculeId;
        this.operation = operation;
    }

    public void regler(Integer kilometres, Integer mois) {
        this.kilometres = kilometres;
        this.mois = mois;
    }

    public Long getVehiculeId() { return vehiculeId; }
    public OperationEntretien getOperation() { return operation; }
    public Integer getKilometres() { return kilometres; }
    public Integer getMois() { return mois; }
}
