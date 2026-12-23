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
import java.time.LocalDate;

/** Problème remarqué par celui qui utilise le véhicule ; ouvert tant que la logistique n'a pas dit ce qu'elle a fait. */
@Entity
@Table(name = "signalement_vehicule", schema = "vehicules")
public class SignalementVehicule extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicule_id", nullable = false)
    private Long vehiculeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeSignalement type;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "date_signalement", nullable = false)
    private LocalDate date;

    @Column(length = 500)
    private String suite;

    @Column(name = "traite_le")
    private LocalDate traiteLe;

    protected SignalementVehicule() {
    }

    public SignalementVehicule(Long vehiculeId, TypeSignalement type, String description, LocalDate date) {
        this.vehiculeId = vehiculeId;
        this.type = type;
        this.description = description;
        this.date = date;
    }

    public void traiter(String suite, LocalDate jour) {
        this.suite = suite;
        this.traiteLe = jour;
    }

    public Long getId() { return id; }
    public Long getVehiculeId() { return vehiculeId; }
    public TypeSignalement getType() { return type; }
    public String getDescription() { return description; }
    public LocalDate getDate() { return date; }
    public String getSuite() { return suite; }
    public LocalDate getTraiteLe() { return traiteLe; }
}
