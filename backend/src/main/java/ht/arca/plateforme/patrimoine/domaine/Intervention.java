package ht.arca.plateforme.patrimoine.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Demande d'intervention d'un agent : panne, besoin, déménagement… (INF-05). */
@Entity
@Table(name = "intervention", schema = "patrimoine")
public class Intervention extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bien_id") private Long bienId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Domaine domaine;

    @Column(name = "demandeur_id", nullable = false) private Long demandeurId;
    @Column(name = "direction_id") private Long directionId;
    @Column(nullable = false, length = 150) private String objet;
    @Column(length = 2000) private String description;
    @Column(nullable = false) private boolean urgente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutIntervention statut = StatutIntervention.OUVERTE;

    @Column(name = "pris_en_charge_par") private Long prisEnChargePar;
    @Column(length = 2000) private String resolution;
    @Column(name = "cloturee_le") private Instant clotureeLe;

    protected Intervention() {
    }

    public Intervention(Long bienId, Domaine domaine, Long demandeurId, Long directionId, String objet,
                        String description, boolean urgente) {
        this.bienId = bienId;
        this.domaine = domaine;
        this.demandeurId = demandeurId;
        this.directionId = directionId;
        this.objet = objet;
        this.description = description;
        this.urgente = urgente;
    }

    public void prendreEnCharge(Long gestionnaire) {
        this.statut = StatutIntervention.EN_COURS;
        this.prisEnChargePar = gestionnaire;
    }

    public void clore(StatutIntervention statut, String resolution, Instant quand) {
        this.statut = statut;
        this.resolution = resolution;
        this.clotureeLe = quand;
    }

    public boolean estClose() {
        return statut == StatutIntervention.RESOLUE || statut == StatutIntervention.ANNULEE;
    }

    public Long getId() { return id; }
    public Long getBienId() { return bienId; }
    public Domaine getDomaine() { return domaine; }
    public Long getDemandeurId() { return demandeurId; }
    public Long getDirectionId() { return directionId; }
    public String getObjet() { return objet; }
    public String getDescription() { return description; }
    public boolean isUrgente() { return urgente; }
    public StatutIntervention getStatut() { return statut; }
    public Long getPrisEnChargePar() { return prisEnChargePar; }
    public String getResolution() { return resolution; }
    public Instant getClotureeLe() { return clotureeLe; }
}
