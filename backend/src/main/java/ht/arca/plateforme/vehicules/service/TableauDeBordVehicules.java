package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.DemandeReparationDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DotationCarburantDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Accueil du module : l'état du parc aujourd'hui et ce qui attend une action. */
@Service
public class TableauDeBordVehicules {

    private static final int LIGNES = 8;
    private static final int MOIS = 6;

    private final VehiculeDepot vehicules;
    private final AffectationVehiculeDepot affectations;
    private final DemandeVehiculeDepot demandes;
    private final BonCarburantDepot bons;
    private final DotationCarburantDepot dotations;
    private final DemandeVehiculeService service;
    private final EcheanceVehicules echeances;
    private final PermisService permis;
    private final ReparationService reparations;
    private final DemandeReparationDepot demandesDeReparation;
    private final FactureService factures;
    private final ParcService parc;
    private final DroitsService droits;
    private final Clock horloge;

    public TableauDeBordVehicules(VehiculeDepot vehicules, AffectationVehiculeDepot affectations,
                                  DemandeVehiculeDepot demandes, BonCarburantDepot bons, DotationCarburantDepot dotations,
                                  DemandeVehiculeService service, EcheanceVehicules echeances, PermisService permis,
                                  ReparationService reparations, DemandeReparationDepot demandesDeReparation,
                                  FactureService factures, ParcService parc, DroitsService droits, Clock horloge) {
        this.vehicules = vehicules;
        this.affectations = affectations;
        this.demandes = demandes;
        this.bons = bons;
        this.dotations = dotations;
        this.service = service;
        this.echeances = echeances;
        this.permis = permis;
        this.reparations = reparations;
        this.demandesDeReparation = demandesDeReparation;
        this.factures = factures;
        this.parc = parc;
        this.droits = droits;
        this.horloge = horloge;
    }

    /** Carburant donné par bon pour un mois, bons annulés exclus. */
    public record MoisCarburant(String mois, BigDecimal gallons, BigDecimal montant) {
    }

    /** {@code aReattribuer} : le véhicule attribué est tombé en panne ou est au garage. */
    public record Mission(DemandeVehicule demande, boolean enCours, boolean enRetard, boolean aReattribuer) {
    }

    public record Tableau(int vehicules, long disponibles, long affectes, long enMission, long enEntretien, long horsService,
                          long aValider, long aAttribuer, long aReattribuer, long echeancesDepassees, long echeancesProches,
                          long compteursARelever, List<EcheanceVehicules.Echeance> echeances, List<Mission> missions,
                          int fichesDuMois, List<MoisCarburant> generatrices, List<MoisCarburant> carburantVehicules,
                          long permisARenouveler, long reparations, long reparationsADecider, long facturesManquantes) {
    }

    /** Rassemble les chiffres et les listes de l'accueil du module. */
    @Transactional(readOnly = true)
    public Tableau tableau() {
        parc.exigerConsultation();
        Instant maintenant = horloge.instant();
        List<Vehicule> actifs = vehicules.findByStatutNotOrderByImmatriculation(StatutVehicule.REFORME);
        Map<Long, Vehicule> parId = actifs.stream().collect(Collectors.toMap(Vehicule::getId, Function.identity()));
        Set<Long> affectes = affectations.findByDateFinIsNull().stream().map(AffectationVehicule::getVehiculeId)
                .collect(Collectors.toSet());
        List<DemandeVehicule> attribuees = demandes.findByStatutOrderByDepartAscIdAsc(StatutDemandeVehicule.ATTRIBUEE);
        Set<Long> partis = attribuees.stream().filter(d -> d.enMission(maintenant)).map(DemandeVehicule::getVehiculeId)
                .collect(Collectors.toSet());
        // Les missions à réattribuer d'abord, pour qu'elles ne soient jamais coupées de la liste.
        List<Mission> missions = attribuees.stream().map(d -> {
            boolean enCours = d.enMission(maintenant);
            Vehicule v = parId.get(d.getVehiculeId());
            return new Mission(d, enCours, enCours && d.getRetour().isBefore(maintenant),
                    !enCours && (v == null || v.getStatut() != StatutVehicule.EN_SERVICE));
        }).sorted(Comparator.comparing(Mission::aReattribuer).reversed()).toList();
        List<EcheanceVehicules.Echeance> urgentes = echeances.toutes().stream()
                .filter(e -> e.etat() != EcheanceVehicules.Etat.A_VENIR).toList();
        LocalDate mois = droits.aujourdhui().withDayOfMonth(1);
        return new Tableau(actifs.size(),
                actifs.stream().filter(v -> v.getStatut() == StatutVehicule.EN_SERVICE)
                        .filter(v -> !affectes.contains(v.getId()) && !partis.contains(v.getId())).count(),
                affectes.size(), partis.size(),
                actifs.stream().filter(v -> v.getStatut() == StatutVehicule.EN_ENTRETIEN).count(),
                actifs.stream().filter(v -> v.getStatut() == StatutVehicule.HORS_SERVICE).count(),
                service.aValider(PageRequest.of(0, 1)).getTotalElements(),
                demandes.findByStatutOrderByDepartAscIdAsc(StatutDemandeVehicule.VALIDEE).size(),
                missions.stream().filter(Mission::aReattribuer).count(),
                urgentes.stream().filter(e -> e.etat() == EcheanceVehicules.Etat.DEPASSEE
                        && e.nature() != EcheanceVehicules.Nature.RELEVE).count(),
                urgentes.stream().filter(e -> e.etat() == EcheanceVehicules.Etat.PROCHE).count(),
                urgentes.stream().filter(e -> e.nature() == EcheanceVehicules.Nature.RELEVE).count(),
                urgentes.stream().limit(LIGNES).toList(), missions.stream().limit(LIGNES).toList(),
                dotations.findByMois(mois).stream().mapToInt(DotationCarburant::getNombreBons).sum(),
                carburant(mois, b -> b.getBienId() != null), carburant(mois, b -> b.getVehiculeId() != null),
                permis.lister().stream().filter(p -> p.etat() != EcheanceVehicules.Etat.A_VENIR).count(),
                demandesDeReparation.findByStatutIn(ReparationService.OUVERTES).size(), reparations.aDecider(), factures.manquantes());
    }

    /** Carburant des derniers mois ; un mois sans bon reste affiché. */
    private List<MoisCarburant> carburant(LocalDate mois, Predicate<BonCarburant> beneficiaire) {
        LocalDate debut = mois.minusMonths(MOIS - 1L);
        Map<LocalDate, List<BonCarburant>> parMois = bons.entre(debut, mois.plusMonths(1).minusDays(1), null, null).stream()
                .filter(b -> !b.isAnnule()).filter(beneficiaire).collect(Collectors.groupingBy(b -> b.getDate().withDayOfMonth(1)));
        List<MoisCarburant> liste = new ArrayList<>();
        for (LocalDate m = debut; !m.isAfter(mois); m = m.plusMonths(1)) {
            List<BonCarburant> duMois = parMois.getOrDefault(m, List.of());
            liste.add(new MoisCarburant(m.toString().substring(0, 7),
                    duMois.stream().map(BonCarburant::getGallons).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add),
                    duMois.stream().map(BonCarburant::getMontant).reduce(BigDecimal.ZERO, BigDecimal::add)));
        }
        return liste;
    }
}
