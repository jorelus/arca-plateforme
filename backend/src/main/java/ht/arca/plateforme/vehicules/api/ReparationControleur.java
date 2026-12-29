package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.rh.api.SaisieDecisionPapier;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.service.DecisionPapierService;
import ht.arca.plateforme.vehicules.api.CarburantControleur.Texte;
import ht.arca.plateforme.vehicules.api.ReponseFichier.FichierVue;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.CategorieFichierReparation;
import ht.arca.plateforme.vehicules.domaine.DemandeReparation;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.FichierReparation;
import ht.arca.plateforme.vehicules.domaine.NatureEtapeReparation;
import ht.arca.plateforme.vehicules.domaine.StatutReparation;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import ht.arca.plateforme.vehicules.service.ConservationFactures;
import ht.arca.plateforme.vehicules.service.NomsVehicules;
import ht.arca.plateforme.vehicules.service.ReparationService;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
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

/** Demandes de réparation ; les droits sont contrôlés par {@link ReparationService}. */
@RestController
@RequestMapping("/api/vehicules")
public class ReparationControleur {

    private final ReparationService service;
    private final VehiculeDepot vehicules;
    private final EntretienVehiculeDepot entretiens;
    private final ConservationFactures conservation;
    private final NomsVehicules noms;
    private final DecisionPapierService papiers;

    public ReparationControleur(ReparationService service, VehiculeDepot vehicules, EntretienVehiculeDepot entretiens,
                                ConservationFactures conservation, NomsVehicules noms,
                                DecisionPapierService papiers) {
        this.papiers = papiers;
        this.service = service;
        this.vehicules = vehicules;
        this.entretiens = entretiens;
        this.conservation = conservation;
        this.noms = noms;
    }

    /** Demandes de réparation que l'utilisateur peut voir, en signalant celles qu'il doit décider. */
    @GetMapping("/reparations")
    public List<LigneReparation> lister() {
        List<DemandeReparation> liste = service.visibles();
        Map<Long, Vehicule> parId = vehicules.findAllById(liste.stream().map(DemandeReparation::getVehiculeId).distinct().toList()).stream()
                .collect(Collectors.toMap(Vehicule::getId, Function.identity()));
        return liste.stream().map(d -> new LigneReparation(d.getId(), parId.get(d.getVehiculeId()).getLibelle(), d.getDate(), d.getProbleme(),
                noms.compte(d.getDemandeurId()), d.getStatut(), d.getDevis(), service.actions(d).decider())).toList();
    }

    @GetMapping("/reparations/vehicules")
    public List<VehiculeChoix> vehicules() {
        return service.vehicules().stream().map(v -> new VehiculeChoix(v.getId(), v.getLibelle())).toList();
    }

    @PostMapping("/parc/{id}/reparations")
    @ResponseStatus(HttpStatus.CREATED)
    public FicheReparation demander(@PathVariable Long id, @RequestBody ReparationService.SaisieDemande s) {
        return fiche(service.demander(id, s).getId());
    }

    @GetMapping("/reparations/{id}")
    public FicheReparation lire(@PathVariable Long id) {
        return fiche(id);
    }

    @PutMapping("/reparations/{id}")
    public FicheReparation modifier(@PathVariable Long id, @RequestBody ReparationService.SaisieDemande s) {
        service.modifier(id, s);
        return fiche(id);
    }

    @PostMapping("/reparations/{id}/annulation")
    public FicheReparation annuler(@PathVariable Long id, @RequestBody Texte s) {
        service.annuler(id, s.texte());
        return fiche(id);
    }

    @PutMapping("/reparations/{id}/devis")
    public FicheReparation chiffrer(@PathVariable Long id, @RequestBody ReparationService.SaisieDevis s) {
        service.chiffrer(id, s);
        return fiche(id);
    }

    @PostMapping("/reparations/{id}/validation")
    public FicheReparation valider(@PathVariable Long id, @RequestBody Texte s) {
        service.valider(id, s.texte());
        return fiche(id);
    }

    @PostMapping("/reparations/{id}/refus")
    public FicheReparation refuser(@PathVariable Long id, @RequestBody Texte s) {
        service.refuser(id, s.texte());
        return fiche(id);
    }

    @PostMapping("/reparations/{id}/reserve")
    public FicheReparation reserver(@PathVariable Long id) {
        service.reserver(id, true);
        return fiche(id);
    }

    @DeleteMapping("/reparations/{id}/reserve")
    public FicheReparation leverReserve(@PathVariable Long id) {
        service.reserver(id, false);
        return fiche(id);
    }

    @PostMapping("/reparations/{id}/revision")
    public FicheReparation reviser(@PathVariable Long id, @RequestBody Texte s) {
        service.reviser(id, s.texte());
        return fiche(id);
    }

    @PostMapping("/reparations/{id}/garage")
    public FicheReparation demarrer(@PathVariable Long id, @RequestBody SaisieGarage s) {
        service.demarrer(id, s.sortiePrevue());
        return fiche(id);
    }

