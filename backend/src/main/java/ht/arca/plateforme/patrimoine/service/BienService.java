package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.AffectationDepot;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.depot.CategorieDepot;
import ht.arca.plateforme.patrimoine.depot.LieuDepot;
import ht.arca.plateforme.patrimoine.depot.NumerotationInventaire;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Categorie;
import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inventaire des biens (INF-01, INF-07, INF-11, RG-21, RG-24).
 *
 * <p>Le gestionnaire du parc informatique gère le matériel informatique, le gestionnaire du
 * patrimoine (logistique) le reste (D-25), chacun pour les services que couvre sa portée. La DG et
 * l'auditeur interne consultent. Hors de vue, un bien est « introuvable » (RG-05).
 *
 * <p>Numéro d'inventaire : la plateforme le génère pour un bien nouveau
 * ({@code ARCA-<catégorie>-<année>-0001}) ; un numéro repris d'un inventaire existant est conservé
 * tel quel. Il ne change plus ensuite et n'est jamais réattribué (RG-21).
 */
@Service
public class BienService {

    private static final int RESULTATS_MAX = 100;
    private static final String NUMERO_VALIDE = "[A-Za-z0-9][A-Za-z0-9 ./_-]{0,39}";

    private final BienDepot biens;
    private final CategorieDepot categories;
    private final LieuDepot lieux;
    private final AffectationDepot affectations;
    private final DirectionDepot directions;
    private final NumerotationInventaire numerotation;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final Clock horloge;

    public BienService(BienDepot biens, CategorieDepot categories, LieuDepot lieux, AffectationDepot affectations,
                       DirectionDepot directions, NumerotationInventaire numerotation,
                       CloisonnementService cloisonnement, JournalAudit audit, Clock horloge) {
        this.biens = biens;
        this.categories = categories;
        this.lieux = lieux;
        this.affectations = affectations;
        this.directions = directions;
        this.numerotation = numerotation;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.horloge = horloge;
    }

    /**
     * Données d'un bien. {@code numeroInventaire} ne se donne que pour un bien repris d'un inventaire
     * existant ; vide, la plateforme génère le numéro. {@code directionId} vide = service du
     * gestionnaire. {@code statut} ne sert qu'à la mise à jour (en service ou en réparation).
     */
    public record Saisie(String numeroInventaire, Long categorieId, String designation, String marque, String modele,
                         String numeroSerie, LocalDate dateAchat, String fournisseur, BigDecimal valeurAchat,
                         LocalDate finGarantie, Long lieuId, Long directionId, String observations,
                         String nomReseau, String adresseMac, String systemeExploitation, String processeur,
                         String memoire, String stockage, StatutBien statut) {
    }

    // Création et mise à jour -------------------------------------------------------------------

