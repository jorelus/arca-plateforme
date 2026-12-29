package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.vehicules.api.ReponseFichier.FichierVue;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.EtatReception;
import ht.arca.plateforme.vehicules.domaine.ModeAcquisition;
import ht.arca.plateforme.vehicules.domaine.OrigineReleve;
import ht.arca.plateforme.vehicules.domaine.ParametresVehicules;
import ht.arca.plateforme.vehicules.domaine.PositionPneu;
import ht.arca.plateforme.vehicules.domaine.ReleveKilometrage;
import ht.arca.plateforme.vehicules.domaine.RemplacementPiece;
import ht.arca.plateforme.vehicules.domaine.SignalementVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.ScanDocument;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeAffectataire;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.TypeEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeRemplacement;
import ht.arca.plateforme.vehicules.domaine.TypeSignalement;
import ht.arca.plateforme.vehicules.domaine.TypeVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import ht.arca.plateforme.vehicules.service.EcheanceVehicules;
import ht.arca.plateforme.vehicules.service.EntretienVehiculeService;
import ht.arca.plateforme.vehicules.service.NomsVehicules;
import ht.arca.plateforme.vehicules.service.IntervallesEntretien;
import ht.arca.plateforme.vehicules.service.ParcService;
import ht.arca.plateforme.vehicules.service.SignalementService;
import ht.arca.plateforme.vehicules.service.PhotoVehiculeService;
import ht.arca.plateforme.vehicules.service.ReceptionVehiculeService;
import ht.arca.plateforme.vehicules.service.ScanDocumentService;
import ht.arca.plateforme.vehicules.service.VehiculeService;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Parc, fiche d'un véhicule et son suivi (VEH-01, 02, 04 à 08). Les droits dépendent du service qui gère
 * le parc : ils sont contrôlés par {@link ParcService}, pas par une permission seule.
 */
@RestController
@RequestMapping("/api/vehicules")
public class VehiculeControleur {

    private final VehiculeService service;
    private final EntretienVehiculeService suivi;
    private final ScanDocumentService scans;
    private final PhotoVehiculeService photos;
    private final ReceptionVehiculeService reception;
    private final EcheanceVehicules echeances;
    private final IntervallesEntretien intervalles;
    private final SignalementService signalements;
    private final ParcService parc;
    private final AffectationVehiculeDepot affectations;
    private final DemandeVehiculeDepot demandes;
    private final NomsVehicules noms;
    private final Clock horloge;

    public VehiculeControleur(VehiculeService service, EntretienVehiculeService suivi, ScanDocumentService scans, PhotoVehiculeService photos, ReceptionVehiculeService reception, EcheanceVehicules echeances,
                              IntervallesEntretien intervalles, SignalementService signalements, ParcService parc, AffectationVehiculeDepot affectations, DemandeVehiculeDepot demandes,
                              NomsVehicules noms, Clock horloge) {
        this.service = service;
        this.suivi = suivi;
        this.scans = scans;
        this.photos = photos;
        this.reception = reception;
        this.echeances = echeances;
        this.intervalles = intervalles;
        this.signalements = signalements;
        this.parc = parc;
        this.affectations = affectations;
        this.demandes = demandes;
        this.noms = noms;
        this.horloge = horloge;
    }

    // Accès et paramètres ------------------------------------------------------------------------

    /** Ce que l'agent connecté peut ouvrir : le menu s'en sert. */
    @GetMapping("/acces")
    public ParcService.Acces acces() {
        return parc.acces();
    }

    @GetMapping("/parametres")
    public ParametresVue parametres() {
        parc.exigerConsultation();
        return vue(parc.parametres());
    }

    @PutMapping("/parametres")
    public ParametresVue modifierParametres(@RequestBody ParcService.SaisieParametres s) {
        return vue(parc.modifier(s));
    }

    @PutMapping("/parametres/reparations")
    public ParametresVue modifierLimites(@RequestBody ParcService.SaisieLimites s) {
        return vue(parc.modifierLimites(s));
    }

    @PutMapping("/parametres/reserve")
    public ParametresVue modifierEcartReserve(@RequestBody ParcService.SaisieEcartReserve s) {
        return vue(parc.modifierEcartReserve(s));
    }

