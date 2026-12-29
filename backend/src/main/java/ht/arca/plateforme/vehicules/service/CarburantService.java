package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.DotationCarburantDepot;
import ht.arca.plateforme.vehicules.depot.RegistreVehicules;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.EntiteBons;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carburant. Des bons sont dotés chaque mois aux directions, aux services et à des personnes (VEH-03, D-33 ;
 * Orelus, 23 déc. 2026). Les véhicules et les génératrices reçoivent des bons, avec les gallons et le montant
 * (Orelus, 22 déc. 2026). Pour un véhicule, ils viennent de la logistique ou de ce que l'entité a reçu
 * ({@link BonsEntiteService}) ; les génératrices viennent du Patrimoine, catégorie {@value #CATEGORIE_GENERATRICES}.
 */
@Service
public class CarburantService {

    public static final String CATEGORIE_GENERATRICES = "GEN";
    /** Valeurs des bons, en gourdes (Orelus, 22 déc. 2026). */
    static final Set<Integer> VALEURS = Set.of(250, 500, 1000, 2500, 5000, 10000);

    private final DotationCarburantDepot dotations;
    private final BonCarburantDepot bons;
    private final RegistreVehicules registre;
    private final BienDepot biens;
    private final DirectionDepot directions;
    private final VehiculeDepot vehicules;
    private final VehiculeService compteurs;
    private final ParcService parc;
    private final NomsVehicules noms;
    private final BonsEntiteService entites;
    private final StockBonsService stock;
    private final ReserveCarburantService reserve;
    private final ConsommationVehicules consommation;
    private final NotificationService notifications;
    private final DroitsService droits;
    private final JournalAudit audit;

    public CarburantService(DotationCarburantDepot dotations, BonCarburantDepot bons, RegistreVehicules registre,
                            BienDepot biens, DirectionDepot directions, VehiculeDepot vehicules,
                            VehiculeService compteurs, ParcService parc, NomsVehicules noms, BonsEntiteService entites, StockBonsService stock,
                            ReserveCarburantService reserve,
                            ConsommationVehicules consommation,
                            NotificationService notifications, DroitsService droits, JournalAudit audit) {
        this.dotations = dotations;
        this.bons = bons;
        this.registre = registre;
        this.biens = biens;
        this.directions = directions;
        this.vehicules = vehicules;
        this.compteurs = compteurs;
        this.parc = parc;
        this.noms = noms;
        this.entites = entites;
        this.stock = stock;
        this.reserve = reserve;
        this.consommation = consommation;
        this.notifications = notifications;
        this.droits = droits;
        this.audit = audit;
    }

    /**
     * Un seul bénéficiaire : une entité, un agent ou un membre du Conseil, désigné par son nom. {@code numeros} : numéros
     * de série remis, par valeur ; sans eux, SIGA prend les plus anciens du stock.
     */
    public record SaisieDotation(String mois, Long directionId, Long agentId, String membreConseil,
                                 Map<Integer, Integer> coupures, Map<Integer, String> numeros, LocalDate dateRemise,
                                 String observations, Integer version) {
    }

    /**
     * {@code bienId} pour une génératrice, avec gallons et montant ; {@code vehiculeId} pour un véhicule, avec le
     * nombre de bons remis par valeur ({@code coupures}), dont le montant est le total ; {@code directionId} quand
     * ces bons sont pris sur ceux que l'entité a reçus ; {@code achatDirect} pour le plein d'un véhicule payé à la
     * station, sans bons, avec gallons, montant et kilométrage ; {@code deReserve} pour du carburant pris dans la réserve,
     * dont SIGA calcule le montant. {@code retireParId} est le chauffeur, dans son dossier RH ; {@code retirePar}, le nom
     * d'une personne extérieure à l'ARCA.
     */
    public record SaisieBon(Long bienId, Long vehiculeId, Long directionId, Integer kilometrage, LocalDate date, Carburant carburant,
                            BigDecimal gallons, BigDecimal montant, Map<Integer, Integer> coupures, Map<Integer, String> numeros, String station, Long retireParId, String retirePar, String observations,
                            Boolean achatDirect, Boolean deReserve, Integer version) {
    }

    /** Retour du chauffeur : {@code date} est celle du plein ; gallons et kilométrage sont obligatoires. */
    public record SaisieRetour(LocalDate date, Integer kilometrage, BigDecimal gallons, String station, Integer version) {
    }

    // Dotations ------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DotationCarburant> dotations(String mois) {
        parc.exigerConsultation();
        return dotations.findByMois(mois(mois));
    }

    /**
     * Dotation du mois pour un seul bénéficiaire : une direction ou un service, un agent, ou un membre du Conseil. Une fois
     * signée, elle ne change plus : d'autres bons le même mois sont une nouvelle dotation.
     */
    @Transactional
    public DotationCarburant doter(SaisieDotation s) {
        parc.exigerGestion();
        entites.verrouillerSoldes();
        LocalDate mois = mois(s.mois());
        String membre = Saisies.texte(s.membreConseil(), 150, "Membre du Conseil");
        if (Stream.of(s.directionId(), s.agentId(), membre).filter(Objects::nonNull).count() != 1) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Choisissez une direction ou un service, un agent, ou un membre du Conseil.");
        }
        if (s.directionId() != null) {
            directions.findById(s.directionId()).filter(CarburantService::dotable)
                    .orElseThrow(() -> new ErreurMetier("ENTITE_INCONNUE", "Direction ou service inconnu."));
        } else if (s.agentId() != null) {
            compteurs.agentActif(s.agentId());
        }
        DotationCarburant c = new DotationCarburant(mois, s.directionId(), s.agentId(), membre);
        if (dotations.dotationEnCours(mois, s.directionId(), s.agentId(), membre)) {
            throw new ErreurMetier("DEJA_DOTEE", noms.beneficiaire(c) + " a déjà sa dotation pour ce mois : modifiez-la.");
        }
        remplir(c, s);
        c = dotations.saveAndFlush(c);
        stock.remettre(c.getId(), Map.of(), remises(c), s.numeros());
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION, "Dotation de bons de carburant à " + noms.beneficiaire(c))
                .entite("dotation_carburant", c.getId()).apres(etat(c)).construire());
        if (c.getDateRemise() != null) {
            prevenir(c);
        }
        return c;
    }

    /**
     * Corrige une dotation ; les bons en trop reviennent au stock et le solde de l'entité ne doit pas devenir
     * négatif.
     */
    @Transactional
    public DotationCarburant modifierDotation(Long id, SaisieDotation s) {
        entites.verrouillerSoldes();
        DotationCarburant c = dotation(id);
        exigerNonSignee(c);
        Saisies.verifierVersion(DotationCarburant.class, c.getVersion(), s.version());
        Map<String, Object> avant = etat(c);
        Map<Integer, Integer> remisAvant = remises(c);
        boolean dejaRemise = c.getDateRemise() != null;
        remplir(c, s);
        c = dotations.saveAndFlush(c);
        stock.remettre(id, remisAvant, remises(c), s.numeros());
        entites.verifierSolde(c.getDirectionId());
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION,
                        "Dotation de bons de carburant à " + noms.beneficiaire(c))
                .entite("dotation_carburant", id).avant(avant).apres(etat(c)).construire());
        if (!dejaRemise && c.getDateRemise() != null) {
            prevenir(c);
        }
        return c;
    }

    /** Supprime une dotation et rend ses bons au stock, si l'entité ne les a pas déjà donnés. */
    @Transactional
    public void supprimerDotation(Long id) {
        entites.verrouillerSoldes();
        DotationCarburant c = dotation(id);
        exigerNonSignee(c);
        stock.remettre(id, remises(c), Map.of(), null);
        dotations.delete(c);
        dotations.flush();
        entites.verifierSolde(c.getDirectionId());
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.ANNULATION,
                        "Suppression de la dotation de bons de carburant à " + noms.beneficiaire(c))
                .entite("dotation_carburant", id).avant(etat(c)).construire());
    }

    /**
     * Reprend les bons du mois précédent pour les bénéficiaires qui n'ont pas encore leur dotation. Les
     * dotations d'avant les bons par valeur sont laissées de côté : on ne sait pas quoi reprendre.
     */
    @Transactional
    public int reconduire(String moisVoulu) {
        parc.exigerGestion();
        LocalDate mois = mois(moisVoulu);
        List<DotationCarburant> precedent = dotations.findByMois(mois.minusMonths(1)).stream()
                .filter(p -> !p.getCoupures().isEmpty()).toList();
        if (precedent.isEmpty()) {
            throw new ErreurMetier("RIEN_A_RECONDUIRE", "Aucune dotation en bons n'a été enregistrée le mois précédent.");
        }
        List<DotationCarburant> nouvelles = precedent.stream()
                .filter(p -> !dotations.dejaDotee(mois, p.getDirectionId(), p.getAgentId(), p.getMembreConseil()))
                .filter(this::encoreDotable)
                .map(p -> {
                    DotationCarburant n = new DotationCarburant(mois, p.getDirectionId(), p.getAgentId(), p.getMembreConseil());
                    n.setCoupures(p.getCoupures());
                    return n;
                }).toList();
        dotations.saveAll(nouvelles);
        if (!nouvelles.isEmpty()) {
            tracer(ActionAudit.CREATION, "Dotations de carburant reconduites pour " + moisVoulu + " : " + nouvelles.size(),
                    "dotation_carburant", null);
        }
        return nouvelles.size();
    }

    /** Le bénéficiaire peut encore recevoir des bons : entité toujours active, ou agent toujours en activité. */
    private boolean encoreDotable(DotationCarburant p) {
        if (p.getDirectionId() != null) {
            return directions.findById(p.getDirectionId()).filter(CarburantService::dotable).isPresent();
        }
        return p.getAgentId() == null || compteurs.enActivite(p.getAgentId());
    }

    /** Bons sortis du stock : aucun tant que la dotation n'est pas remise. */
    private static Map<Integer, Integer> remises(DotationCarburant c) {
        return c.getDateRemise() == null ? Map.of() : Map.copyOf(c.getCoupures());
    }

    private DotationCarburant dotation(Long id) {
        parc.exigerGestion();
        return dotations.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Dotation introuvable."));
    }

    /** La personne qui a reçu les bons a signé : on ne change plus ce qu'elle a signé. */
    private static void exigerNonSignee(EntiteBons r) {
        if (r.isSignee()) {
            throw new ErreurMetier("REMISE_SIGNEE", "La réception de ces bons est signée : ils ne changent plus.");
        }
    }

    /** Reporte la saisie sur la dotation, après contrôle. */
    private void remplir(DotationCarburant c, SaisieDotation s) {
        c.setCoupures(coupures(s.coupures()));
        c.setDateRemise(Saisies.pasFuture(s.dateRemise(), droits.aujourdhui(), "Date de remise"));
        c.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
    }

    /** Les bons sont remis : l'agent, ou ceux qui suivent les bons de l'entité, l'apprennent. */
    private void prevenir(DotationCarburant c) {
        Collection<Long> comptes = c.getDirectionId() != null
                ? droits.titulaires(PermissionsVehicules.BONS_ENTITE, c.getDirectionId())
                : compteurs.compteDe(c.getAgentId()).stream().toList();
        String detail = c.getNombreBons() + (c.getNombreBons() > 1 ? " bons" : " bon") + " pour " + montant(c.getCoupures())
                + " gourdes, à " + noms.beneficiaire(c) + ". Si la réception n'est pas encore signée, confirmez-la ici.";
        comptes.forEach(u -> notifications.notifier(u, Module.VEHICULES, "BONS_REMIS", "Bons de carburant remis", detail,
                "/vehicules/mes-bons"));
    }

    /** Valeurs de la dotation gardées au journal d'audit. */
    private static Map<String, Object> etat(DotationCarburant c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("mois", c.getMois().toString().substring(0, 7));
        m.put("bons", c.getCoupures().toString());
        m.put("date_remise", c.getDateRemise() == null ? null : c.getDateRemise().toString());
        return m;
    }

    private static boolean dotable(Direction d) {
        return d.isActif() && d.getType().accueilleDesComptes();
    }

    /** « 2026-12 » : le premier jour du mois. */
    static LocalDate mois(String mois) {
        try {
            return YearMonth.parse(Saisies.present(mois, "Mois")).atDay(1);
        } catch (java.time.format.DateTimeParseException e) {
            throw new ErreurMetier("MOIS_INVALIDE", "Mois invalide.");
        }
    }

    // Bons ----------------------------------------------------------------------

    /** Génératrices du Patrimoine, réformées comprises (leurs anciens bons restent lisibles). */
    @Transactional(readOnly = true)
    public List<Bien> generatrices() {
        parc.exigerConsultation();
        return biens.findByCategorieCodeOrderByNumeroInventaire(CATEGORIE_GENERATRICES);
    }

    @Transactional(readOnly = true)
    public List<BonCarburant> bons(LocalDate du, LocalDate au, Long bienId, Long vehiculeId) {
        parc.exigerConsultation();
        return bons.entre(du, au, bienId, vehiculeId);
    }

    @Transactional(readOnly = true)
    public Map<Long, Bien> biensDes(List<BonCarburant> liste) {
        return biens.findAllById(liste.stream().map(BonCarburant::getBienId).filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Bien::getId, Function.identity()));
    }

    @Transactional(readOnly = true)
    public Map<Long, Vehicule> vehiculesDes(List<BonCarburant> liste) {
        return vehicules.findAllById(liste.stream().map(BonCarburant::getVehiculeId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Vehicule::getId, Function.identity()));
    }

    /**
     * Remet un bon pour un véhicule ou une génératrice, depuis le stock de la logistique ou les bons d'une entité.
     */
    @Transactional
    public BonCarburant emettre(SaisieBon s) {
        if (s.directionId() == null) {
            parc.exigerGestion();
        } else {
            entites.exigerSaisie(s.directionId());
        }
        entites.verrouillerSoldes();
        LocalDate date = date(s);
        if ((s.bienId() == null) == (s.vehiculeId() == null)) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Choisissez un véhicule ou une génératrice.");
        }
        if (s.directionId() != null && s.vehiculeId() == null) {
            throw new ErreurMetier("VEHICULE_HORS_ENTITE", "Les bons d'une entité servent à ses véhicules.");
        }
        boolean direct = Boolean.TRUE.equals(s.achatDirect());
        if (direct && (s.vehiculeId() == null || s.directionId() != null)) {
            throw new ErreurMetier("ACHAT_DIRECT_INVALIDE", "Un plein payé directement est celui d'un véhicule, enregistré par la logistique.");
        }
        boolean deReserve = Boolean.TRUE.equals(s.deReserve());
        if (deReserve && (direct || s.directionId() != null)) {
            throw new ErreurMetier("SORTIE_INVALIDE", "Le carburant de la réserve est sorti par la logistique, sans bons.");
        }
        if (direct || deReserve && s.vehiculeId() != null) {
            Saisies.present(s.kilometrage(), "Kilométrage");
        }
        BonCarburant b;
        String pour;
        if (s.vehiculeId() != null) {
            Vehicule v = compteurs.enUsage(s.vehiculeId());
            if (s.directionId() != null) {
                entites.exigerVehiculeAffecte(v.getId(), s.directionId());
                exigerChauffeur(s);
            }
            verifierCarburant(v, s.carburant());
            exigerEnService(v, date);
            exigerRetours(v);
            if (s.kilometrage() != null) {
                compteurs.compteurDuPlein(v, s.kilometrage(), date);
            }
            b = direct ? BonCarburant.pleinPaye(numero(date), v.getId(), s.kilometrage())
                    : BonCarburant.pourVehicule(numero(date), v.getId(), s.directionId(), s.kilometrage());
            pour = "le véhicule " + v.getLibelle();
        } else {
            Bien g = generatrice(s.bienId());
            b = BonCarburant.pourGeneratrice(numero(date), g.getId());
            pour = "la génératrice " + g.getNumeroInventaire();
        }
        if (deReserve) {
            b.prendreDansLaReserve();
        }
        remplir(b, s, date);
        if (deReserve) {
            b.setMontant(reserve.prixDeSortie(b.getCarburant(), b.getGallons(), null));
        }
        b = bons.saveAndFlush(b);
        stock.donner(b.getId(), b.getDirectionId(), Map.of(), b.getCoupures(), s.numeros());
        entites.verifierSolde(b.getDirectionId());
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION,
                        (direct ? "Plein payé directement " : deReserve ? "Sortie de la réserve " : "Bon de carburant ") + b.getNumero() + " pour " + pour)
                .entite("bon_carburant", b.getId()).apres(etat(b)).construire());
        verifierConsommation(b);
        prevenirChauffeur(b, null);
        return b;
    }

    /** Corrige un bon ; son année, son véhicule et son kilométrage ne changent plus. */
    @Transactional
    public BonCarburant modifierBon(Long id, SaisieBon s) {
        entites.verrouillerSoldes();
        BonCarburant b = bon(id);
        Saisies.verifierVersion(BonCarburant.class, b.getVersion(), s.version());
        LocalDate date = date(s);
        if (date.getYear() != b.getDate().getYear()) {
            throw new ErreurMetier("ANNEE_DU_BON", "Le numéro du bon porte l'année " + b.getDate().getYear()
                    + " : annulez-le et faites-en un autre.");
        }
        if (b.getVehiculeId() != null) {
            // Le kilométrage a fait avancer le compteur : il se corrige sur la fiche du véhicule.
            if (!b.getVehiculeId().equals(s.vehiculeId()) || !Objects.equals(b.getKilometrage(), s.kilometrage())) {
                throw new ErreurMetier("BON_FIGE", "Le véhicule et le kilométrage d'un bon ne changent pas : annulez-le et faites-en un autre.");
            }
            vehicules.findById(b.getVehiculeId()).ifPresent(v -> verifierCarburant(v, s.carburant()));
        } else if (s.vehiculeId() != null) {
            throw new ErreurMetier("BON_FIGE", "Ce bon est celui d'une génératrice : annulez-le et faites-en un autre.");
        } else if (!b.getBienId().equals(s.bienId())) {
            b.setBienId(generatrice(s.bienId()).getId());
        }
        Map<String, Object> avant = etat(b);
        Map<Integer, Integer> donnesAvant = Map.copyOf(b.getCoupures());
        LocalDate dateAvant = b.getDate();
        Long chauffeurAvant = b.getRetireParId();
        String nomAvant = b.getRetirePar();
        if (b.getGallons() != null) {
            Saisies.present(s.gallons(), "Gallons");
        }
        if (b.isDeReserve()) {
            corrigerSortie(b, s);
        }
        remplir(b, s, date);
        if (b.getDirectionId() != null) {
            exigerChauffeur(s);
        }
        // Les gallons, la station et les observations restent corrigibles ; ce qui a été signé, non.
        boolean change = !donnesAvant.equals(b.getCoupures()) || !dateAvant.equals(b.getDate()) || !Objects.equals(chauffeurAvant, b.getRetireParId())
                || !Objects.equals(nomAvant, b.getRetirePar()) || s.numeros() != null && !s.numeros().isEmpty();
        if (change) {
            exigerNonSignee(b);
        }
        b = bons.saveAndFlush(b);
        stock.donner(id, b.getDirectionId(), donnesAvant, b.getCoupures(), s.numeros());
        entites.verifierSolde(b.getDirectionId());
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Bon de carburant " + b.getNumero())
                .entite("bon_carburant", id).avant(avant).apres(etat(b)).construire());
        prevenirChauffeur(b, chauffeurAvant);
        return b;
    }

    /** L'entité dit toujours à qui elle donne ses bons. */
    private static void exigerChauffeur(SaisieBon s) {
        if (s.retireParId() == null) {
            Saisies.obligatoire(s.retirePar(), 150, "Chauffeur");
        }
    }

    /** Celui qui retire les bons : un agent choisi dans les dossiers RH, ou une personne extérieure désignée par son nom. */
    private void retirer(BonCarburant b, SaisieBon s) {
        if (s.retireParId() == null) {
            b.setRetirePar(null, Saisies.texte(s.retirePar(), 150, "Retiré par"));
        } else if (!s.retireParId().equals(b.getRetireParId())) {
            b.setRetirePar(s.retireParId(), compteurs.agentActif(s.retireParId()).getNomComplet());
        }
    }

    /** Le chauffeur qui a un compte apprend qu'il a des bons à confirmer. */
    private void prevenirChauffeur(BonCarburant b, Long dejaPrevenu) {
        if (b.isASigner() && b.getRetireParId() != null && !b.getRetireParId().equals(dejaPrevenu)) {
            compteurs.compteDe(b.getRetireParId()).ifPresent(u -> notifications.notifier(u, Module.VEHICULES, "BONS_A_CONFIRMER",
                    "Bons de carburant à confirmer", "Bon " + b.getNumero() + " de " + montant(b.getCoupures())
                            + " gourdes. Si vous n'avez pas encore signé, confirmez la réception ici.", "/vehicules/mes-bons"));
        }
    }

    /** Sortie de la réserve corrigée : le prix suit les gallons, s'il en reste assez ; le carburant ne change pas. */
    private void corrigerSortie(BonCarburant b, SaisieBon s) {
        if (s.carburant() != b.getCarburant()) {
            throw new ErreurMetier("BON_FIGE", "Le carburant d'une sortie ne change pas : annulez-la et faites-en une autre.");
        }
        BigDecimal gallons = positif(s.gallons(), "Gallons", new BigDecimal("999999"));
        if (gallons.compareTo(b.getGallons()) != 0) {
            b.setMontant(reserve.prixDeSortie(b.getCarburant(), gallons, b));
        }
    }

    /**
     * Le chauffeur revient : ses gallons et le compteur sont obligatoires (Orelus, 23 déc. 2026). Le compteur
     * avance, ce qui déclenche le rappel du prochain entretien.
     */
    @Transactional
    public BonCarburant enregistrerRetour(Long id, SaisieRetour s) {
        BonCarburant b = bon(id);
        Saisies.verifierVersion(BonCarburant.class, b.getVersion(), s.version());
        if (!b.isRetourAttendu()) {
            throw new ErreurMetier("RETOUR_DEJA_SAISI", "Le retour de ce bon est déjà enregistré.");
        }
        Integer km = Saisies.present(s.kilometrage(), "Kilométrage");
        BigDecimal gallons = positif(s.gallons(), "Gallons", new BigDecimal("999999"));
        LocalDate date = Saisies.pasFuture(s.date() == null ? droits.aujourdhui() : s.date(), droits.aujourdhui(), "Date du plein");
        if (date.isBefore(b.getDate())) {
            throw new ErreurMetier("DATES_INVALIDES", "Le plein ne peut pas précéder la remise du bon, le " + Saisies.dateFr(b.getDate()) + ".");
        }
        if (!km.equals(b.getKilometrage())) {
            compteurs.compteurDuPlein(vehicules.findById(b.getVehiculeId()).orElseThrow(), km, date);
        }
        Map<String, Object> avant = etat(b);
        b.completer(km, gallons);
        if (s.station() != null && !s.station().isBlank()) {
            b.setStation(Saisies.texte(s.station(), 150, "Station"));
        }
        b = bons.saveAndFlush(b);
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Retour du bon de carburant " + b.getNumero())
                .entite("bon_carburant", id).avant(avant).apres(etat(b)).construire());
        verifierConsommation(b);
        return b;
    }

    private void verifierConsommation(BonCarburant b) {
        if (b.getVehiculeId() != null && !b.isRetourAttendu()) {
            vehicules.findById(b.getVehiculeId()).ifPresent(consommation::verifier);
        }
    }

    /** Un plein fait avant la mise hors service peut encore être saisi. */
    private static void exigerEnService(Vehicule v, LocalDate date) {
        if (v.getStatut() == StatutVehicule.HORS_SERVICE && (v.getHorsServiceLe() == null || !date.isBefore(v.getHorsServiceLe()))) {
            throw new ErreurMetier("VEHICULE_HORS_SERVICE", "Ce véhicule est hors service : il ne peut pas recevoir de carburant.");
        }
    }

    /**
     * Pas de nouveau bon tant que le retour du précédent n'est pas saisi pour ce véhicule. Sans cela les gallons et le
     * kilométrage ne seraient pas vraiment obligatoires.
     */
    private void exigerRetours(Vehicule v) {
        bons.retoursAttendus(v.getId()).stream().findFirst().ifPresent(b -> {
            throw new ErreurMetier("RETOUR_A_SAISIR", "Enregistrez d'abord le retour du bon " + b.getNumero()
                    + " de ce véhicule : gallons et kilométrage.");
        });
    }

    /** Un bon ne se supprime pas : son numéro reste, avec le motif, et il ne compte plus dans les totaux. */
    @Transactional
    public BonCarburant annuler(Long id, String motif) {
        entites.verrouillerSoldes();
        BonCarburant b = bon(id);
        stock.donner(id, b.getDirectionId(), b.getCoupures(), Map.of(), null);
        b.annuler(Saisies.obligatoire(motif, 500, "Motif"));
        tracer(ActionAudit.ANNULATION, "Annulation du bon de carburant " + b.getNumero(), "bon_carburant", id);
        return bons.saveAndFlush(b);
    }

    /** Bon que l'utilisateur peut encore modifier : il en a le droit et le bon n'est pas annulé. */
    private BonCarburant bon(Long id) {
        BonCarburant b = bons.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Bon introuvable."));
        if (b.getDirectionId() == null) {
            parc.exigerGestion();
        } else {
            entites.exigerSaisie(b.getDirectionId());
        }
        if (b.isAnnule()) {
            throw new ErreurMetier("BON_ANNULE", "Ce bon est annulé.");
        }
        return b;
    }

    private Bien generatrice(Long id) {
        return biens.findById(Saisies.present(id, "Génératrice"))
                .filter(b -> CATEGORIE_GENERATRICES.equals(b.getCategorie().getCode()) && b.getStatut() != StatutBien.REFORME)
                .orElseThrow(() -> new ErreurMetier("GENERATRICE_INCONNUE", "Choisissez une génératrice en service du Patrimoine."));
    }

    private String numero(LocalDate date) {
        return "BC-%d-%04d".formatted(date.getYear(), registre.numeroDeBon(date.getYear()));
    }

    /** Un moteur diesel ne prend que du diesel ; gazoline et hybride prennent de la gazoline. */
    private static void verifierCarburant(Vehicule v, Carburant demande) {
        if (v.getCarburant() == Carburant.ELECTRIQUE) {
            throw new ErreurMetier("CARBURANT_INVALIDE", "Ce véhicule est électrique : il ne prend pas de carburant.");
        }
        Carburant attendu = v.getCarburant() == Carburant.DIESEL ? Carburant.DIESEL : Carburant.GAZOLINE;
        if (Saisies.present(demande, "Carburant") != attendu) {
            throw new ErreurMetier("CARBURANT_INVALIDE", "Ce véhicule roule " + (attendu == Carburant.DIESEL ? "au diesel." : "à la gazoline."));
        }
    }

    private LocalDate date(SaisieBon s) {
        return Saisies.pasFuture(Saisies.present(s.date(), "Date"), droits.aujourdhui(), "Date");
    }

    /** Reporte la saisie sur le bon. Le montant est libre, sauf pour des bons remis, dont c'est le total, et pour la réserve, qui a son prix. */
    private void remplir(BonCarburant b, SaisieBon s, LocalDate date) {
        b.setDate(date);
        Carburant c = Saisies.present(s.carburant(), "Carburant");
        if (c != Carburant.DIESEL && c != Carburant.GAZOLINE) {
            throw new ErreurMetier("CARBURANT_INVALIDE", "Choisissez diesel ou gazoline.");
        }
        b.setCarburant(c);
        boolean parBons = b.getVehiculeId() != null && !b.isAchatDirect() && !b.isDeReserve();
        b.setGallons(parBons && s.gallons() == null ? null : positif(s.gallons(), "Gallons", new BigDecimal("999999")));
        if (parBons) {
            b.setCoupures(coupures(s.coupures()));
            b.setMontant(BigDecimal.valueOf(montant(b.getCoupures())));
        } else if (!b.isDeReserve()) {
            b.setMontant(positif(s.montant(), "Montant", new BigDecimal("999999999999")));
        }
        b.setStation(Saisies.texte(s.station(), 150, "Station"));
        retirer(b, s);
        b.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
    }

    static long montant(Map<Integer, Integer> coupures) {
        return coupures.entrySet().stream().mapToLong(e -> (long) e.getKey() * e.getValue()).sum();
    }

    /** Contrôle les bons saisis par valeur et ne garde que ceux dont le nombre n'est pas zéro. */
    private static Map<Integer, Integer> coupures(Map<Integer, Integer> saisie) {
        Map<Integer, Integer> retenues = new TreeMap<>();
        (saisie == null ? Map.<Integer, Integer>of() : saisie).forEach((valeur, nombre) -> {
            if (!VALEURS.contains(valeur)) {
                throw new ErreurMetier("VALEUR_DE_BON", "Il n'existe pas de bon de " + valeur + " gourdes.");
            }
            if (nombre != null && nombre != 0) {
                retenues.put(valeur, Saisies.entre(nombre, 1, 1000, "Nombre de bons de " + valeur + " gourdes"));
            }
        });
        if (retenues.isEmpty()) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Indiquez au moins un bon.");
        }
        return retenues;
    }

    /** Contrôle un nombre obligatoire, plus grand que zéro et sous le maximum. */
    static BigDecimal positif(BigDecimal n, String champ, BigDecimal max) {
        Saisies.montant(Saisies.present(n, champ), champ);
        if (n.signum() == 0 || n.compareTo(max) > 0) {
            throw new ErreurMetier("MONTANT_INVALIDE", champ + " : un nombre plus grand que zéro.");
        }
        return n;
    }

    /** Valeurs du bon gardées au journal d'audit. */
    private static Map<String, Object> etat(BonCarburant b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bien_id", b.getBienId());
        m.put("vehicule_id", b.getVehiculeId());
        m.put("direction_id", b.getDirectionId());
        m.put("date", b.getDate().toString());
        m.put("gallons", b.getGallons());
        m.put("montant", b.getMontant());
        m.put("kilometrage", b.getKilometrage());
        if (b.getVehiculeId() != null) {
            m.put("bons", b.isAchatDirect() ? "payé directement" : b.isDeReserve() ? "réserve" : b.getCoupures().toString());
        }
        return m;
    }

    private void tracer(ActionAudit action, String resume, String type, Long id) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite(type, id).construire());
    }
}
