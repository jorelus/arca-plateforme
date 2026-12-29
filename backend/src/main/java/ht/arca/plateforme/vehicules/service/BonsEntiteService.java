package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.BonsNumerotes;
import ht.arca.plateforme.vehicules.depot.DotationCarburantDepot;
import ht.arca.plateforme.vehicules.depot.TotalBons;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bons de carburant d'une entité (Orelus, 23 déc. 2026) : elle les reçoit de la logistique, puis son
 * secrétariat saisit ceux qu'il donne au chauffeur pour un véhicule affecté à l'entité. Les bons non
 * utilisés restent d'un mois à l'autre ; on ne donne jamais plus de bons d'une valeur qu'il n'en reste.
 */
@Service
public class BonsEntiteService {

    private static final int MOIS = 12;

    private final DotationCarburantDepot dotations;
    private final BonCarburantDepot bons;
    private final BonsNumerotes numeros;
    private final AffectationVehiculeDepot affectations;
    private final VehiculeService vehicules;
    private final ParcService parc;
    private final CloisonnementService cloisonnement;
    private final DirectionDepot directions;
    private final NomsVehicules noms;
    private final DroitsService droits;

    public BonsEntiteService(DotationCarburantDepot dotations, BonCarburantDepot bons, BonsNumerotes numeros, AffectationVehiculeDepot affectations,
                             VehiculeService vehicules, ParcService parc, CloisonnementService cloisonnement,
                             DirectionDepot directions, NomsVehicules noms, DroitsService droits) {
        this.dotations = dotations;
        this.bons = bons;
        this.numeros = numeros;
        this.affectations = affectations;
        this.vehicules = vehicules;
        this.parc = parc;
        this.cloisonnement = cloisonnement;
        this.directions = directions;
        this.noms = noms;
        this.droits = droits;
    }

    /** Véhicule affecté à une entité, avec les entités dont les bons peuvent servir pour lui. */
    public record VehiculeEntite(Vehicule vehicule, List<Long> entites) {
    }

    /**
     * {@code soldes} : bons restants par entité puis par valeur ; {@code personnels} : dotations de l'agent connecté ;
     * {@code aConfirmer} : bons qu'il a reçus comme chauffeur, sans signature.
     */
    public record MesBons(Map<Long, Map<Integer, Long>> soldes, List<VehiculeEntite> vehicules, List<DotationCarburant> recus,
                          List<BonCarburant> donnes, List<DotationCarburant> personnels, List<BonCarburant> aConfirmer) {
    }

    /** Bons des entités que l'agent connecté suit, et ses bons personnels, sur les douze derniers mois. */
    @Transactional(readOnly = true)
    public MesBons mesBons() {
        LocalDate aujourdhui = droits.aujourdhui();
        LocalDate depuis = aujourdhui.withDayOfMonth(1).minusMonths(MOIS - 1L);
        Agent moi = vehicules.moi();
        List<DotationCarburant> personnels = moi == null ? List.of()
                : dotations.findByMoisGreaterThanEqualAndAgentIdOrderByMoisDesc(depuis, moi.getId());
        List<BonCarburant> aConfirmer = moi == null ? List.of() : bons.aConfirmer(moi.getId()).stream().filter(BonCarburant::isASigner).toList();
        Perimetre p = cloisonnement.perimetre(PermissionsVehicules.BONS_ENTITE);
        if (p.estVide()) {
            return new MesBons(Map.of(), List.of(), List.of(), List.of(), personnels, aConfirmer);
        }
        List<DotationCarburant> recus = dotations.findByMoisGreaterThanEqualAndDirectionIdIsNotNullOrderByMoisDescIdDesc(depuis)
                .stream().filter(d -> p.couvre(d.getDirectionId())).toList();
        List<BonCarburant> donnes = bons.entre(depuis, aujourdhui, null, null).stream()
                .filter(b -> b.getDirectionId() != null && p.couvre(b.getDirectionId())).toList();

        Map<Long, Map<Integer, Long>> soldes = soldes();
        soldes.keySet().removeIf(id -> !p.couvre(id));
        recus.forEach(d -> soldes.computeIfAbsent(d.getDirectionId(), id -> new TreeMap<>()));
        List<VehiculeEntite> confies = new ArrayList<>();
        for (AffectationVehicule a : affectations.findByDateFinIsNull()) {
            if (a.getDirectionId() == null) {
                continue;
            }
            List<Long> sources = soldes.keySet().stream().filter(id -> memeBranche(id, a.getDirectionId())).sorted().toList();
            if (p.couvre(a.getDirectionId()) || !sources.isEmpty()) {
                Vehicule v = vehicules.trouver(a.getVehiculeId());
                if (v.getStatut() != StatutVehicule.REFORME) {
                    confies.add(new VehiculeEntite(v, sources));
                }
            }
        }
        return new MesBons(soldes, confies, recus, donnes, personnels, aConfirmer);
    }

