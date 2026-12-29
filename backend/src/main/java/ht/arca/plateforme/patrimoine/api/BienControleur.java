package ht.arca.plateforme.patrimoine.api;

import ht.arca.plateforme.patrimoine.domaine.Affectation;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import ht.arca.plateforme.patrimoine.domaine.TypeBeneficiaire;
import ht.arca.plateforme.patrimoine.depot.AffectationDepot;
import ht.arca.plateforme.patrimoine.service.AffectationService;
import ht.arca.plateforme.patrimoine.service.Beneficiaires;
import ht.arca.plateforme.patrimoine.service.BienService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Inventaire des biens (INF-01, INF-07), affectations (INF-02, RG-22, RG-25) et « mes biens ». */
@RestController
@RequestMapping("/api/patrimoine")
public class BienControleur {

    private static final String GERER = ParametresPatrimoineControleur.GERER;
    private static final String LIRE = ParametresPatrimoineControleur.LIRE;

    private final BienService biens;
    private final AffectationService affectations;
    private final AffectationDepot depotAffectations;
    private final Beneficiaires beneficiaires;

    public BienControleur(BienService biens, AffectationService affectations, AffectationDepot depotAffectations,
                          Beneficiaires beneficiaires) {
        this.biens = biens;
        this.affectations = affectations;
        this.depotAffectations = depotAffectations;
        this.beneficiaires = beneficiaires;
    }

    // Biens -------------------------------------------------------------------------------------

