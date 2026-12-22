package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Fiches de carburant dotées un mois à une direction ou à un service (VEH-03, D-33). */
@Entity
@Table(name = "dotation_carburant", schema = "vehicules")
public class DotationCarburant extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate mois;

    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Column(name = "nombre_fiches", nullable = false)
    private int nombreFiches;

    @Column(name = "date_remise")
    private LocalDate dateRemise;

    @Column(name = "recu_par", length = 150)
    private String recuPar;

    @Column(length = 500)
    private String observations;

    protected DotationCarburant() {
    }

    public DotationCarburant(LocalDate mois, Long directionId, int nombreFiches) {
        this.mois = mois;
        this.directionId = directionId;
        this.nombreFiches = nombreFiches;
    }

    public Long getId() { return id; }
    public LocalDate getMois() { return mois; }
    public Long getDirectionId() { return directionId; }
    public int getNombreFiches() { return nombreFiches; }
    public void setNombreFiches(int nombreFiches) { this.nombreFiches = nombreFiches; }
    public LocalDate getDateRemise() { return dateRemise; }
    public void setDateRemise(LocalDate dateRemise) { this.dateRemise = dateRemise; }
    public String getRecuPar() { return recuPar; }
    public void setRecuPar(String recuPar) { this.recuPar = recuPar; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
