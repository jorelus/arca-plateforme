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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Demande de véhicule pour une mission (VEH-09, D-51). Une fois le véhicule attribué, elle vaut
 * réservation du véhicule et du chauffeur jusqu'au retour.
 */
@Entity
@Table(name = "demande_vehicule", schema = "vehicules")
public class DemandeVehicule extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Service ou direction pour qui la mission est faite. */
    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Column(name = "demandeur_id", nullable = false)
    private Long demandeurId;

    @Column(nullable = false, length = 500)
    private String motif;

    @Column(nullable = false, length = 200)
    private String destination;

    @Column(nullable = false)
    private Instant depart;

    @Column(nullable = false)
    private Instant retour;

    @Column(nullable = false)
    private int passagers;

    @Column(name = "avec_chauffeur", nullable = false)
    private boolean avecChauffeur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutDemandeVehicule statut = StatutDemandeVehicule.SOUMISE;

    @Column(name = "soumise_le", nullable = false)
    private Instant soumiseLe;

    @Column(name = "vehicule_id")
    private Long vehiculeId;

    /** Dossier RH du chauffeur. */
    @Column(name = "conducteur_id")
    private Long conducteurId;

    @Column(name = "kilometrage_depart")
    private Integer kilometrageDepart;

    @Column(name = "kilometrage_retour")
    private Integer kilometrageRetour;

    @Column(name = "retour_effectif")
    private Instant retourEffectif;

    /** Problème signalé au retour. */
    @Column(length = 1000)
    private String probleme;

    @OneToMany(mappedBy = "demande", cascade = CascadeType.ALL)
    @OrderBy("date, id")
    private List<EtapeDemandeVehicule> etapes = new ArrayList<>();

    protected DemandeVehicule() {
    }

    public DemandeVehicule(Long directionId, Long demandeurId, Instant soumiseLe) {
        this.directionId = directionId;
        this.demandeurId = demandeurId;
        this.soumiseLe = soumiseLe;
    }

    /** Ce que le demandeur saisit. */
    public void decrire(String motif, String destination, Instant depart, Instant retour, int passagers,
                        boolean avecChauffeur) {
        this.motif = motif;
        this.destination = destination;
        this.depart = depart;
        this.retour = retour;
        this.passagers = passagers;
        this.avecChauffeur = avecChauffeur;
    }

    public void attribuer(Long vehiculeId, Long conducteurId) {
        this.vehiculeId = vehiculeId;
        this.conducteurId = conducteurId;
        this.statut = StatutDemandeVehicule.ATTRIBUEE;
    }

    /** Termine la mission avec les kilométrages, la date de retour et le problème éventuel. */
    public void cloturer(int kilometrageDepart, int kilometrageRetour, Instant retourEffectif, String probleme) {
        this.kilometrageDepart = kilometrageDepart;
        this.kilometrageRetour = kilometrageRetour;
        this.retourEffectif = retourEffectif;
        this.probleme = probleme;
        this.statut = StatutDemandeVehicule.CLOTUREE;
    }

    public void etape(NatureEtapeVehicule nature, Long auteurId, Instant date, String commentaire) {
        etapes.add(new EtapeDemandeVehicule(this, nature, auteurId, date, commentaire));
    }

    /** Vrai tant que personne d'autre que le demandeur n'a agi : il peut encore la corriger. */
    public boolean modifiable() {
        return statut.enValidation() && etapes.stream().allMatch(e -> e.getAuteurId().equals(demandeurId));
    }

    /** Attribuée et déjà partie. */
    public boolean enMission(Instant maintenant) {
        return statut == StatutDemandeVehicule.ATTRIBUEE && !depart.isAfter(maintenant);
    }

    public Long getId() { return id; }
    public Long getDirectionId() { return directionId; }
    public Long getDemandeurId() { return demandeurId; }
    public String getMotif() { return motif; }
    public String getDestination() { return destination; }
    public Instant getDepart() { return depart; }
    public Instant getRetour() { return retour; }
    public int getPassagers() { return passagers; }
    public boolean isAvecChauffeur() { return avecChauffeur; }
    public StatutDemandeVehicule getStatut() { return statut; }
    public void setStatut(StatutDemandeVehicule statut) { this.statut = statut; }
    public Instant getSoumiseLe() { return soumiseLe; }
    public Long getVehiculeId() { return vehiculeId; }
    public Long getConducteurId() { return conducteurId; }
    public Integer getKilometrageDepart() { return kilometrageDepart; }
    public Integer getKilometrageRetour() { return kilometrageRetour; }
    public Instant getRetourEffectif() { return retourEffectif; }
    public String getProbleme() { return probleme; }
    public List<EtapeDemandeVehicule> getEtapes() { return List.copyOf(etapes); }
}
