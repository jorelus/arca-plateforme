package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.NatureEtapeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import ht.arca.plateforme.vehicules.service.DemandeVehiculeService;
import ht.arca.plateforme.vehicules.service.EcheanceVehicules;
import ht.arca.plateforme.vehicules.service.NomsVehicules;
import ht.arca.plateforme.vehicules.service.SaisieControle;
import ht.arca.plateforme.vehicules.service.TableauDeBordVehicules;
import ht.arca.plateforme.vehicules.service.VehiculeService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Demandes de véhicule pour une mission (VEH-09), accueil du module et missions de l'agent connecté. */
@RestController
@RequestMapping("/api/vehicules")
public class DemandeVehiculeControleur {

    private final DemandeVehiculeService service;
    private final VehiculeService parc;
    private final TableauDeBordVehicules tableau;
    private final VehiculeDepot vehicules;
    private final AffectationVehiculeDepot affectations;
    private final NomsVehicules noms;

    public DemandeVehiculeControleur(DemandeVehiculeService service, VehiculeService parc, TableauDeBordVehicules tableau,
                                     VehiculeDepot vehicules, AffectationVehiculeDepot affectations, NomsVehicules noms) {
        this.service = service;
        this.parc = parc;
        this.tableau = tableau;
        this.vehicules = vehicules;
        this.affectations = affectations;
        this.noms = noms;
    }

    /** Quelle liste ouvrir. */
    public enum Vue { MIENNES, A_VALIDER, A_ATTRIBUER, TOUTES }

    /** Chiffres et listes de l'accueil du module. */
    @GetMapping("/tableau-de-bord")
    public TableauVue tableau() {
        TableauDeBordVehicules.Tableau t = tableau.tableau();
        return new TableauVue(t.vehicules(), t.disponibles(), t.affectes(), t.enMission(), t.enEntretien(), t.horsService(),
                t.aValider(), t.aAttribuer(), t.aReattribuer(), t.echeancesDepassees(), t.echeancesProches(),
                t.compteursARelever(), t.echeances(),
                t.missions().stream().map(m -> new MissionAccueil(ligne(m.demande()), m.enCours(), m.enRetard(), m.aReattribuer())).toList(),
                t.fichesDuMois(), t.generatrices(), t.carburantVehicules(), t.permisARenouveler(), t.reparations(), t.reparationsADecider(),
                t.facturesManquantes());
    }

    /** Demandes de la vue choisie : les siennes, à valider, à attribuer, ou toutes celles qu'on peut voir. */
    @GetMapping("/demandes")
    public PageVue<LigneDemande> lister(@RequestParam(defaultValue = "MIENNES") Vue vue,
                                        @RequestParam(required = false) StatutDemandeVehicule statut,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int taille) {
        PageRequest p = PageVue.requete(page, taille, Sort.unsorted());
        Page<DemandeVehicule> liste = switch (vue) {
            case MIENNES -> service.miennes(p);
            case A_VALIDER -> service.aValider(p);
            case A_ATTRIBUER -> service.aAttribuer(p);
            case TOUTES -> service.visibles(statut, p);
        };
        return PageVue.de(liste, this::ligne);
    }

    @PostMapping("/demandes")
    @ResponseStatus(HttpStatus.CREATED)
    public FicheDemande soumettre(@RequestBody DemandeVehiculeService.SaisieDemande s) {
        return fiche(service.soumettre(s).getId());
    }

    @GetMapping("/demandes/{id}")
    public FicheDemande lire(@PathVariable Long id) {
        return fiche(id);
    }

    @PutMapping("/demandes/{id}")
    public FicheDemande modifier(@PathVariable Long id, @RequestBody DemandeVehiculeService.SaisieDemande s) {
        service.modifier(id, s);
        return fiche(id);
    }

    @PostMapping("/demandes/{id}/validation")
    public FicheDemande valider(@PathVariable Long id, @RequestBody Texte s) {
        service.valider(id, s.texte());
        return fiche(id);
    }

    @PostMapping("/demandes/{id}/refus")
    public FicheDemande refuser(@PathVariable Long id, @RequestBody Texte s) {
        service.refuser(id, s.texte());
        return fiche(id);
    }

    @PostMapping("/demandes/{id}/annulation")
    public FicheDemande annuler(@PathVariable Long id, @RequestBody Texte s) {
        service.annuler(id, s.texte());
        return fiche(id);
    }

    /** Véhicules du parc et, pour chacun, ce qui empêche de l'attribuer (RG-29). */
    @GetMapping("/demandes/{id}/vehicules")
    public List<VehiculeChoix> vehicules(@PathVariable Long id) {
        return service.disponibilites(id).stream().map(d -> new VehiculeChoix(d.vehicule().getId(), d.vehicule().getLibelle(),
                d.vehicule().getPlaces(), d.empechement(), d.avertissement())).toList();
    }