    /** Bons restants par entité, puis par valeur ; une valeur épuisée n'y figure pas. */
    @Transactional(readOnly = true)
    public Map<Long, Map<Integer, Long>> soldes() {
        Map<Long, Map<Integer, Long>> soldes = new HashMap<>();
        dotations.remisAuxEntites().forEach(t -> ajouter(soldes, t, t.nombre()));
        bons.donnesParLesEntites().forEach(t -> ajouter(soldes, t, -t.nombre()));
        numeros.perdusDesEntites().forEach(t -> ajouter(soldes, t, -t.nombre()));
        soldes.values().forEach(s -> s.values().removeIf(n -> n == 0));
        return soldes;
    }

    private static void ajouter(Map<Long, Map<Integer, Long>> soldes, TotalBons t, long nombre) {
        soldes.computeIfAbsent(t.directionId(), id -> new TreeMap<>()).merge(t.valeur(), nombre, Long::sum);
    }

    /** Les saisies qui touchent aux soldes passent l'une après l'autre : un même bon n'est pas donné deux fois. */
    void verrouillerSoldes() {
        parc.verrouillerReservations();
    }

    /** À appeler une fois la saisie en base ; l'erreur annule la saisie. */
    void verifierSolde(Long directionId) {
        if (directionId == null) {
            return;
        }
        soldes().getOrDefault(directionId, Map.of()).forEach((valeur, reste) -> {
            if (reste < 0) {
                throw new ErreurMetier("SOLDE_INSUFFISANT", "Il manque " + -reste + (reste < -1 ? " bons" : " bon") + " de " + valeur
                        + " gourdes : " + noms.direction(directionId) + " n'en a pas reçu assez.");
            }
        });
    }

    /** Le secrétariat ou les responsables de l'entité ; la logistique peut corriger. */
    void exigerSaisie(Long directionId) {
        if (!parc.peutGerer() && !cloisonnement.perimetre(PermissionsVehicules.BONS_ENTITE).couvre(directionId)) {
            throw ErreurMetier.interdit("Vous ne gérez pas les bons de cette direction ou de ce service.");
        }
    }

    /** Une entité ne donne ses bons qu'aux véhicules affectés à elle ou à sa branche. */
    void exigerVehiculeAffecte(Long vehiculeId, Long directionId) {
        Long affectee = affectations.findByVehiculeIdAndDateFinIsNull(vehiculeId).map(AffectationVehicule::getDirectionId).orElse(null);
        if (affectee == null || !memeBranche(directionId, affectee)) {
            throw new ErreurMetier("VEHICULE_HORS_ENTITE",
                    "Ce véhicule n'est pas affecté à " + noms.direction(directionId) + " : voyez avec la logistique.");
        }
    }

    /** Une direction et ses services partagent leurs véhicules ; deux services voisins, non. */
    private boolean memeBranche(Long a, Long b) {
        return lignee(a).contains(b) || lignee(b).contains(a);
    }

    /** L'entité et ce qui la contient, jusqu'à sa direction : la DG ne partage pas les bons de toute l'ARCA. */
    private Set<Long> lignee(Long id) {
        Set<Long> ids = new HashSet<>();
        for (Direction d = directions.findById(id).orElse(null); d != null; d = d.getParent()) {
            ids.add(d.getId());
            if (d.getType().estDeRangDirection() || d.getType().estFixe()) {
                break;
            }
        }
        return ids;
    }
}
