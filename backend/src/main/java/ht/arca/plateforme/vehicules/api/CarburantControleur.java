package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes.Plage;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.PieceEntretien;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import ht.arca.plateforme.vehicules.service.BonsEntiteService;
import ht.arca.plateforme.vehicules.service.CarburantService;
import ht.arca.plateforme.vehicules.service.NomsVehicules;
import ht.arca.plateforme.vehicules.service.ParcService;
import ht.arca.plateforme.vehicules.service.PieceEntretienService;
import ht.arca.plateforme.vehicules.service.SignatureBonsService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Dotations en bons de carburant (VEH-03), bons des véhicules et des génératrices, pièces du Stock pour les entretiens. */
@RestController
@RequestMapping("/api/vehicules")
public class CarburantControleur {

    private static final String MAGASINIER = "hasAuthority('STOCK_GERER')";

    private final CarburantService service;
    private final BonsEntiteService entites;
    private final BonsNumerotes numeros;
    private final PieceEntretienService pieces;
    private final ParcService parc;
    private final ArticleDepot articles;
    private final NomsVehicules noms;
    private final SignatureBonsService signatures;

    public CarburantControleur(CarburantService service, BonsEntiteService entites, BonsNumerotes numeros, PieceEntretienService pieces, ParcService parc, ArticleDepot articles,
                               NomsVehicules noms, SignatureBonsService signatures) {
        this.service = service;
        this.entites = entites;
        this.numeros = numeros;
        this.pieces = pieces;
        this.parc = parc;
        this.articles = articles;
        this.noms = noms;
        this.signatures = signatures;
    }

    // Dotations -------------------------------------------------------------------------------------