    @PostMapping("/demandes/{id}/attribution")
    public FicheDemande attribuer(@PathVariable Long id, @RequestBody SaisieAttribution s) {
        service.attribuer(id, s.vehiculeId(), s.conducteurId());
        return fiche(id);
    }

    @PostMapping("/demandes/{id}/retour")
    public FicheDemande retour(@PathVariable Long id, @RequestBody SaisieRetour s) {
        service.enregistrerRetour(id, s.kilometrage(), s.retour(), s.probleme(), s.controle());
        return fiche(id);
    }

    /** Ouvert à tout agent : les missions qu'il conduit et les véhicules qui lui sont affectés. */
    @GetMapping("/mes-vehicules")
    public MesVehicules mesVehicules() {
        List<VehiculeConfie> confies = parc.miens().stream().map(v -> new VehiculeConfie(v.getId(), v.getLibelle(),
                v.getKilometrage(), affectations.findByVehiculeIdAndDateFinIsNull(v.getId()).map(a -> a.getDateDebut()).orElse(null),
                parc.dernierReleve(v.getId()))).toList();
        return new MesVehicules(service.mesMissions().stream().map(this::mission).toList(), confies);
    }

    private MaMission mission(DemandeVehicule d) {
        DemandeVehiculeService.Actions a = service.actions(d);
        return new MaMission(ligne(d), a.controler(), a.retour(),
                vehicules.findById(d.getVehiculeId()).map(Vehicule::getKilometrage).orElse(0), d.getVehiculeId());
    }

    /** Fiche complète d'une demande : trajet, véhicule, étapes et actions permises à celui qui lit. */
    private FicheDemande fiche(Long id) {
        DemandeVehicule d = service.visible(id);
        return new FicheDemande(ligne(d), d.getDirectionId(), d.getMotif(), d.isAvecChauffeur(), d.getSoumiseLe(), d.getVehiculeId(),
                d.getConducteurId(), d.getKilometrageDepart(), d.getKilometrageRetour(), d.getRetourEffectif(), d.getProbleme(),
                d.getVehiculeId() == null ? null : vehicules.findById(d.getVehiculeId()).map(Vehicule::getKilometrage).orElse(null),
                d.getEtapes().stream().map(e -> new EtapeVue(e.getNature(), noms.compte(e.getAuteurId()), e.getDate(),
                        e.getCommentaire())).toList(),
                service.actions(d), d.getVersion());
    }

    private LigneDemande ligne(DemandeVehicule d) {
        return new LigneDemande(d.getId(), d.getDestination(), noms.direction(d.getDirectionId()), noms.compte(d.getDemandeurId()),
                d.getDepart(), d.getRetour(), d.getPassagers(), d.getStatut(),
                d.getVehiculeId() == null ? null : vehicules.findById(d.getVehiculeId()).map(Vehicule::getLibelle).orElse(null),
                noms.agent(d.getConducteurId()));
    }

    public record Texte(String texte) {
    }

    public record SaisieAttribution(Long vehiculeId, Long conducteurId) {
    }

    public record SaisieRetour(Integer kilometrage, LocalDateTime retour, String probleme, SaisieControle controle) {
    }

    public record LigneDemande(Long id, String destination, String direction, String demandeur, Instant depart, Instant retour,
                               int passagers, StatutDemandeVehicule statut, String vehicule, String conducteur) {
    }

    public record EtapeVue(NatureEtapeVehicule nature, String auteur, Instant date, String commentaire) {
    }

    public record FicheDemande(LigneDemande demande, Long directionId, String motif, boolean avecChauffeur, Instant soumiseLe,
                               Long vehiculeId, Long conducteurId, Integer kilometrageDepart, Integer kilometrageRetour,
                               Instant retourEffectif, String probleme, Integer kilometrageVehicule, List<EtapeVue> etapes,
                               DemandeVehiculeService.Actions actions, int version) {
    }

    public record VehiculeChoix(Long id, String libelle, Integer places, String empechement, String avertissement) {
    }

    public record MissionAccueil(LigneDemande demande, boolean enCours, boolean enRetard, boolean aReattribuer) {
    }

    public record TableauVue(int vehicules, long disponibles, long affectes, long enMission, long enEntretien, long horsService,
                             long aValider, long aAttribuer, long aReattribuer, long echeancesDepassees, long echeancesProches,
                             long compteursARelever, List<EcheanceVehicules.Echeance> echeances, List<MissionAccueil> missions,
                             int fichesDuMois, List<TableauDeBordVehicules.MoisCarburant> generatrices,
                             List<TableauDeBordVehicules.MoisCarburant> carburantVehicules, long permisARenouveler,
                             long reparations, long reparationsADecider, long facturesManquantes) {
    }

    public record MaMission(LigneDemande demande, boolean controler, boolean retour, int kilometrage, Long vehiculeId) {
    }

    public record VehiculeConfie(Long id, String libelle, int kilometrage, LocalDate depuis, LocalDate dernierReleve) {
    }

    public record MesVehicules(List<MaMission> missions, List<VehiculeConfie> vehicules) {
    }
}
