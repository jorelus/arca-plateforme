package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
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
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** État du véhicule au départ ou au retour d'une mission. Il ne change plus une fois enregistré. */
@Entity
@Table(name = "controle_mission", schema = "vehicules")
public class ControleMission extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "demande_id", nullable = false)
    private Long demandeId;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MomentControle moment;

    @Column(name = "fait_le", nullable = false)
    private Instant faitLe;

    /** Carburant ou charge, en quarts : 0 vide, 4 plein. */
    @Column(nullable = false)
    private int jauge;

    /** Toujours lus avec le contrôle, qui ne dit rien sans eux. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "point_controle", schema = "vehicules", joinColumns = @JoinColumn(name = "controle_id"))
    private List<ConstatControle> constats = new ArrayList<>();

    protected ControleMission() {
    }

    public ControleMission(Long demandeId, Long vehiculeId, MomentControle moment, Instant faitLe, int jauge, List<ConstatControle> constats) {
        this.demandeId = demandeId;
        this.vehiculeId = vehiculeId;
        this.moment = moment;
        this.faitLe = faitLe;
        this.jauge = jauge;
        this.constats.addAll(constats);
    }

    /** Réponse donnée pour ce point. */
    public Optional<ConstatControle> constat(PointControle point) {
        return constats.stream().filter(c -> c.getPoint() == point).findFirst();
    }

    public Long getId() { return id; }
    public Long getDemandeId() { return demandeId; }
    public Long getVehiculeId() { return vehiculeId; }
    public MomentControle getMoment() { return moment; }
    public Instant getFaitLe() { return faitLe; }
    public int getJauge() { return jauge; }
    /** Dans l'ordre du tour du véhicule. */
    public List<ConstatControle> getConstats() { return constats.stream().sorted(Comparator.comparing(ConstatControle::getPoint)).toList(); }
}