    @GetMapping("/dotations")
    public List<DotationVue> dotations(@RequestParam String mois) {
        Map<Long, Map<Integer, Long>> soldes = entites.soldes();
        return vues(service.dotations(mois), soldes).stream()
                .sorted(java.util.Comparator.comparing(DotationVue::beneficiaire, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @PostMapping("/dotations")
    @ResponseStatus(HttpStatus.CREATED)
    public DotationVue doter(@RequestBody CarburantService.SaisieDotation s) {
        return vue(service.doter(s), entites.soldes());
    }

    @PutMapping("/dotations/{id}")
    public DotationVue modifierDotation(@PathVariable Long id, @RequestBody CarburantService.SaisieDotation s) {
        return vue(service.modifierDotation(id, s), entites.soldes());
    }

    @DeleteMapping("/dotations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerDotation(@PathVariable Long id) {
        service.supprimerDotation(id);
    }

    @PostMapping("/dotations/reconduction")
    public Reconduites reconduire(@RequestBody SaisieMois s) {
        return new Reconduites(service.reconduire(s.mois()));
    }

    // Bons ----------------------------------------------------------------------

    /** Ouvert à tous : chacun y trouve ses bons personnels, et ceux des entités qu'il suit. */
    @GetMapping("/mes-bons")
    public MesBonsVue mesBons() {
        BonsEntiteService.MesBons m = entites.mesBons();
        return new MesBonsVue(
                m.soldes().entrySet().stream().map(e -> new SoldeEntite(e.getKey(), noms.direction(e.getKey()), e.getValue()))
                        .sorted(java.util.Comparator.comparing(SoldeEntite::libelle, String.CASE_INSENSITIVE_ORDER)).toList(),
                m.vehicules().stream().map(v -> new VehiculeEntite(v.vehicule().getId(), v.vehicule().getLibelle(),
                        v.vehicule().getCarburant(), v.vehicule().getKilometrage(), v.entites())).toList(),
                vues(m.recus(), m.soldes()), vues(m.donnes()),
                vues(m.personnels(), Map.of()), vues(m.aConfirmer()));
    }

    @GetMapping("/generatrices")
    public List<Generatrice> generatrices() {
        return service.generatrices().stream()
                .map(b -> new Generatrice(b.getId(), b.getNumeroInventaire(), b.getLibelle(), b.getStatut() == StatutBien.REFORME))
                .toList();
    }

    @GetMapping("/bons")
    public List<BonVue> bons(@RequestParam LocalDate du, @RequestParam LocalDate au, @RequestParam(required = false) Long bienId,
                             @RequestParam(required = false) Long vehiculeId) {
        return vues(service.bons(du, au, bienId, vehiculeId));
    }

    @PostMapping("/bons")
    @ResponseStatus(HttpStatus.CREATED)
    public BonVue emettre(@RequestBody CarburantService.SaisieBon s) {
        return vue(service.emettre(s));
    }

    @PutMapping("/bons/{id}")
    public BonVue modifierBon(@PathVariable Long id, @RequestBody CarburantService.SaisieBon s) {
        return vue(service.modifierBon(id, s));
    }

    /** Retour du chauffeur : gallons et kilométrage. */
    @PostMapping("/bons/{id}/retour")
    public BonVue retour(@PathVariable Long id, @RequestBody CarburantService.SaisieRetour s) {
        return vue(service.enregistrerRetour(id, s));
    }

    @PostMapping("/bons/{id}/annulation")
    public BonVue annuler(@PathVariable Long id, @RequestBody Texte s) {
        return vue(service.annuler(id, s.texte()));
    }

    // Pièces du Stock ----------------------------------------------------------------------------

    /** Articles actifs du catalogue du Stock, pour choisir une pièce. */
    @GetMapping("/articles")
    public List<ArticleChoix> articles(@RequestParam(required = false) String q) {
        parc.exigerGestion();
        String motif = q == null || q.isBlank() ? null : "%" + q.trim().toUpperCase() + "%";
        return articles.rechercher(motif, null, true, PageRequest.of(0, 30)).stream()
                .map(a -> new ArticleChoix(a.getId(), a.getCode(), a.getLibelle(), a.getUnite())).toList();
    }

    @GetMapping("/entretiens/{id}/pieces")
    public List<PieceVue> piecesDe(@PathVariable Long id) {
        return pieces.deLEntretien(id).stream().map(CarburantControleur::vue).toList();
    }

    @PostMapping("/entretiens/{id}/pieces")
    @ResponseStatus(HttpStatus.CREATED)
    public List<PieceVue> demander(@PathVariable Long id, @RequestBody SaisiePiece s) {
        pieces.demander(id, s.articleId(), s.quantite());
        return piecesDe(id);
    }

    @GetMapping("/pieces-a-servir")
    @PreAuthorize(MAGASINIER)
    public List<PieceVue> aServir() {
        return pieces.aServir().stream().map(CarburantControleur::vue).toList();
    }

    @PostMapping("/pieces/{id}/service")
    @PreAuthorize(MAGASINIER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void servir(@PathVariable Long id, @RequestBody Quantite s) {
        pieces.servir(id, s.quantite());
    }

    @PostMapping("/pieces/{id}/refus")
    @PreAuthorize(MAGASINIER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void refuser(@PathVariable Long id, @RequestBody Texte s) {
        pieces.refuser(id, s.texte());
    }

    // Vues ---------------------------------------------------------------------------------------

    private DotationVue vue(DotationCarburant c, Map<Long, Map<Integer, Long>> soldes) {
        return vues(List.of(c), soldes).getFirst();
    }

    private List<DotationVue> vues(List<DotationCarburant> liste, Map<Long, Map<Integer, Long>> soldes) {
        Map<Long, List<Plage>> plages = parCible(numeros.plagesDesDotations(liste.stream().map(DotationCarburant::getId).toList()));
        SignatureBonsService.Destinataire moi = signatures.moi();
        return liste.stream().map(d -> vue(d, soldes, plages.getOrDefault(d.getId(), List.of()), moi)).toList();
    }

    private static Map<Long, List<Plage>> parCible(List<Plage> plages) {
        return plages.stream().collect(java.util.stream.Collectors.groupingBy(Plage::cible));
    }

    private DotationVue vue(DotationCarburant c, Map<Long, Map<Integer, Long>> soldes, List<Plage> plages,
                            SignatureBonsService.Destinataire moi) {
        return new DotationVue(c.getId(), c.getMois().toString().substring(0, 7), c.getDirectionId(), c.getAgentId(),
                c.getMembreConseil(), noms.beneficiaire(c), c.getNombreBons(), c.getCoupures(), plages,
                c.getDirectionId() == null ? null : soldes.getOrDefault(c.getDirectionId(), Map.of()), c.getDateRemise(), c.getRecuPar(),
                c.isASigner(), c.isSignee(), c.isSignatureAVerifier(), moi.peutConfirmer(c), c.getObservations(), c.getVersion());
    }

    private BonVue vue(BonCarburant b) {
        return vues(List.of(b)).getFirst();
    }

    /**
     * Prépare les bons pour l'affichage : véhicules, génératrices et numéros sont lus en une fois pour toute la
     * liste.
     */
    private List<BonVue> vues(List<BonCarburant> liste) {
        SignatureBonsService.Destinataire moi = signatures.moi();
        Map<Long, Bien> biens = service.biensDes(liste);
        Map<Long, Vehicule> vehicules = service.vehiculesDes(liste);
        Map<Long, List<Plage>> plages = parCible(numeros.plagesDesBons(liste.stream().map(BonCarburant::getId).toList()));
        return liste.stream().map(b -> vue(b, plages.getOrDefault(b.getId(), List.of()), b.getVehiculeId() != null ? vehicules.get(b.getVehiculeId()).getLibelle()
                : Optional.ofNullable(biens.get(b.getBienId())).map(g -> g.getNumeroInventaire() + " · " + g.getLibelle())
                        .orElse("Génératrice"), moi)).toList();
    }

    private BonVue vue(BonCarburant b, List<Plage> plages, String beneficiaire, SignatureBonsService.Destinataire moi) {
        return new BonVue(b.getId(), b.getNumero(), b.getBienId(), b.getVehiculeId(), beneficiaire, b.getDirectionId(),
                noms.direction(b.getDirectionId()), b.getKilometrage(), b.getDate(), b.getCarburant(), b.getGallons(), b.getMontant(),
                b.getCoupures(), plages, b.getStation(), b.getRetirePar(), b.getRetireParId(),
                b.isASigner(), b.isSignee(), b.isSignatureAVerifier(), moi.peutConfirmer(b), b.getObservations(),
                b.isAchatDirect(), b.isDeReserve(), b.isAnnule(), b.getMotifAnnulation(), b.getVersion());
    }

    private static PieceVue vue(PieceEntretienService.Ligne l) {
        PieceEntretien p = l.piece();
        return new PieceVue(p.getId(), p.getEntretienId(), l.vehicule().getId(), l.vehicule().getLibelle(), l.article().getId(),
                l.article().getLibelle(), l.article().getUnite(), p.getQuantite(), p.getQuantiteServie(), p.getStatut(),
                p.getMotifRefus(), p.getTraiteeLe());
    }

    public record Texte(String texte) {
    }

    public record SaisieMois(String mois) {
    }

    public record Reconduites(int nombre) {
    }

    public record SaisiePiece(Long articleId, Integer quantite) {
    }

    public record Quantite(Integer quantite) {
    }

    /**
     * {@code solde} : bons qui restent aujourd'hui à l'entité, par valeur ; vide pour une personne. {@code peutConfirmer} :
     * l'agent connecté a reçu ces bons et peut le confirmer avec son compte.
     */
    public record DotationVue(Long id, String mois, Long directionId, Long agentId, String membreConseil, String beneficiaire,
                              int nombreBons, Map<Integer, Integer> coupures, List<Plage> numeros, Map<Integer, Long> solde, LocalDate dateRemise,
                              String recuPar, boolean aSigner, boolean signee, boolean signatureAVerifier, boolean peutConfirmer, String observations, int version) {
    }

    public record SoldeEntite(Long id, String libelle, Map<Integer, Long> solde) {
    }

    /** {@code entites} : entités suivies dont les bons peuvent servir pour ce véhicule. */
    public record VehiculeEntite(Long id, String libelle, Carburant carburant, int kilometrage, List<Long> entites) {
    }

    public record MesBonsVue(List<SoldeEntite> entites, List<VehiculeEntite> vehicules, List<DotationVue> recus,
                             List<BonVue> donnes, List<DotationVue> personnels, List<BonVue> aConfirmer) {
    }

    public record Generatrice(Long id, String numeroInventaire, String libelle, boolean reformee) {
    }

    public record BonVue(Long id, String numero, Long bienId, Long vehiculeId, String beneficiaire, Long directionId, String direction, Integer kilometrage,
                         LocalDate date, Carburant carburant, BigDecimal gallons, BigDecimal montant,
                         Map<Integer, Integer> coupures, List<Plage> numeros, String station, String retirePar, Long retireParId,
                         boolean aSigner, boolean signee, boolean signatureAVerifier, boolean peutConfirmer, String observations,
                         boolean achatDirect, boolean deReserve, boolean annule, String motifAnnulation, int version) {
    }

    public record ArticleChoix(Long id, String code, String libelle, String unite) {
    }

    public record PieceVue(Long id, Long entretienId, Long vehiculeId, String vehicule, Long articleId, String article,
                           String unite, int quantite, int quantiteServie, String statut, String motifRefus, Instant traiteeLe) {
    }
}