    @GetMapping("/agents")
    public List<AgentChoix> agents(@RequestParam(required = false) String q) {
        return service.agents(q).stream()
                .map(a -> new AgentChoix(a.getId(), a.getMatricule(), a.getNomComplet(), noms.direction(a.getDirectionId())))
                .toList();
    }

    // Véhicules ----------------------------------------------------------------------------------

    /** Liste du parc, avec pour chaque véhicule son affectation, sa mission en cours et ses échéances. */
    @GetMapping("/parc")
    public List<LigneVehicule> lister() {
        List<Vehicule> tous = service.tous();
        Map<Long, AffectationVehicule> parVehicule = affectations.findByDateFinIsNull().stream()
                .collect(Collectors.toMap(AffectationVehicule::getVehiculeId, Function.identity()));
        Map<Long, DemandeVehicule> missions = demandes.findByStatutOrderByDepartAscIdAsc(StatutDemandeVehicule.ATTRIBUEE).stream()
                .filter(d -> d.enMission(horloge.instant()))
                .collect(Collectors.toMap(DemandeVehicule::getVehiculeId, Function.identity(), (a, b) -> a));
        Map<Long, EcheanceVehicules.Etat> alertes = echeances.toutes().stream()
                .collect(Collectors.toMap(EcheanceVehicules.Echeance::vehiculeId, EcheanceVehicules.Echeance::etat,
                        (a, b) -> a.compareTo(b) <= 0 ? a : b));
        return tous.stream().map(v -> {
            AffectationVehicule a = parVehicule.get(v.getId());
            DemandeVehicule m = missions.get(v.getId());
            return new LigneVehicule(v.getId(), v.getImmatriculation(), v.getMarque() + " " + v.getModele(), v.getType(),
                    v.getAnnee(), v.getPlaces(), v.getKilometrage(), v.getStatut(), a == null ? null : noms.affectataire(a),
                    m == null ? null : m.getDestination(), alertes.get(v.getId()));
        }).toList();
    }

    @PostMapping("/parc")
    @ResponseStatus(HttpStatus.CREATED)
    public FicheVehicule creer(@RequestBody VehiculeService.SaisieVehicule s) {
        return fiche(service.creer(s));
    }

    @GetMapping("/parc/{id}")
    public FicheVehicule lire(@PathVariable Long id) {
        return fiche(service.visible(id));
    }

    @PutMapping("/parc/{id}")
    public FicheVehicule modifier(@PathVariable Long id, @RequestBody VehiculeService.SaisieVehicule s) {
        return fiche(service.modifier(id, s));
    }

    @PostMapping("/parc/{id}/statut")
    public FicheVehicule statut(@PathVariable Long id, @RequestBody SaisieStatut s) {
        return fiche(service.changerStatut(id, s.statut(), s.motif(), s.date()));
    }

    @PostMapping("/parc/{id}/reforme")
    public FicheVehicule reformer(@PathVariable Long id, @RequestBody SaisieReforme s) {
        return fiche(service.reformer(id, s.date(), s.decision(), s.motif()));
    }

    @PostMapping("/parc/{id}/affectation")
    public FicheVehicule affecter(@PathVariable Long id, @RequestBody VehiculeService.SaisieAffectation s) {
        service.affecter(id, s);
        return fiche(service.visible(id));
    }

    @PostMapping("/parc/{id}/restitution")
    public FicheVehicule restituer(@PathVariable Long id, @RequestBody SaisieRestitution s) {
        service.restituer(id, s.date(), s.observations());
        return fiche(service.visible(id));
    }

    /** Ouvert aussi à l'agent à qui le véhicule est affecté. */
    @PostMapping("/parc/{id}/releves")
    @ResponseStatus(HttpStatus.CREATED)
    public ReleveVue relever(@PathVariable Long id, @RequestBody SaisieReleve s) {
        return vue(service.relever(id, s.kilometrage(), s.date()));
    }

    @PostMapping("/parc/{id}/correction-compteur")
    public ReleveVue corriger(@PathVariable Long id, @RequestBody SaisieReleve s) {
        return vue(service.corriger(id, s.kilometrage(), s.motif()));
    }

    // Entretiens, batteries et pneus, documents --------------------------------------------------