    @PostMapping("/reparations/{id}/retour")
    public FicheReparation terminer(@PathVariable Long id, @RequestBody ReparationService.SaisieRetour s) {
        service.terminer(id, s);
        return fiche(id);
    }

    @PostMapping(path = "/reparations/{id}/fichiers", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FichierVue joindre(@PathVariable Long id, @RequestParam CategorieFichierReparation categorie,
                              @RequestPart("fichier") MultipartFile fichier) throws IOException {
        try (InputStream in = fichier.getInputStream()) {
            return FichierVue.de(service.joindre(id, categorie, fichier.getOriginalFilename(), fichier.getContentType(), in));
        }
    }

    /** Décision signée sur papier par l'intérimaire extérieur du DG, avec le document. */
    @PostMapping(path = "/reparations/{id}/decision-papier", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FicheReparation enregistrerDecisionPapier(@PathVariable Long id, @ModelAttribute SaisieDecisionPapier s) throws IOException {
        service.enregistrerDecisionPapier(id, s.accorder(), s.motif(), s.document());
        return fiche(id);
    }

    @GetMapping("/reparations/{id}/decision-papier")
    public ResponseEntity<Resource> decisionPapier(@PathVariable Long id) {
        return SaisieDecisionPapier.afficher(service.decisionPapier(id));
    }

    @GetMapping("/reparations/{id}/fichiers/{fichierId}")
    public ResponseEntity<Resource> ouvrir(@PathVariable Long id, @PathVariable Long fichierId) {
        ReparationService.Fichier f = service.ouvrir(id, fichierId);
        return ReponseFichier.de(f.piece(), f.contenu());
    }

    @DeleteMapping("/reparations/{id}/fichiers/{fichierId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirer(@PathVariable Long id, @PathVariable Long fichierId) {
        service.retirer(id, fichierId);
    }

    /** Fiche complète d'une demande de réparation : véhicule, garage, fichiers, étapes et actions permises. */
    private FicheReparation fiche(Long id) {
        DemandeReparation d = service.visible(id);
        Vehicule v = vehicules.findById(d.getVehiculeId()).orElseThrow();
        EntretienVehicule e = d.getEntretienId() == null ? null : entretiens.findById(d.getEntretienId()).orElseThrow();
        Map<CategorieFichierReparation, List<FichierVue>> pieces = service.fichiers(List.of(id)).stream()
                .collect(Collectors.groupingBy(FichierReparation::getCategorie, Collectors.mapping(this::vue, Collectors.toList())));
        return new FicheReparation(id, v.getId(), v.getLibelle(), v.getStatut(), v.getKilometrage(), d.getDate(), d.getProbleme(), d.isImmobilise(),
                noms.compte(d.getDemandeurId()), d.getStatut(), d.getGarage(), d.getTravaux(), d.getDevis(), d.getReserveePar() != null, "DGA".equals(d.getDecideeA()),
                e == null ? null : new Garage(e.getDateDebut(), e.getDateFinPrevue(), e.getDateFin(), e.getTravaux(), e.getCout()),
                pieces.getOrDefault(CategorieFichierReparation.PHOTO, List.of()), pieces.getOrDefault(CategorieFichierReparation.DEVIS, List.of()),
                pieces.getOrDefault(CategorieFichierReparation.FACTURE, List.of()),
                d.getEtapes().stream().map(x -> new Etape(x.getNature(), noms.compte(x.getAuteurId()), x.getDate(), x.getCommentaire())).toList(),
                service.actions(d), d.getVersion(), papiers.vue(DecisionPapier.Objet.REPARATION, id, d.getDecideeA()));
    }

    /** Seules les factures sont protégées contre un retrait tardif. */
    private FichierVue vue(FichierReparation f) {
        return FichierVue.de(f, f.getCategorie() != CategorieFichierReparation.FACTURE || conservation.retirable(f));
    }

    public record SaisieGarage(LocalDate sortiePrevue) {
    }

    public record VehiculeChoix(Long id, String libelle) {
    }

    /** {@code aDecider} : la demande attend une action de l'agent connecté. */
    public record LigneReparation(Long id, String vehicule, LocalDate date, String probleme, String demandeur, StatutReparation statut,
                                  BigDecimal devis, boolean aDecider) {
    }

    public record Garage(LocalDate entree, LocalDate sortiePrevue, LocalDate sortie, String travaux, BigDecimal cout) {
    }

    public record Etape(NatureEtapeReparation nature, String auteur, Instant date, String commentaire) {
    }

    public record FicheReparation(Long id, Long vehiculeId, String vehicule, StatutVehicule statutVehicule, int kilometrage, LocalDate date,
                                  String probleme, boolean immobilise, String demandeur, StatutReparation statut, String garage, String travaux,
                                  BigDecimal devis, boolean reservee, boolean signeeParDelegation, Garage auGarage, List<FichierVue> photos, List<FichierVue> scansDevis,
                                  List<FichierVue> factures, List<Etape> etapes, ReparationService.Actions actions, int version,
                                  DecisionPapierService.Vue papier) {
    }
}