    /** Recherche de biens, page par page (100 lignes au plus), avec le bénéficiaire actuel de chacun. */
    @GetMapping("/biens")
    @PreAuthorize(LIRE)
    public PageBiens rechercher(@RequestParam(required = false) String q,
                                @RequestParam(required = false) Long categorieId,
                                @RequestParam(required = false) List<StatutBien> statut,
                                @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "50") int taille) {
        Page<Bien> p = biens.rechercher(q, categorieId, statut,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(taille, 1), 100)));
        List<Long> ids = p.getContent().stream().map(Bien::getId).toList();
        var enCours = ids.isEmpty() ? List.<Affectation>of() : depotAffectations.enCours(ids);
        List<BienResume> elements = p.getContent().stream().map(b -> {
            Affectation a = enCours.stream().filter(x -> x.getBienId().equals(b.getId())).findFirst().orElse(null);
            return new BienResume(b.getId(), b.getNumeroInventaire(), b.getCategorie().getLibelle(),
                    b.getCategorie().getDomaine(), b.getLibelle(), b.getNumeroSerie(), b.getStatut(),
                    beneficiaires.lieu(b.getLieuId()), a == null ? null : beneficiaires.libelle(a));
        }).toList();
        return new PageBiens(elements, p.getTotalElements(), p.getNumber(), p.getTotalPages());
    }

    @PostMapping("/biens")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public FicheBien creer(@RequestBody SaisieBien s) {
        return fiche(biens.creer(s.versService()));
    }

    @GetMapping("/biens/{id}")
    @PreAuthorize(LIRE)
    public FicheBien consulter(@PathVariable Long id) {
        return fiche(biens.visible(id));
    }

    @PutMapping("/biens/{id}")
    @PreAuthorize(GERER)
    public FicheBien modifier(@PathVariable Long id, @RequestBody SaisieBien s) {
        return fiche(biens.modifier(id, s.versService(), s.version()));
    }

    @PostMapping("/biens/{id}/reforme")
    @PreAuthorize(GERER)
    public FicheBien reformer(@PathVariable Long id, @RequestBody SaisieReforme s) {
        return fiche(biens.reformer(id, s.date(), s.decision(), s.motif(), s.version()));
    }

    // Affectations ------------------------------------------------------------------------------

    @PostMapping("/biens/{id}/affectations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERER)
    public AffectationVue affecter(@PathVariable Long id, @RequestBody SaisieAffectation s) {
        return vue(affectations.affecter(id, new AffectationService.Saisie(s.type(), s.beneficiaireId(),
                s.dateDebut(), s.observations())));
    }

    @PostMapping("/affectations/{id}/restitution")
    @PreAuthorize(GERER)
    public AffectationVue restituer(@PathVariable Long id, @RequestBody SaisieRestitution s) {
        return vue(affectations.restituer(id, s.dateFin(), s.observations()));
    }

    /** Biens confiés à l'agent connecté (RG-25) : ouvert à tous les agents. */
    @GetMapping("/mes-biens")
    public List<BienConfieVue> mesBiens() {
        return affectations.mesBiens().stream()
                .map(c -> new BienConfieVue(c.bien().getId(), c.bien().getNumeroInventaire(), c.bien().getCategorie().getLibelle(),
                        c.bien().getLibelle(), c.bien().getNumeroSerie(), c.bien().getStatut(),
                        c.affectation().getDateDebut(), c.affectation().getId()))
                .toList();
    }

    /** Agents à qui confier un bien. */
    @GetMapping("/agents")
    @PreAuthorize(GERER)
    public List<AgentChoix> agents(@RequestParam(required = false) String q) {
        return affectations.agents(q).stream()
                .map(a -> new AgentChoix(a.getId(), a.getMatricule(), a.getNomComplet(), beneficiaires.direction(a.getDirectionId())))
                .toList();
    }

    // Vues --------------------------------------------------------------------------------------

    /** La fiche complète d'un bien, avec son affectation en cours et ses affectations passées. */
    private FicheBien fiche(Bien b) {
        List<AffectationVue> historique = affectations.historique(b.getId()).stream().map(this::vue).toList();
        AffectationVue enCours = historique.stream().filter(a -> a.dateFin() == null).findFirst().orElse(null);
        return new FicheBien(b.getId(), b.getNumeroInventaire(), b.isNumeroRepris(), b.getCategorie().getId(),
                b.getCategorie().getLibelle(), b.getCategorie().getDomaine(), b.getCategorie().isChampsInformatiques(),
                b.getDesignation(), b.getMarque(), b.getModele(), b.getNumeroSerie(), b.getDateAchat(), b.getFournisseur(),
                b.getValeurAchat(), b.getFinGarantie(), b.getStatut(), b.getLieuId(), beneficiaires.lieu(b.getLieuId()),
                b.getDirectionId(), beneficiaires.direction(b.getDirectionId()), b.getObservations(),
                b.getNomReseau(), b.getAdresseMac(), b.getSystemeExploitation(), b.getProcesseur(), b.getMemoire(),
                b.getStockage(), b.getDateReforme(), b.getDecisionReforme(), b.getMotifReforme(),
                enCours, historique, biens.peutGerer(b), b.getVersion());
    }

    private AffectationVue vue(Affectation a) {
        return new AffectationVue(a.getId(), a.getTypeBeneficiaire(), beneficiaires.libelle(a), a.getDateDebut(),
                a.getDateFin(), a.getObservations(), a.getObservationsFin());
    }

    public record SaisieBien(String numeroInventaire, Long categorieId, String designation, String marque,
                             String modele, String numeroSerie, LocalDate dateAchat, String fournisseur,
                             BigDecimal valeurAchat, LocalDate finGarantie, Long lieuId, Long directionId,
                             String observations, String nomReseau, String adresseMac, String systemeExploitation,
                             String processeur, String memoire, String stockage, StatutBien statut, Integer version) {
        BienService.Saisie versService() {
            return new BienService.Saisie(numeroInventaire, categorieId, designation, marque, modele, numeroSerie,
                    dateAchat, fournisseur, valeurAchat, finGarantie, lieuId, directionId, observations, nomReseau,
                    adresseMac, systemeExploitation, processeur, memoire, stockage, statut);
        }
    }

    public record SaisieReforme(LocalDate date, String decision, String motif, Integer version) {
    }

    public record SaisieAffectation(TypeBeneficiaire type, Long beneficiaireId, LocalDate dateDebut, String observations) {
    }

    public record SaisieRestitution(LocalDate dateFin, String observations) {
    }

    public record BienResume(Long id, String numeroInventaire, String categorie, Domaine domaine, String libelle,
                             String numeroSerie, StatutBien statut, String lieu, String affecteA) {
    }

    public record PageBiens(List<BienResume> elements, long total, int page, int pages) {
    }

    public record AffectationVue(Long id, TypeBeneficiaire type, String beneficiaire, LocalDate dateDebut,
                                 LocalDate dateFin, String observations, String observationsFin) {
    }

    public record FicheBien(Long id, String numeroInventaire, boolean numeroRepris, Long categorieId,
                            String categorie, Domaine domaine, boolean champsInformatiques, String designation,
                            String marque, String modele, String numeroSerie, LocalDate dateAchat, String fournisseur,
                            BigDecimal valeurAchat, LocalDate finGarantie, StatutBien statut, Long lieuId, String lieu,
                            Long directionId, String direction, String observations, String nomReseau,
                            String adresseMac, String systemeExploitation, String processeur, String memoire,
                            String stockage, LocalDate dateReforme, String decisionReforme, String motifReforme,
                            AffectationVue affectationEnCours, List<AffectationVue> historique, boolean modifiable,
                            int version) {
    }

    public record BienConfieVue(Long id, String numeroInventaire, String categorie, String libelle, String numeroSerie,
                                StatutBien statut, LocalDate depuis, Long affectationId) {
    }

    public record AgentChoix(Long id, String matricule, String nomComplet, String direction) {
    }
}