    @PostMapping("/parc/{id}/entretiens")
    @ResponseStatus(HttpStatus.CREATED)
    public EntretienVue ajouterEntretien(@PathVariable Long id, @RequestBody EntretienVehiculeService.SaisieEntretien s) {
        return vue(suivi.creer(id, s));
    }

    @PutMapping("/entretiens/{id}")
    public EntretienVue modifierEntretien(@PathVariable Long id, @RequestBody EntretienVehiculeService.SaisieEntretien s) {
        return vue(suivi.modifier(id, s));
    }

    @PostMapping("/entretiens/{id}/debut")
    public EntretienVue demarrer(@PathVariable Long id) {
        return vue(suivi.demarrer(id));
    }

    @PostMapping("/entretiens/{id}/fin")
    public EntretienVue terminer(@PathVariable Long id, @RequestBody EntretienVehiculeService.SaisieFin s) {
        return vue(suivi.terminer(id, s));
    }

    @DeleteMapping("/entretiens/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerEntretien(@PathVariable Long id) {
        suivi.supprimer(id);
    }

    @PostMapping("/parc/{id}/remplacements")
    @ResponseStatus(HttpStatus.CREATED)
    public RemplacementVue ajouterRemplacement(@PathVariable Long id, @RequestBody EntretienVehiculeService.SaisieRemplacement s) {
        return vue(suivi.ajouterRemplacement(id, s));
    }

    @PutMapping("/remplacements/{id}")
    public RemplacementVue modifierRemplacement(@PathVariable Long id, @RequestBody EntretienVehiculeService.SaisieRemplacement s) {
        return vue(suivi.modifierRemplacement(id, s));
    }

    @DeleteMapping("/remplacements/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerRemplacement(@PathVariable Long id) {
        suivi.supprimerRemplacement(id);
    }

    @PostMapping("/parc/{id}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentVue ajouterDocument(@PathVariable Long id, @RequestBody EntretienVehiculeService.SaisieDocument s) {
        return documents(List.of(suivi.ajouterDocument(id, s))).getFirst();
    }

    @PutMapping("/documents/{id}")
    public DocumentVue modifierDocument(@PathVariable Long id, @RequestBody EntretienVehiculeService.SaisieDocument s) {
        return documents(List.of(suivi.modifierDocument(id, s))).getFirst();
    }

    @DeleteMapping("/documents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerDocument(@PathVariable Long id) {
        suivi.supprimerDocument(id);
    }

