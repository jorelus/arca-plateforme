package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Une marche de l'échelle des droits d'un type à solde : à partir de {@code anneesMin} années de service
 * accomplies au début de l'exercice, un agent de ce statut acquiert {@code jours} jours ouvrables
 * (décret de 2005, art. 110).
 */
@Entity
@Table(name = "droit_conge", schema = "rh")
public class DroitConge extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "type_conge_id", nullable = false)
    private Long typeCongeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut_emploi", nullable = false, length = 20)
    private StatutEmploi statutEmploi;

    @Column(name = "annees_min", nullable = false)
    private int anneesMin;

    @Column(nullable = false)
    private int jours;

    protected DroitConge() {
    }

    public DroitConge(Long typeCongeId, StatutEmploi statutEmploi, int anneesMin, int jours) {
        this.typeCongeId = typeCongeId;
        this.statutEmploi = statutEmploi;
        this.anneesMin = anneesMin;
        this.jours = jours;
    }

    public Long getId() { return id; }
    public Long getTypeCongeId() { return typeCongeId; }
    public StatutEmploi getStatutEmploi() { return statutEmploi; }
    public int getAnneesMin() { return anneesMin; }
    public int getJours() { return jours; }
    public void setJours(int jours) { this.jours = jours; }

    /** Change le statut et le seuil d'ancienneté de la marche (paramètres des congés). */
    public void deplacer(StatutEmploi statutEmploi, int anneesMin) {
        this.statutEmploi = statutEmploi;
        this.anneesMin = anneesMin;
    }
}
