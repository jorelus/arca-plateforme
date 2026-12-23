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
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.DotationCarburantDepot;
import ht.arca.plateforme.vehicules.depot.RegistreVehicules;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carburant. Des fiches sont dotées chaque mois à chaque direction et service (VEH-03, D-33). Les
 * véhicules et les génératrices reçoivent des bons, avec les gallons et le montant (Orelus, 22 déc.
 * 2026) ; les génératrices viennent du Patrimoine, catégorie {@value #CATEGORIE_GENERATRICES}.
 */
@Service
public class CarburantService {

    public static final String CATEGORIE_GENERATRICES = "GEN";
    /** Valeurs des bons remis pour les véhicules, en gourdes (Orelus, 22 déc. 2026). */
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
    private final DroitsService droits;
    private final JournalAudit audit;

    public CarburantService(DotationCarburantDepot dotations, BonCarburantDepot bons, RegistreVehicules registre,
                            BienDepot biens, DirectionDepot directions, VehiculeDepot vehicules,
                            VehiculeService compteurs, ParcService parc, NomsVehicules noms, DroitsService droits, JournalAudit audit) {
        this.dotations = dotations;
        this.bons = bons;
        this.registre = registre;
        this.biens = biens;
        this.directions = directions;
        this.vehicules = vehicules;
        this.compteurs = compteurs;
        this.parc = parc;
        this.noms = noms;
        this.droits = droits;
        this.audit = audit;
    }

    public record SaisieDotation(String mois, Long directionId, Integer nombreFiches, LocalDate dateRemise, String recuPar,
                                 String observations, Integer version) {
    }

    /**
     * {@code bienId} pour une génératrice, avec gallons et montant ; {@code vehiculeId} pour un véhicule, avec le
     * nombre de bons remis par valeur ({@code coupures}), dont le montant est le total.
     */
    public record SaisieBon(Long bienId, Long vehiculeId, Integer kilometrage, LocalDate date, Carburant carburant,
                            BigDecimal gallons, BigDecimal montant, Map<Integer, Integer> coupures, String station, String retirePar, String observations,
                            Integer version) {
    }

    // Dotations de fiches ------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DotationCarburant> dotations(String mois) {
        parc.exigerConsultation();
        return dotations.findByMois(mois(mois));
    }

    @Transactional
    public DotationCarburant doter(SaisieDotation s) {
        parc.exigerGestion();
        LocalDate mois = mois(s.mois());
        Direction d = directions.findById(Saisies.present(s.directionId(), "Direction ou service")).filter(CarburantService::dotable)
                .orElseThrow(() -> new ErreurMetier("ENTITE_INCONNUE", "Direction ou service inconnu."));
        if (dotations.existsByMoisAndDirectionId(mois, d.getId())) {
            throw new ErreurMetier("DEJA_DOTEE", d.getLibelle() + " a déjà sa dotation pour ce mois : modifiez-la.");
        }
        DotationCarburant c = new DotationCarburant(mois, d.getId(), 1);
        remplir(c, s);
        c = dotations.save(c);
        tracer(ActionAudit.CREATION, "Dotation de " + c.getNombreFiches() + " fiches de carburant à " + d.getLibelle(),
                "dotation_carburant", c.getId());
        return c;
    }

    @Transactional
    public DotationCarburant modifierDotation(Long id, SaisieDotation s) {
        DotationCarburant c = dotation(id);
        Saisies.verifierVersion(DotationCarburant.class, c.getVersion(), s.version());
        int avant = c.getNombreFiches();
        remplir(c, s);
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION,
                        "Dotation de carburant de " + noms.direction(c.getDirectionId()))
                .entite("dotation_carburant", id).avant(Map.of("nombre_fiches", avant))
                .apres(Map.of("nombre_fiches", c.getNombreFiches())).construire());
        return dotations.saveAndFlush(c);
    }

    @Transactional
    public void supprimerDotation(Long id) {
        DotationCarburant c = dotation(id);
        dotations.delete(c);
        tracer(ActionAudit.ANNULATION, "Suppression de la dotation de carburant de " + noms.direction(c.getDirectionId()),
                "dotation_carburant", id);
    }

    /** Reprend les quantités du mois précédent pour les entités qui n'ont pas encore leur dotation. */
    @Transactional
    public int reconduire(String moisVoulu) {
        parc.exigerGestion();
        LocalDate mois = mois(moisVoulu);
        List<DotationCarburant> precedent = dotations.findByMois(mois.minusMonths(1));
        if (precedent.isEmpty()) {
            throw new ErreurMetier("RIEN_A_RECONDUIRE", "Aucune dotation n'a été enregistrée le mois précédent.");
        }
        List<DotationCarburant> nouvelles = precedent.stream()
                .filter(p -> !dotations.existsByMoisAndDirectionId(mois, p.getDirectionId()))
                .filter(p -> directions.findById(p.getDirectionId()).filter(CarburantService::dotable).isPresent())
                .map(p -> new DotationCarburant(mois, p.getDirectionId(), p.getNombreFiches())).toList();
        dotations.saveAll(nouvelles);
        if (!nouvelles.isEmpty()) {
            tracer(ActionAudit.CREATION, "Dotations de carburant reconduites pour " + moisVoulu + " : " + nouvelles.size(),
                    "dotation_carburant", null);
        }
        return nouvelles.size();
    }

    private DotationCarburant dotation(Long id) {
        parc.exigerGestion();
        return dotations.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Dotation introuvable."));
    }

    private void remplir(DotationCarburant c, SaisieDotation s) {
        c.setNombreFiches(Saisies.entre(Saisies.present(s.nombreFiches(), "Nombre de fiches"), 1, 10000, "Nombre de fiches"));
        c.setDateRemise(Saisies.pasFuture(s.dateRemise(), droits.aujourdhui(), "Date de remise"));
        c.setRecuPar(Saisies.texte(s.recuPar(), 150, "Reçu par"));
        c.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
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

    @Transactional
    public BonCarburant emettre(SaisieBon s) {
        parc.exigerGestion();
        LocalDate date = date(s);
        if ((s.bienId() == null) == (s.vehiculeId() == null)) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Choisissez un véhicule ou une génératrice.");
        }
        BonCarburant b;
        String pour;
        if (s.vehiculeId() != null) {
            Vehicule v = compteurs.modifiable(s.vehiculeId());
            verifierCarburant(v, s.carburant());
            if (s.kilometrage() != null) {
                compteurs.compteurDuPlein(v, s.kilometrage(), date);
            }
            b = BonCarburant.pourVehicule(numero(date), v.getId(), s.kilometrage());
            pour = "le véhicule " + v.getLibelle();
        } else {
            Bien g = generatrice(s.bienId());
            b = BonCarburant.pourGeneratrice(numero(date), g.getId());
            pour = "la génératrice " + g.getNumeroInventaire();
        }
        remplir(b, s, date);
        b = bons.save(b);
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION,
                        "Bon de carburant " + b.getNumero() + " pour " + pour)
                .entite("bon_carburant", b.getId()).apres(etat(b)).construire());
        return b;
    }

    @Transactional
    public BonCarburant modifierBon(Long id, SaisieBon s) {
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
        remplir(b, s, date);
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Bon de carburant " + b.getNumero())
                .entite("bon_carburant", id).avant(avant).apres(etat(b)).construire());
        return bons.saveAndFlush(b);
    }

    /** Un bon ne se supprime pas : son numéro reste, avec le motif, et il ne compte plus dans les totaux. */
    @Transactional
    public BonCarburant annuler(Long id, String motif) {
        BonCarburant b = bon(id);
        b.annuler(Saisies.obligatoire(motif, 500, "Motif"));
        tracer(ActionAudit.ANNULATION, "Annulation du bon de carburant " + b.getNumero(), "bon_carburant", id);
        return bons.saveAndFlush(b);
    }

    private BonCarburant bon(Long id) {
        parc.exigerGestion();
        BonCarburant b = bons.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Bon introuvable."));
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

    private static void remplir(BonCarburant b, SaisieBon s, LocalDate date) {
        b.setDate(date);
        Carburant c = Saisies.present(s.carburant(), "Carburant");
        if (c != Carburant.DIESEL && c != Carburant.GAZOLINE) {
            throw new ErreurMetier("CARBURANT_INVALIDE", "Choisissez diesel ou gazoline.");
        }
        b.setCarburant(c);
        boolean vehicule = b.getVehiculeId() != null;
        b.setGallons(vehicule && s.gallons() == null ? null : positif(s.gallons(), "Gallons", new BigDecimal("999999")));
        if (vehicule) {
            b.setCoupures(coupures(s.coupures()));
            b.setMontant(BigDecimal.valueOf(b.getCoupures().entrySet().stream().mapToLong(e -> (long) e.getKey() * e.getValue()).sum()));
        } else {
            b.setMontant(positif(s.montant(), "Montant", new BigDecimal("999999999999")));
        }
        b.setStation(Saisies.texte(s.station(), 150, "Station"));
        b.setRetirePar(Saisies.texte(s.retirePar(), 150, "Retiré par"));
        b.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
    }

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

    private static BigDecimal positif(BigDecimal n, String champ, BigDecimal max) {
        Saisies.montant(Saisies.present(n, champ), champ);
        if (n.signum() == 0 || n.compareTo(max) > 0) {
            throw new ErreurMetier("MONTANT_INVALIDE", champ + " : un nombre plus grand que zéro.");
        }
        return n;
    }

    private static Map<String, Object> etat(BonCarburant b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bien_id", b.getBienId());
        m.put("vehicule_id", b.getVehiculeId());
        m.put("date", b.getDate().toString());
        m.put("gallons", b.getGallons());
        m.put("montant", b.getMontant());
        if (b.getVehiculeId() != null) {
            m.put("bons", b.getCoupures().toString());
        }
        return m;
    }

    private void tracer(ActionAudit action, String resume, String type, Long id) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite(type, id).construire());
    }
}