    @PostMapping(path = "/parc/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FichierVue changerPhoto(@PathVariable Long id, @RequestPart("fichier") MultipartFile fichier) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FichierVue.de(photos.changer(id, fichier.getOriginalFilename(), fichier.getContentType(), in));
        }
    }

    @GetMapping("/parc/{id}/photo")
    public ResponseEntity<Resource> ouvrirPhoto(@PathVariable Long id) {
        PhotoVehiculeService.Fichier f = photos.ouvrir(id);
        return ReponseFichier.de(f.infos(), f.contenu());
    }

    @DeleteMapping("/parc/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirerPhoto(@PathVariable Long id) {
        photos.retirer(id);
    }

    @PostMapping(path = "/documents/{id}/scans", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FichierVue joindreScan(@PathVariable Long id, @RequestPart("fichier") MultipartFile fichier) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FichierVue.de(scans.joindre(id, fichier.getOriginalFilename(), fichier.getContentType(), in));
        }
    }

    @GetMapping("/documents/{id}/scans/{scanId}")
    public ResponseEntity<Resource> ouvrirScan(@PathVariable Long id, @PathVariable Long scanId) {
        ScanDocumentService.Fichier f = scans.ouvrir(id, scanId);
        return ReponseFichier.de(f.infos(), f.contenu());
    }

    @DeleteMapping("/documents/{id}/scans/{scanId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirerScan(@PathVariable Long id, @PathVariable Long scanId) {
        scans.retirer(id, scanId);
    }

    @PostMapping(path = "/parc/{id}/reception/fichiers", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FichierVue joindreReception(@PathVariable Long id, @RequestPart("fichier") MultipartFile fichier) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FichierVue.de(reception.joindre(id, fichier.getOriginalFilename(), fichier.getContentType(), in));
        }
    }

    @GetMapping("/parc/{id}/reception/fichiers/{fichierId}")
    public ResponseEntity<Resource> ouvrirReception(@PathVariable Long id, @PathVariable Long fichierId) {
        ReceptionVehiculeService.Fichier f = reception.ouvrir(id, fichierId);
        return ReponseFichier.de(f.infos(), f.contenu());
    }

    @DeleteMapping("/parc/{id}/reception/fichiers/{fichierId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirerReception(@PathVariable Long id, @PathVariable Long fichierId) {
        reception.retirer(id, fichierId);
    }

    /** Fréquence des entretiens pour tout le parc. */
    @GetMapping("/intervalles")
    public List<IntervallesEntretien.Intervalle> intervalles() {
        return intervalles.intervalles(null);
    }

    @PutMapping("/intervalles")
    public List<IntervallesEntretien.Intervalle> reglerIntervalles(@RequestBody List<IntervallesEntretien.Saisie> s) {
        return intervalles.regler(null, s);
    }

    /** Fréquence propre à un véhicule ; une opération non propre reprend la valeur du parc. */
    @PutMapping("/parc/{id}/intervalles")
    public List<IntervallesEntretien.Intervalle> reglerIntervalles(@PathVariable Long id, @RequestBody List<IntervallesEntretien.Saisie> s) {
        return intervalles.regler(id, s);
    }

    /** Ouvert à ceux qui utilisent le véhicule : agent, chauffeur en mission, secrétariat de l'entité. */
    @PostMapping("/parc/{id}/signalements")
    @ResponseStatus(HttpStatus.CREATED)
    public SignalementVue signaler(@PathVariable Long id, @RequestBody SaisieSignalement s) {
        return vue(signalements.signaler(id, s.type(), s.description()));
    }

    @PostMapping("/signalements/{id}/traitement")
    public SignalementVue traiterSignalement(@PathVariable Long id, @RequestBody SaisieSuite s) {
        return vue(signalements.traiter(id, s.suite()));
    }

    @GetMapping("/echeances")
    public List<EcheanceVehicules.Echeance> echeances() {
        return echeances.toutes();
    }

    // Vues ---------------------------------------------------------------------------------------

    /** Fiche complète d'un véhicule : affectations, missions, entretiens, papiers et échéances. */
    private FicheVehicule fiche(Vehicule v) {
        List<AffectationVue> historique = service.historique(v.getId()).stream()
                .map(a -> new AffectationVue(a.getId(), a.getTypeBeneficiaire(), noms.affectataire(a), a.getDateDebut(),
                        a.getDateFin(), a.getObservations(), a.getObservationsFin())).toList();
        List<MissionVue> missions = demandes.missionsDuVehicule(v.getId(), PageRequest.of(0, 50)).stream()
                .map(d -> new MissionVue(d.getId(), d.getDestination(), noms.direction(d.getDirectionId()), d.getDepart(),
                        d.getRetour(), noms.agent(d.getConducteurId()), d.getStatut(), d.getKilometrageDepart(),
                        d.getKilometrageRetour(), d.getRetourEffectif(), d.getProbleme())).toList();
        return new FicheVehicule(v.getId(), v.getImmatriculation(), v.getType(), v.getMarque(), v.getModele(), v.getAnnee(),
                v.getCouleur(), v.getNumeroChassis(), v.getNumeroMoteur(), v.getCarburant(), v.getPlaces(), v.getKilometrage(),
                v.getDateAcquisition(), v.getFournisseur(), v.getValeurAcquisition(), v.getStatut(), v.getObservations(),
                v.getDateReforme(), v.getDecisionReforme(), v.getMotifReforme(), v.getVersion(),
                parc.peutGerer() && v.getStatut() != StatutVehicule.REFORME,
                historique.stream().filter(a -> a.dateFin() == null).findFirst().orElse(null), historique, missions,
                entretiens(v.getId()),
                suivi.remplacements(v.getId()).stream().map(VehiculeControleur::vue).toList(),
                documents(suivi.documents(v.getId())),
                service.releves(v.getId()).stream().map(this::vue).toList(), echeances.duVehicule(v),
                intervalles.intervalles(v.getId()), signalements.duVehicule(v.getId()).stream().map(this::vue).toList(),
                photos.photo(v.getId()).map(FichierVue::de).orElse(null),
                new ReceptionVue(v.getModeAcquisition(), v.getDateReception(), v.getEtatReception(), service.compteurAReception(v), v.getRecuParId(), noms.agent(v.getRecuParId()),
                        reception.lister(v.getId()).stream().map(FichierVue::de).toList(),
                        parc.peutEnregistrer() && v.getStatut() != StatutVehicule.REFORME), v.isPlaqueEnAttente(),
                v.getStatut() == StatutVehicule.REFORME || v.getHorsServiceLe() == null ? null : new HorsServiceVue(v.getHorsServiceLe(), v.getHorsServiceMotif(), v.isHorsServiceDab()),
                v.getStatut() != StatutVehicule.REFORME && (parc.donneValidationFinale() || parc.peutGerer() && !v.isHorsServiceDab()));
    }

    private ParametresVue vue(ParametresVehicules p) {
        return new ParametresVue(p.getServiceGestionnaireId(), noms.direction(p.getServiceGestionnaireId()), p.getRappelKm(),
                p.getRappelJours(), p.getEcheanceJours(), p.getEcartConsommation(), p.getReparationLimiteLogistique(),
                p.getReparationLimiteDab(), p.getReserveEcartPourcent(), p.getReserveEcartGallons(), parc.donneValidationFinale(), p.getVersion());
    }

    private SignalementVue vue(SignalementVehicule s) {
        return new SignalementVue(s.getId(), s.getType(), s.getDescription(), s.getDate(), noms.compte(s.getCreePar()), s.getSuite(),
                s.getTraiteLe());
    }

    private ReleveVue vue(ReleveKilometrage r) {
        return new ReleveVue(r.getId(), r.getDate(), r.getKilometrage(), r.getOrigine(), r.getMotif(), noms.compte(r.getCreePar()));
    }

    private List<EntretienVue> entretiens(Long vehiculeId) {
        Map<Long, Long> demandees = suivi.demandesDeReparation(vehiculeId);
        return suivi.entretiens(vehiculeId).stream().map(e -> vue(e, demandees.get(e.getId()))).toList();
    }

    private static EntretienVue vue(EntretienVehicule e) {
        return vue(e, null);
    }

    private static EntretienVue vue(EntretienVehicule e, Long reparationId) {
        return new EntretienVue(e.getId(), e.getVehiculeId(), e.getType(), e.getStatut(), e.getDateDebut(), e.getDateFinPrevue(),
                e.getDateFin(), e.getGarage(), e.getTravaux(), e.getKilometrage(), e.getCout(), e.getProchainKilometrage(),
                e.getProchaineDate(), reparationId, e.getVersion());
    }

    private static RemplacementVue vue(RemplacementPiece r) {
        return new RemplacementVue(r.getId(), r.getType(), r.getPosition(), r.getDesignation(), r.getQuantite(), r.getLibelle(), r.getDate(), r.getKilometrage(), r.getReference(),
                r.getFournisseur(), r.getCout(), r.getProchainKilometrage(), r.getProchaineDate(), r.getVersion());
    }

    /** Papiers du véhicule, chacun avec ses scans. */
    private List<DocumentVue> documents(List<DocumentVehicule> liste) {
        Map<Long, List<FichierVue>> parDocument = scans.lister(liste.stream().map(DocumentVehicule::getId).toList()).stream()
                .collect(Collectors.groupingBy(ScanDocument::getDocumentId, Collectors.mapping(FichierVue::de, Collectors.toList())));
        return liste.stream().map(d -> new DocumentVue(d.getId(), d.getType(), d.getNumero(), d.getOrganisme(), d.getDateDebut(),
                d.getDateEcheance(), d.getMontant(), d.getObservations(), parDocument.getOrDefault(d.getId(), List.of()),
                d.getVersion())).toList();
    }

    public record SaisieSignalement(TypeSignalement type, String description) {
    }

    public record SaisieSuite(String suite) {
    }

    public record SignalementVue(Long id, TypeSignalement type, String description, LocalDate date, String auteur, String suite,
                                 LocalDate traiteLe) {
    }

    public record SaisieStatut(StatutVehicule statut, String motif, LocalDate date) {
    }

    public record SaisieReforme(LocalDate date, String decision, String motif) {
    }

    public record SaisieRestitution(LocalDate date, String observations) {
    }

    public record SaisieReleve(Integer kilometrage, LocalDate date, String motif) {
    }

    /** {@code regleLimites} : l'agent connecté fixe les montants des réparations et l'écart accepté dans la réserve. */
    public record ParametresVue(Long serviceGestionnaireId, String serviceGestionnaire, int rappelKm, int rappelJours,
                                int echeanceJours, int ecartConsommation, BigDecimal limiteLogistique, BigDecimal limiteDab,
                                BigDecimal reservePourcent, BigDecimal reserveGallons, boolean regleLimites, int version) {
    }

    public record AgentChoix(Long id, String matricule, String nomComplet, String direction) {
    }

    public record LigneVehicule(Long id, String immatriculation, String libelle, TypeVehicule type, Integer annee,
                                Integer places, int kilometrage, StatutVehicule statut, String affecteA, String enMissionA,
                                EcheanceVehicules.Etat echeance) {
    }

    public record AffectationVue(Long id, TypeAffectataire type, String beneficiaire, LocalDate dateDebut, LocalDate dateFin,
                                 String observations, String observationsFin) {
    }

    public record MissionVue(Long id, String destination, String direction, Instant depart, Instant retour, String conducteur,
                             StatutDemandeVehicule statut, Integer kilometrageDepart, Integer kilometrageRetour,
                             Instant retourEffectif, String probleme) {
    }

    /** {@code reparationId} : demande qui suit cet entretien ; elle seule le termine. */
    public record EntretienVue(Long id, Long vehiculeId, TypeEntretien type, StatutEntretien statut, LocalDate dateDebut,
                               LocalDate dateFinPrevue, LocalDate dateFin, String garage, String travaux, Integer kilometrage,
                               BigDecimal cout, Integer prochainKilometrage, LocalDate prochaineDate, Long reparationId, int version) {
    }

    public record RemplacementVue(Long id, TypeRemplacement type, PositionPneu position, String designation, int quantite, String libelle, LocalDate date, Integer kilometrage,
                                  String reference, String fournisseur, BigDecimal cout, Integer prochainKilometrage,
                                  LocalDate prochaineDate, int version) {
    }

    public record DocumentVue(Long id, TypeDocument type, String numero, String organisme, LocalDate dateDebut,
                              LocalDate dateEcheance, BigDecimal montant, String observations, List<FichierVue> scans,
                              int version) {
    }

    public record ReleveVue(Long id, LocalDate date, int kilometrage, OrigineReleve origine, String motif, String auteur) {
    }

    public record FicheVehicule(Long id, String immatriculation, TypeVehicule type, String marque, String modele, Integer annee,
                                String couleur, String numeroChassis, String numeroMoteur, Carburant carburant, Integer places,
                                int kilometrage, LocalDate dateAcquisition, String fournisseur, BigDecimal valeurAcquisition,
                                StatutVehicule statut, String observations, LocalDate dateReforme, String decisionReforme,
                                String motifReforme, int version, boolean modifiable, AffectationVue affectation,
                                List<AffectationVue> affectations, List<MissionVue> missions, List<EntretienVue> entretiens,
                                List<RemplacementVue> remplacements, List<DocumentVue> documents, List<ReleveVue> releves,
                                List<EcheanceVehicules.Echeance> echeances,
                                List<IntervallesEntretien.Intervalle> intervalles, List<SignalementVue> signalements, FichierVue photo,
                                ReceptionVue reception, boolean plaqueEnAttente, HorsServiceVue horsService, boolean changeStatut) {
    }

    /** Arrivée du véhicule à l'ARCA, avec ses papiers. */
    public record ReceptionVue(ModeAcquisition mode, LocalDate date, EtatReception etat, Integer kilometrage, Long recuParId, String recuPar,
                               List<FichierVue> fichiers, boolean modifiable) {
    }

    /** {@code parLeDirecteur} : lui seul peut remettre le véhicule en service. */
    public record HorsServiceVue(LocalDate date, String motif, boolean parLeDirecteur) {
    }
}