    /** Crée un bien. Le numéro d'inventaire est généré, sauf si un ancien numéro est repris. */
    @Transactional
    public Bien creer(Saisie s) {
        Categorie c = categorie(s.categorieId());
        if (!c.isActif()) {
            throw new ErreurMetier("CATEGORIE_INACTIVE", "Cette catégorie n'est plus utilisée.");
        }
        Long direction = s.directionId() != null ? s.directionId() : moi().directionId();
        exigerGestion(c.getDomaine(), direction);
        if (direction == null || directions.findById(direction).isEmpty()) {
            throw new ErreurMetier("DIRECTION_INCONNUE", "Choisissez le service qui gère le bien.");
        }
        String repris = Saisies.texte(s.numeroInventaire(), 40, "Numéro d'inventaire");
        String numero;
        if (repris != null) {
            if (!repris.matches(NUMERO_VALIDE)) {
                throw new ErreurMetier("NUMERO_INVALIDE",
                        "Le numéro d'inventaire s'écrit en lettres, chiffres, espaces et . / _ - (40 caractères au plus).");
            }
            if (biens.numeroPris(repris)) {
                throw new ErreurMetier("NUMERO_PRIS", "Le numéro « " + repris + " » est déjà attribué à un autre bien (RG-21).");
            }
            numero = repris;
        } else {
            numero = numeroGenere(c);
        }
        Bien b = new Bien(numero, repris != null, c, Saisies.obligatoire(s.designation(), 150, "Désignation"), direction);
        appliquer(b, s);
        biens.save(b);
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Inscription à l'inventaire du bien " + b.getNumeroInventaire())
                .entite("bien", b.getId()).apres(instantane(b)).construire());
        return b;
    }

    /** Modifie un bien ; son numéro d'inventaire ne change jamais (RG-21). */
    @Transactional
    public Bien modifier(Long id, Saisie s, Integer version) {
        Bien b = gere(id);
        Saisies.verifierVersion(Bien.class, b.getVersion(), version);
        if (s.numeroInventaire() != null && !s.numeroInventaire().isBlank()
                && !s.numeroInventaire().trim().equalsIgnoreCase(b.getNumeroInventaire())) {
            throw new ErreurMetier("NUMERO_FIGE", "Le numéro d'inventaire d'un bien ne change pas (RG-21).");
        }
        Map<String, Object> avant = instantane(b);
        if (s.categorieId() != null && !s.categorieId().equals(b.getCategorie().getId())) {
            Categorie c = categorie(s.categorieId());
            if (c.getDomaine() != b.getCategorie().getDomaine()) {
                throw new ErreurMetier("CHANGEMENT_DOMAINE",
                        "Un bien ne passe pas d'un domaine à l'autre : le matériel informatique et le reste n'ont pas le même gestionnaire.");
            }
            b.setCategorie(c);
        }
        if (s.directionId() != null && !s.directionId().equals(b.getDirectionId())) {
            exigerGestion(b.getCategorie().getDomaine(), s.directionId());
            if (directions.findById(s.directionId()).isEmpty()) {
                throw new ErreurMetier("DIRECTION_INCONNUE", "Choisissez le service qui gère le bien.");
            }
            b.setDirectionId(s.directionId());
        }
        b.setDesignation(Saisies.obligatoire(s.designation(), 150, "Désignation"));
        appliquer(b, s);
        if (s.statut() != null && s.statut() != b.getStatut()) {
            if (b.getStatut() == StatutBien.REFORME || s.statut() == StatutBien.REFORME) {
                throw new ErreurMetier("STATUT_REFORME", "La réforme se fait par sa propre action, sur décision (INF-07).");
            }
            b.setStatut(s.statut());
        }
        Map<String, Object> apres = instantane(b);
        List<String> changes = new ArrayList<>();
        apres.forEach((k, v) -> {
            if (!Objects.equals(v, avant.get(k))) {
                changes.add(k);
            }
        });
        if (!changes.isEmpty()) {
            audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION,
                            "Mise à jour du bien " + b.getNumeroInventaire())
                    .entite("bien", b.getId()).avant(avant).apres(apres).construire());
        }
        return b;
    }

    /** Réforme sur décision (INF-07) : le bien reste à l'inventaire et ne peut plus être affecté (RG-24). */
    @Transactional
    public Bien reformer(Long id, LocalDate date, String decision, String motif, Integer version) {
        Bien b = gere(id);
        Saisies.verifierVersion(Bien.class, b.getVersion(), version);
        if (b.getStatut() == StatutBien.REFORME) {
            throw new ErreurMetier("DEJA_REFORME", "Ce bien est déjà réformé.");
        }
        if (affectations.findByBienIdAndDateFinIsNull(b.getId()).isPresent()) {
            throw new ErreurMetier("BIEN_AFFECTE", "Ce bien est encore affecté : enregistrez d'abord sa restitution.");
        }
        LocalDate jour = date == null ? LocalDate.now(horloge) : date;
        if (jour.isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATE_FUTURE", "La date de réforme ne peut pas être dans le futur.");
        }
        b.reformer(jour, Saisies.obligatoire(decision, 150, "Référence de la décision"),
                Saisies.texte(motif, 500, "Motif"));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.DESACTIVATION,
                        "Réforme du bien " + b.getNumeroInventaire() + " (décision " + b.getDecisionReforme() + ")")
                .entite("bien", b.getId())
                .apres(Map.of("date_reforme", jour.toString(), "decision", b.getDecisionReforme()))
                .construire());
        return b;
    }

    // Consultation ------------------------------------------------------------------------------

    /** Recherche de biens, limitée aux domaines et aux entités que l'agent connecté peut voir. */
    @Transactional(readOnly = true)
    public Page<Bien> rechercher(String texte, Long categorieId, Collection<StatutBien> statuts, Pageable page) {
        Perimetre info = cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER);
        Perimetre logi = cloisonnement.perimetre(PermissionsPatrimoine.LOGISTIQUE_GERER);
        Perimetre consult = cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER);
        if (info.estVide() && logi.estVide() && consult.estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires du patrimoine.");
        }
        Collection<StatutBien> filtre = statuts == null || statuts.isEmpty() ? Arrays.asList(StatutBien.values()) : statuts;
        String motif = texte == null || texte.isBlank() ? null : "%" + texte.trim().toLowerCase() + "%";
        Pageable pp = page.getPageSize() > RESULTATS_MAX ? Pageable.ofSize(RESULTATS_MAX) : page;
        return biens.rechercher(info.touteLArca(), ids(info.directions()), logi.touteLArca(), ids(logi.directions()),
                consult.touteLArca(), ids(consult.directions()), categorieId, filtre, motif, pp);
    }

    /** Bien que l'agent peut consulter ; « introuvable » sinon. */
    @Transactional(readOnly = true)
    public Bien visible(Long id) {
        Bien b = biens.findById(id).orElseThrow(BienService::introuvable);
        if (!peutGerer(b) && !cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER).couvre(b.getDirectionId())) {
            throw introuvable();
        }
        return b;
    }

    /** Bien que l'agent gère (son domaine, son service) ; « introuvable » sinon. */
    @Transactional(readOnly = true)
    public Bien gere(Long id) {
        Bien b = biens.findById(id).orElseThrow(BienService::introuvable);
        if (!peutGerer(b)) {
            throw introuvable();
        }
        return b;
    }

    /** Bien sans contrôle d'accès, pour un autre service qui a déjà vérifié les droits. */
    @Transactional(readOnly = true)
    public Bien trouver(Long id) {
        return biens.findById(id).orElseThrow(BienService::introuvable);
    }

    public boolean peutGerer(Bien b) {
        return cloisonnement.perimetre(PermissionsPatrimoine.gerer(b.getCategorie().getDomaine())).couvre(b.getDirectionId());
    }

    // Outils ------------------------------------------------------------------------------------

    /** Prochain numéro d'inventaire libre de la catégorie pour l'année (ex. ARCA-INF-2026-0001). */
    private String numeroGenere(Categorie c) {
        int annee = LocalDate.now(horloge).getYear();
        // Un numéro repris peut déjà avoir la forme d'un numéro généré : on passe au suivant.
        for (int i = 0; i < 1000; i++) {
            String n = String.format("ARCA-%s-%d-%04d", c.getCode(), annee, numerotation.suivant(c.getId(), annee));
            if (!biens.numeroPris(n)) {
                return n;
            }
        }
        throw new IllegalStateException("Aucun numéro d'inventaire libre pour " + c.getCode() + " en " + annee);
    }

    /** Contrôle puis reporte la saisie sur le bien. */
    private void appliquer(Bien b, Saisie s) {
        b.setMarque(Saisies.texte(s.marque(), 100, "Marque"));
        b.setModele(Saisies.texte(s.modele(), 100, "Modèle"));
        b.setNumeroSerie(Saisies.texte(s.numeroSerie(), 100, "Numéro de série"));
        b.setFournisseur(Saisies.texte(s.fournisseur(), 150, "Fournisseur"));
        b.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
        if (s.dateAchat() != null && s.dateAchat().isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATE_FUTURE", "La date d'achat ne peut pas être dans le futur.");
        }
        if (s.dateAchat() != null && s.finGarantie() != null && s.finGarantie().isBefore(s.dateAchat())) {
            throw new ErreurMetier("GARANTIE_INVALIDE", "La garantie ne peut pas finir avant l'achat.");
        }
        if (s.valeurAchat() != null && s.valeurAchat().signum() < 0) {
            throw new ErreurMetier("VALEUR_INVALIDE", "La valeur d'achat ne peut pas être négative.");
        }
        b.setDateAchat(s.dateAchat());
        b.setFinGarantie(s.finGarantie());
        b.setValeurAchat(s.valeurAchat());
        if (s.lieuId() != null && lieux.findById(s.lieuId()).filter(l -> l.isActif()).isEmpty()) {
            throw new ErreurMetier("LIEU_INCONNU", "Lieu inconnu ou fermé.");
        }
        b.setLieuId(s.lieuId());
        boolean info = b.getCategorie().isChampsInformatiques();
        b.setNomReseau(info ? Saisies.texte(s.nomReseau(), 100, "Nom sur le réseau") : null);
        b.setAdresseMac(info ? Saisies.texte(s.adresseMac(), 30, "Adresse MAC") : null);
        b.setSystemeExploitation(info ? Saisies.texte(s.systemeExploitation(), 100, "Système d'exploitation") : null);
        b.setProcesseur(info ? Saisies.texte(s.processeur(), 100, "Processeur") : null);
        b.setMemoire(info ? Saisies.texte(s.memoire(), 50, "Mémoire") : null);
        b.setStockage(info ? Saisies.texte(s.stockage(), 50, "Stockage") : null);
    }

    /** La catégorie choisie, ou une erreur. */
    private Categorie categorie(Long id) {
        if (id == null) {
            throw new ErreurMetier("CATEGORIE_OBLIGATOIRE", "Choisissez la catégorie du bien.");
        }
        return categories.findById(id).orElseThrow(() -> new ErreurMetier("CATEGORIE_INCONNUE", "Catégorie inconnue."));
    }

    /** Refuse si l'agent connecté ne gère pas ce domaine (informatique ou logistique, D-25) pour cette entité. */
    private void exigerGestion(Domaine d, Long direction) {
        Perimetre p = cloisonnement.perimetre(PermissionsPatrimoine.gerer(d));
        if (p.estVide()) {
            throw ErreurMetier.interdit(d == Domaine.INFORMATIQUE
                    ? "Le matériel informatique est géré par le service informatique (D-25)."
                    : "Le mobilier et les équipements non informatiques sont gérés par la logistique (D-25).");
        }
        if (!p.couvre(direction)) {
            throw ErreurMetier.interdit("Vous ne gérez pas les biens de ce service.");
        }
    }

    private static UtilisateurConnecte moi() {
        return CloisonnementService.utilisateurCourant();
    }

    private static Collection<Long> ids(Set<Long> s) {
        return s.isEmpty() ? List.of(-1L) : s;
    }

    static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Bien introuvable.");
    }

    /** État du bien gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Bien b) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("numero_inventaire", b.getNumeroInventaire());
        v.put("categorie", b.getCategorie().getCode());
        v.put("designation", b.getDesignation());
        v.put("marque", b.getMarque());
        v.put("modele", b.getModele());
        v.put("numero_serie", b.getNumeroSerie());
        v.put("date_achat", b.getDateAchat() == null ? null : b.getDateAchat().toString());
        v.put("fournisseur", b.getFournisseur());
        v.put("valeur_achat", b.getValeurAchat() == null ? null : b.getValeurAchat().toPlainString());
        v.put("fin_garantie", b.getFinGarantie() == null ? null : b.getFinGarantie().toString());
        v.put("statut", b.getStatut().name());
        v.put("lieu_id", b.getLieuId());
        v.put("direction_id", b.getDirectionId());
        v.put("observations", b.getObservations());
        v.put("nom_reseau", b.getNomReseau());
        v.put("adresse_mac", b.getAdresseMac());
        v.put("systeme_exploitation", b.getSystemeExploitation());
        v.put("processeur", b.getProcesseur());
        v.put("memoire", b.getMemoire());
        v.put("stockage", b.getStockage());
        return v;
    }
}
