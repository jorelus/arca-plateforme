package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.DemandeReparationDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DotationCarburantDepot;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.PieceEntretienDepot;
import ht.arca.plateforme.vehicules.depot.ReleveKilometrageDepot;
import ht.arca.plateforme.vehicules.depot.RemplacementPieceDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.DemandeReparation;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.OrigineReleve;
import ht.arca.plateforme.vehicules.domaine.PieceEntretien;
import ht.arca.plateforme.vehicules.domaine.ReleveKilometrage;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutReparation;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rapport du parc sur une période (Orelus, 23 déc. 2026) : véhicules, bons et carburant, en gallons et en
 * montant. Les bons annulés ne comptent pas. Les gallons sont facultatifs pour un véhicule : chaque total
 * dit combien de bons n'en portent pas, pour ne pas laisser croire qu'il est complet. S'y ajoutent les
 * véhicules qui ont besoin d'un service aujourd'hui et les pièces usagées changées pendant la période.
 */
@Service
public class RapportVehicules {

    private static final int ANNEES_MAX = 3;

    private final VehiculeDepot vehicules;
    private final AffectationVehiculeDepot affectations;
    private final DemandeVehiculeDepot demandes;
    private final EntretienVehiculeDepot entretiens;
    private final DemandeReparationDepot reparations;
    private final RemplacementPieceDepot remplacements;
    private final DocumentVehiculeDepot documents;
    private final ReleveKilometrageDepot releves;
    private static final String PAYE_DIRECTEMENT = "Payé directement à la station";
    private static final String DE_LA_RESERVE = "Pris dans la réserve";

    private final BonCarburantDepot bons;
    private final DotationCarburantDepot dotations;
    private final PieceEntretienDepot pieces;
    private final ArticleDepot articles;
    private final EcheanceVehicules echeances;
    private final ConsommationVehicules consommation;
    private final CoutsVehicules couts;
    private final CarburantService carburant;
    private final BonsEntiteService entites;
    private final ParcService parc;
    private final NomsVehicules noms;
    private final SelectionVehicules selections;
    private final OrganigrammeService organigramme;
    private final AgentDepot agents;
    private final Clock horloge;
    private final ZoneId fuseau;

    public RapportVehicules(VehiculeDepot vehicules, AffectationVehiculeDepot affectations, DemandeVehiculeDepot demandes,
                            EntretienVehiculeDepot entretiens, DemandeReparationDepot reparations, RemplacementPieceDepot remplacements,
                            DocumentVehiculeDepot documents, ReleveKilometrageDepot releves, BonCarburantDepot bons, DotationCarburantDepot dotations,
                            PieceEntretienDepot pieces, ArticleDepot articles, EcheanceVehicules echeances, ConsommationVehicules consommation, CoutsVehicules couts,
                            CarburantService carburant, BonsEntiteService entites, ParcService parc, NomsVehicules noms,
                            SelectionVehicules selections, OrganigrammeService organigramme, AgentDepot agents, Clock horloge,
                            @Value("${arca.fuseau-affichage}") String fuseau) {
        this.vehicules = vehicules;
        this.affectations = affectations;
        this.demandes = demandes;
        this.entretiens = entretiens;
        this.reparations = reparations;
        this.remplacements = remplacements;
        this.documents = documents;
        this.releves = releves;
        this.bons = bons;
        this.dotations = dotations;
        this.pieces = pieces;
        this.articles = articles;
        this.echeances = echeances;
        this.consommation = consommation;
        this.couts = couts;
        this.carburant = carburant;
        this.entites = entites;
        this.parc = parc;
        this.noms = noms;
        this.selections = selections;
        this.organigramme = organigramme;
        this.agents = agents;
        this.horloge = horloge;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** {@code sansGallons} : bons qui ne portent pas leurs gallons, donc absents du total en gallons. */
    public record Conso(int bons, BigDecimal gallons, BigDecimal montant, int sansGallons) {
    }

    /**
     * {@code entretien} : entretiens terminés et pièces changées. {@code kmParGallon} : vide si un bon n'a pas ses gallons.
     * {@code cout} : toutes les dépenses de la période. {@code consommation} : derniers pleins comparés à l'habitude, vide s'il y en a trop peu.
     */
    public record LigneVehicule(Long id, String libelle, String affectation, int missions, int kilometres, Conso carburant,
                                BigDecimal entretien, BigDecimal kmParGallon, ConsommationVehicules.Bilan consommation,
                                CoutsVehicules.Cout cout) {
    }

    /**
     * {@code directionId} vide : bons remis par la logistique elle-même. {@code reste} : aujourd'hui, en gourdes. Les bons
     * reçus et le reste ne dépendent pas d'un véhicule : ils sont vides quand le rapport n'en retient que certains.
     */
    public record LigneEntite(Long directionId, String libelle, Integer bonsRecus, Long montantRecu, Conso donnes, Long reste) {
    }

    /**
     * Une direction, une unité ou la Direction générale, avec ses services ; {@code directionId} vide : véhicules sans
     * affectation. {@code vehicules} : affectés au moins un jour de la période. Les lignes s'additionnent sans doublon.
     */
    public record LigneDirection(Long directionId, String libelle, int vehicules, int missions, Conso carburant,
                                 CoutsVehicules.Cout cout) {
    }

    /** Filtre appliqué, tel qu'il s'imprime. */
    public record Critere(String nom, String valeur) {
    }

    public record Chauffeur(Long id, String nom) {
    }

    public record LignePersonne(String nom, int bonsRecus, long montantRecu) {
    }

    public record LigneGeneratrice(Long id, String libelle, Conso carburant) {
    }

    public record LigneMois(String mois, Conso vehicules, Conso generatrices, Conso total) {
    }

    public record DetailBon(String numero, LocalDate date, String beneficiaire, String entite, Carburant carburant,
                            BigDecimal gallons, BigDecimal montant, Integer kilometrage, String station, String retirePar) {
    }

    public enum EtatService { AU_GARAGE, SIGNALE, DEPASSE, PROCHE, JAMAIS_FIXE }

    /** Service attendu par un véhicule, à la date du jour et non à la fin de la période. */
    public record LigneService(Long vehiculeId, String vehicule, String besoin, LocalDate date, Integer kilometrage,
                               int kilometrageActuel, EtatService etat) {
    }

    /** Papiers en vigueur aujourd'hui ; un papier jamais enregistré est vide. */
    public record LignePapiers(Long vehiculeId, String vehicule, Papier assurance, Papier vignette, Papier plaque,
                               Papier vitresTeintees) {
    }

    public record Papier(LocalDate expiration, EcheanceVehicules.Etat etat) {
    }

    /** {@code duStock} : pièce servie par le magasin pour un entretien, sans coût connu. */
    public record LignePiece(LocalDate date, Long vehiculeId, String vehicule, String piece, int quantite, Integer kilometrage,
                             String reference, String fournisseur, boolean duStock, BigDecimal cout) {
    }

    /** Demande déposée pendant la période ; {@code cout} : facture du garage, au retour du véhicule. */
    public record LigneReparation(Long id, LocalDate date, Long vehiculeId, String vehicule, String probleme, String demandeur,
                                  StatutReparation statut, String garage, BigDecimal devis, BigDecimal cout) {
    }

    public record Rapport(LocalDate du, LocalDate au, List<Critere> filtres, Conso vehicules, Conso generatrices, Conso total,
                          List<LigneVehicule> parVehicule, List<LigneDirection> parDirection, List<LigneEntite> parEntite, List<LignePersonne> personnes,
                          List<LigneGeneratrice> parGeneratrice, List<LigneMois> parMois, List<LigneService> services,
                          List<LignePiece> pieces, List<LignePapiers> papiers, List<LigneReparation> reparations, List<DetailBon> bons) {
    }

    /** Calcule le rapport de la période, avec les filtres choisis. */
    @Transactional(readOnly = true)
    public Rapport rapport(LocalDate du, LocalDate au, FiltreRapport filtre) {
        parc.exigerConsultation();
        if (du.isAfter(au)) {
            throw new ErreurMetier("DATES_INVALIDES", "La date de fin précède la date de début.");
        }
        if (du.plusYears(ANNEES_MAX).isBefore(au)) {
            throw new ErreurMetier("PERIODE_TROP_LONGUE", "Choisissez une période de " + ANNEES_MAX + " ans au plus.");
        }
        Map<Long, Vehicule> parId = vehicules.findAll().stream().collect(Collectors.toMap(Vehicule::getId, Function.identity()));
        List<Critere> criteres = criteres(filtre, parId);
        List<DemandeVehicule> terminees = demandes.findByStatutAndRetourEffectifGreaterThanEqualAndRetourEffectifLessThan(
                StatutDemandeVehicule.CLOTUREE, debut(du), debut(au.plusDays(1)));
        SelectionVehicules.Selection selection = selections.pour(filtre, parId, terminees);
        List<DemandeVehicule> missions = terminees.stream().filter(selection::mission).toList();
        List<BonCarburant> valables = bons.entre(du, au, null, null).stream().filter(b -> !b.isAnnule()).filter(selection::bon).toList();
        List<BonCarburant> duParc = valables.stream().filter(b -> b.getVehiculeId() != null).toList();
        List<BonCarburant> desGeneratrices = valables.stream().filter(b -> b.getBienId() != null).toList();
        List<CoutsVehicules.Depense> depenses = couts.entre(du, au).stream()
                .filter(d -> d.bon() != null ? selection.bon(d.bon()) : selection.affecte(d.vehiculeId(), d.date())).toList();
        Map<Long, String> generatrices = carburant.biensDes(valables).values().stream()
                .collect(Collectors.toMap(Bien::getId, g -> g.getNumeroInventaire() + " · " + g.getLibelle()));
        List<DotationCarburant> remises = filtre.viseDesVehicules() || filtre.carburant() != null ? null
                : dotations.findByDateRemiseBetween(du, au).stream().filter(d -> selection.retientEntite(
                        d.getDirectionId() != null ? d.getDirectionId() : selection.entiteDeLAgent(d.getAgentId()))).toList();
        // Services et papiers décrivent la situation d'aujourd'hui.
        LocalDate aujourdhui = LocalDate.now(horloge.withZone(fuseau));
        List<Vehicule> suivis = parId.values().stream().filter(v -> selection.affecte(v.getId(), aujourdhui)).toList();
        Set<Long> idsSuivis = suivis.stream().map(Vehicule::getId).collect(Collectors.toSet());
        List<EcheanceVehicules.Echeance> aVenir = echeances.toutes().stream().filter(e -> idsSuivis.contains(e.vehiculeId())).toList();
        return new Rapport(du, au, criteres, conso(duParc), conso(desGeneratrices), conso(valables),
                parVehicule(du, au, selection, duParc, missions, depenses, parId), parDirection(du, au, selection, duParc, missions, depenses, parId),
                parEntite(duParc, remises), remises == null ? List.of() : personnes(remises),
                grouper(desGeneratrices, BonCarburant::getBienId).entrySet().stream()
                        .map(e -> new LigneGeneratrice(e.getKey(), generatrices.getOrDefault(e.getKey(), "Génératrice"), conso(e.getValue())))
                        .sorted(Comparator.comparing(LigneGeneratrice::libelle)).toList(),
                parMois(du, au, duParc, desGeneratrices), services(suivis, aVenir),
                pieces(du, au, parId).stream().filter(p -> selection.affecte(p.vehiculeId(), p.date())).toList(),
                papiers(suivis, aVenir), reparations(du, au, selection, parId),
                valables.stream().map(b -> new DetailBon(b.getNumero(), b.getDate(),
                        b.getVehiculeId() != null ? parId.get(b.getVehiculeId()).getLibelle()
                                : generatrices.getOrDefault(b.getBienId(), "Génératrice"),
                        b.isAchatDirect() ? PAYE_DIRECTEMENT : b.isDeReserve() ? DE_LA_RESERVE : noms.direction(b.getDirectionId()), b.getCarburant(), b.getGallons(), b.getMontant(), b.getKilometrage(),
                        b.getStation(), b.getRetirePar())).toList());
    }

    /** Le même rapport, en fichier Excel. */
    @Transactional(readOnly = true)
    public byte[] classeur(LocalDate du, LocalDate au, FiltreRapport filtre) {
        return ClasseurRapport.de(rapport(du, au, filtre));
    }

    /** Agents à qui un véhicule a été confié ou qui ont conduit une mission. */
    @Transactional(readOnly = true)
    public List<Chauffeur> chauffeurs() {
        parc.exigerConsultation();
        Set<Long> ids = new TreeSet<>(demandes.conducteurs());
        affectations.findAll().stream().map(AffectationVehicule::getAgentId).filter(Objects::nonNull).forEach(ids::add);
        return agents.findAllById(ids).stream().map(a -> new Chauffeur(a.getId(), a.getNomComplet()))
                .sorted(Comparator.comparing(Chauffeur::nom, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** Filtres choisis, en clair, pour les rappeler en tête du rapport. */
    private List<Critere> criteres(FiltreRapport f, Map<Long, Vehicule> parId) {
        List<Critere> liste = new ArrayList<>();
        if (f.directionId() != null) {
            liste.add(new Critere("Direction ou service", noms.direction(f.directionId())));
        }
        if (f.type() != null) {
            liste.add(new Critere("Type de véhicule", switch (f.type()) {
                case VOITURE -> "Voiture";
                case TOUT_TERRAIN -> "Tout-terrain";
                case PICK_UP -> "Pick-up";
                case MINIBUS -> "Minibus";
                case CAMION -> "Camion";
                case MOTO -> "Moto";
                case AUTRE -> "Autre";
            }));
        }
        if (f.vehiculeId() != null) {
            Vehicule v = parId.get(f.vehiculeId());
            if (v == null) {
                throw new ErreurMetier("VEHICULE_INCONNU", "Véhicule introuvable.");
            }
            liste.add(new Critere("Véhicule", v.getLibelle()));
        }
        if (f.chauffeurId() != null) {
            liste.add(new Critere("Chauffeur", agents.findById(f.chauffeurId()).map(Agent::getNomComplet)
                    .orElseThrow(() -> new ErreurMetier("AGENT_INCONNU", "Chauffeur introuvable."))));
        }
        if (f.carburant() != null) {
            liste.add(new Critere("Carburant", f.carburant() == Carburant.DIESEL ? "Diesel" : "Gazoline"));
        }
        return liste;
    }

    /** Une ligne par véhicule : missions, kilomètres, carburant, entretien et coût. */
    private List<LigneVehicule> parVehicule(LocalDate du, LocalDate au, SelectionVehicules.Selection selection, List<BonCarburant> duParc,
                                            List<DemandeVehicule> terminees, List<CoutsVehicules.Depense> depenses, Map<Long, Vehicule> parId) {
        Map<Long, List<BonCarburant>> parVehicule = grouper(duParc, BonCarburant::getVehiculeId);
        Map<Long, Long> missions = terminees.stream().collect(Collectors.groupingBy(DemandeVehicule::getVehiculeId, Collectors.counting()));
        Map<Long, Integer> kilometres = kilometres(du, au, selection);
        Map<Long, List<CoutsVehicules.Depense>> parDepense = depenses.stream()
                .collect(Collectors.groupingBy(CoutsVehicules.Depense::vehiculeId));
        Map<Long, AffectationVehicule> affectes = affectations.findByDateFinIsNull().stream()
                .collect(Collectors.toMap(AffectationVehicule::getVehiculeId, Function.identity()));
        // Un véhicule réformé ou rendu reste dans le rapport des périodes où il a servi.
        return parId.values().stream()
                .filter(v -> v.getStatut() != StatutVehicule.REFORME && selection.affectePendant(v.getId(), du, au)
                        || parVehicule.containsKey(v.getId()) || missions.containsKey(v.getId())
                        || parDepense.containsKey(v.getId()) || kilometres.getOrDefault(v.getId(), 0) > 0)
                .sorted(Comparator.comparing(Vehicule::getImmatriculation))
                .map(v -> {
                    Conso c = conso(parVehicule.getOrDefault(v.getId(), List.of()));
                    int km = kilometres.getOrDefault(v.getId(), 0);
                    CoutsVehicules.Cout cout = CoutsVehicules.somme(parDepense.getOrDefault(v.getId(), List.of()));
                    return new LigneVehicule(v.getId(), v.getLibelle(),
                            affectes.containsKey(v.getId()) ? noms.affectataire(affectes.get(v.getId())) : null,
                            missions.getOrDefault(v.getId(), 0L).intValue(), km, c, cout.entretien().add(cout.pieces()),
                            km == 0 || c.sansGallons() > 0 || c.gallons().signum() == 0 ? null
                                    : ConsommationVehicules.arrondi(km / c.gallons().doubleValue()),
                            consommation.bilan(v.getId()).orElse(null), cout);
                })
                .toList();
    }

    /** Une ligne par direction ; ses services sont comptés avec elle. */
    private List<LigneDirection> parDirection(LocalDate du, LocalDate au, SelectionVehicules.Selection selection, List<BonCarburant> duParc,
                                              List<DemandeVehicule> terminees, List<CoutsVehicules.Depense> depenses, Map<Long, Vehicule> parId) {
        Map<Long, Long> rangs = organigramme.directionsDeRapport();
        // Une clé absente de l'organigramme n'existe pas ; « sans affectation » se note 0, faute de clé vide dans un groupement.
        Function<Long, Long> rang = id -> id == null ? 0L : rangs.getOrDefault(id, id);
        Map<Long, List<BonCarburant>> lesBons = grouper(duParc, b -> rang.apply(selection.entite(b)));
        Map<Long, Long> missions = terminees.stream()
                .collect(Collectors.groupingBy(m -> rang.apply(m.getDirectionId()), Collectors.counting()));
        Map<Long, List<CoutsVehicules.Depense>> lesDepenses = depenses.stream().collect(Collectors.groupingBy(d -> rang.apply(
                d.bon() != null ? selection.entite(d.bon()) : selection.entiteDuVehicule(d.vehiculeId(), d.date()))));
        Map<Long, Set<Long>> lesVehicules = new HashMap<>();
        parId.values().stream().filter(v -> v.getStatut() != StatutVehicule.REFORME).filter(v -> selection.affectePendant(v.getId(), du, au))
                .forEach(v -> selection.entitesPendant(v.getId(), du, au)
                        .forEach(id -> lesVehicules.computeIfAbsent(rang.apply(id), x -> new TreeSet<>()).add(v.getId())));
        Set<Long> ids = new TreeSet<>(lesVehicules.keySet());
        ids.addAll(lesBons.keySet());
        ids.addAll(missions.keySet());
        ids.addAll(lesDepenses.keySet());
        Map<Long, String> libelles = ids.stream().collect(Collectors.toMap(Function.identity(), id -> id == 0 ? "Sans affectation" : noms.direction(id)));
        return ids.stream().sorted(Comparator.comparing((Long id) -> id == 0).thenComparing(libelles::get, String.CASE_INSENSITIVE_ORDER))
                .map(id -> new LigneDirection(id == 0 ? null : id, libelles.get(id), lesVehicules.getOrDefault(id, Set.of()).size(),
                        missions.getOrDefault(id, 0L).intValue(), conso(lesBons.getOrDefault(id, List.of())),
                        CoutsVehicules.somme(lesDepenses.getOrDefault(id, List.of()))))
                .toList();
    }

    /** Somme des avancées du compteur pendant la période ; une correction n'est pas un trajet. */
    private Map<Long, Integer> kilometres(LocalDate du, LocalDate au, SelectionVehicules.Selection selection) {
        Map<Long, Integer> parcourus = new HashMap<>();
        ReleveKilometrage precedent = null;
        for (ReleveKilometrage r : releves.findByDateLessThanEqualOrderByVehiculeIdAscDateAscIdAsc(au)) {
            if (precedent != null && precedent.getVehiculeId().equals(r.getVehiculeId()) && !r.getDate().isBefore(du)
                    && r.getOrigine() != OrigineReleve.CORRECTION && selection.roule(r.getVehiculeId(), r.getDate())) {
                parcourus.merge(r.getVehiculeId(), Math.max(0, r.getKilometrage() - precedent.getKilometrage()), Integer::sum);
            }
            precedent = r;
        }
        return parcourus;
    }

    /** {@code remises} vide (null) : le rapport ne retient que certains véhicules, et les bons reçus n'en visent aucun. */
    private List<LigneEntite> parEntite(List<BonCarburant> duParc, List<DotationCarburant> remises) {
        Map<Long, List<BonCarburant>> donnes = grouper(duParc.stream().filter(b -> b.getDirectionId() != null).toList(),
                BonCarburant::getDirectionId);
        Map<Long, List<DotationCarburant>> recus = remises == null ? Map.of() : remises.stream().filter(d -> d.getDirectionId() != null)
                .collect(Collectors.groupingBy(DotationCarburant::getDirectionId));
        Map<Long, Map<Integer, Long>> soldes = entites.soldes();
        Set<Long> ids = new TreeSet<>(donnes.keySet());
        ids.addAll(recus.keySet());
        List<LigneEntite> lignes = new ArrayList<>(ids.stream().map(id -> new LigneEntite(id, noms.direction(id),
                remises == null ? null : (Integer) nombre(recus.getOrDefault(id, List.of())),
                remises == null ? null : (Long) montant(recus.getOrDefault(id, List.of())),
                conso(donnes.getOrDefault(id, List.of())),
                remises == null ? null : (Long) soldes.getOrDefault(id, Map.of()).entrySet().stream().mapToLong(e -> e.getKey() * e.getValue()).sum()))
                .sorted(Comparator.comparing(LigneEntite::libelle, String.CASE_INSENSITIVE_ORDER)).toList());
        List<BonCarburant> directs = duParc.stream().filter(b -> b.getDirectionId() == null && !b.isAchatDirect() && !b.isDeReserve()).toList();
        if (!directs.isEmpty()) {
            lignes.add(new LigneEntite(null, "Remis par la logistique", 0, 0L, conso(directs), null));
        }
        // Payés sans bons : à part, pour que le total des bons remis reste juste.
        List<BonCarburant> payes = duParc.stream().filter(BonCarburant::isAchatDirect).toList();
        if (!payes.isEmpty()) {
            lignes.add(new LigneEntite(null, PAYE_DIRECTEMENT, 0, 0L, conso(payes), null));
        }
        List<BonCarburant> sorties = duParc.stream().filter(BonCarburant::isDeReserve).toList();
        if (!sorties.isEmpty()) {
            lignes.add(new LigneEntite(null, DE_LA_RESERVE, 0, 0L, conso(sorties), null));
        }
        return lignes;
    }

    /** Bons remis aux agents et aux membres du Conseil, par personne. */
    private List<LignePersonne> personnes(List<DotationCarburant> remises) {
        return remises.stream().filter(d -> d.getDirectionId() == null)
                .collect(Collectors.groupingBy(noms::beneficiaire)).entrySet().stream()
                .map(e -> new LignePersonne(e.getKey(), nombre(e.getValue()), montant(e.getValue())))
                .sorted(Comparator.comparing(LignePersonne::nom, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** Une ligne par mois de la période, même sans bon. */
    private static List<LigneMois> parMois(LocalDate du, LocalDate au, List<BonCarburant> duParc, List<BonCarburant> desGeneratrices) {
        List<LigneMois> lignes = new ArrayList<>();
        for (LocalDate m = du.withDayOfMonth(1); !m.isAfter(au); m = m.plusMonths(1)) {
            LocalDate mois = m;
            List<BonCarburant> v = duParc.stream().filter(b -> b.getDate().withDayOfMonth(1).equals(mois)).toList();
            List<BonCarburant> g = desGeneratrices.stream().filter(b -> b.getDate().withDayOfMonth(1).equals(mois)).toList();
            List<BonCarburant> tous = new ArrayList<>(v);
            tous.addAll(g);
            lignes.add(new LigneMois(m.toString().substring(0, 7), conso(v), conso(g), conso(tous)));
        }
        return lignes;
    }

    /** Au garage, échéance dépassée ou proche, puis véhicules dont personne n'a fixé le prochain entretien. */
    private List<LigneService> services(Collection<Vehicule> parc, List<EcheanceVehicules.Echeance> aVenir) {
        List<Vehicule> actifs = parc.stream().filter(v -> v.getStatut() != StatutVehicule.REFORME)
                .sorted(Comparator.comparing(Vehicule::getImmatriculation)).toList();
        Map<Long, Vehicule> parId = actifs.stream().collect(Collectors.toMap(Vehicule::getId, Function.identity()));
        List<LigneService> lignes = new ArrayList<>();
        Set<Long> suivis = new TreeSet<>();
        entretiens.findByStatutOrderByDateDebut(StatutEntretien.EN_COURS).stream().filter(e -> parId.containsKey(e.getVehiculeId())).forEach(e -> {
            Vehicule v = parId.get(e.getVehiculeId());
            suivis.add(v.getId());
            lignes.add(new LigneService(v.getId(), v.getLibelle(), e.getTravaux(), e.getDateDebut(), null, v.getKilometrage(),
                    EtatService.AU_GARAGE));
        });
        for (EcheanceVehicules.Echeance e : aVenir) {
            if (Set.of(EcheanceVehicules.Nature.DOCUMENT, EcheanceVehicules.Nature.RELEVE, EcheanceVehicules.Nature.INCIDENT).contains(e.nature())) {
                continue;
            }
            if (Set.of(EcheanceVehicules.Nature.ENTRETIEN, EcheanceVehicules.Nature.ENTRETIEN_PREVU,
                    EcheanceVehicules.Nature.VIDANGE_INITIALE).contains(e.nature())) {
                suivis.add(e.vehiculeId());
            }
            if (e.etat() != EcheanceVehicules.Etat.A_VENIR) {
                lignes.add(new LigneService(e.vehiculeId(), e.vehicule(), e.libelle(), e.date(), e.kilometrage(), e.kilometrageActuel(),
                        e.nature() == EcheanceVehicules.Nature.SIGNALEMENT ? EtatService.SIGNALE
                                : e.etat() == EcheanceVehicules.Etat.DEPASSEE ? EtatService.DEPASSE : EtatService.PROCHE));
            }
        }
        actifs.stream().filter(v -> !suivis.contains(v.getId())).forEach(v -> lignes.add(new LigneService(v.getId(), v.getLibelle(),
                "Prochain entretien à fixer", null, null, v.getKilometrage(), EtatService.JAMAIS_FIXE)));
        return lignes;
    }

    /** Papiers en vigueur de chaque véhicule, avec leur état. */
    private List<LignePapiers> papiers(Collection<Vehicule> parc, List<EcheanceVehicules.Echeance> aVenir) {
        Map<Long, EcheanceVehicules.Etat> etats = aVenir.stream().filter(e -> e.nature() == EcheanceVehicules.Nature.DOCUMENT)
                .collect(Collectors.toMap(EcheanceVehicules.Echeance::objetId, EcheanceVehicules.Echeance::etat));
        Map<Long, Map<TypeDocument, Papier>> enVigueur = new HashMap<>();
        documents.findAllById(etats.keySet()).forEach(d -> enVigueur.computeIfAbsent(d.getVehiculeId(), id -> new HashMap<>())
                .put(d.getType(), new Papier(d.getDateEcheance(), etats.get(d.getId()))));
        return parc.stream().filter(v -> v.getStatut() != StatutVehicule.REFORME)
                .sorted(Comparator.comparing(Vehicule::getImmatriculation)).map(v -> {
                    Map<TypeDocument, Papier> p = enVigueur.getOrDefault(v.getId(), Map.of());
                    return new LignePapiers(v.getId(), v.getLibelle(), p.get(TypeDocument.ASSURANCE), p.get(TypeDocument.VIGNETTE),
                            p.get(TypeDocument.IMMATRICULATION), p.get(TypeDocument.VITRES_TEINTEES));
                }).toList();
    }

    /** Demandes de réparation de la période, avec le coût payé. */
    private List<LigneReparation> reparations(LocalDate du, LocalDate au, SelectionVehicules.Selection selection, Map<Long, Vehicule> parId) {
        List<DemandeReparation> liste = reparations.findByDateBetweenOrderByDateDescIdDesc(du, au).stream()
                .filter(d -> selection.affecte(d.getVehiculeId(), d.getDate())).toList();
        Map<Long, BigDecimal> payes = new HashMap<>();
        entretiens.findAllById(liste.stream().map(DemandeReparation::getEntretienId).filter(Objects::nonNull).toList())
                .forEach(e -> payes.put(e.getId(), e.getCout()));
        return liste.stream().map(d -> new LigneReparation(d.getId(), d.getDate(), d.getVehiculeId(), parId.get(d.getVehiculeId()).getLibelle(),
                d.getProbleme(), noms.compte(d.getDemandeurId()), d.getStatut(), d.getGarage(), d.getDevis(), payes.get(d.getEntretienId()))).toList();
    }

    /** Pièces notées au suivi du véhicule et pièces servies par le Stock, de la plus récente à la plus ancienne. */
    private List<LignePiece> pieces(LocalDate du, LocalDate au, Map<Long, Vehicule> parId) {
        List<LignePiece> lignes = new ArrayList<>();
        remplacements.findByDateBetween(du, au).forEach(r -> lignes.add(new LignePiece(r.getDate(), r.getVehiculeId(),
                parId.get(r.getVehiculeId()).getLibelle(), r.getLibelle(), r.getQuantite(), r.getKilometrage(), r.getReference(),
                r.getFournisseur(), false, r.getCout())));
        for (PieceEntretien p : pieces.findByStatutAndTraiteeLeGreaterThanEqualAndTraiteeLeLessThan(PieceEntretien.SERVIE,
                debut(du), debut(au.plusDays(1)))) {
            Vehicule v = parId.get(entretiens.findById(p.getEntretienId()).orElseThrow().getVehiculeId());
            lignes.add(new LignePiece(p.getTraiteeLe().atZone(fuseau).toLocalDate(), v.getId(), v.getLibelle(),
                    articles.findById(p.getArticleId()).orElseThrow().getLibelle(), p.getQuantiteServie(), null, null, null, true, null));
        }
        return lignes.stream().sorted(Comparator.comparing(LignePiece::date).reversed().thenComparing(LignePiece::vehicule)).toList();
    }

    private Instant debut(LocalDate jour) {
        return jour.atStartOfDay(fuseau).toInstant();
    }

    private static Map<Long, List<BonCarburant>> grouper(List<BonCarburant> liste, Function<BonCarburant, Long> cle) {
        return liste.stream().collect(Collectors.groupingBy(cle));
    }

    /** Totaux d'une liste de bons, en comptant à part ceux qui n'ont pas de gallons. */
    private static Conso conso(Collection<BonCarburant> liste) {
        return new Conso(liste.size(),
                liste.stream().map(BonCarburant::getGallons).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add),
                liste.stream().map(BonCarburant::getMontant).reduce(BigDecimal.ZERO, BigDecimal::add),
                (int) liste.stream().filter(b -> b.getGallons() == null).count());
    }

    private static int nombre(List<DotationCarburant> liste) {
        return liste.stream().mapToInt(DotationCarburant::getNombreBons).sum();
    }

    private static long montant(List<DotationCarburant> liste) {
        return liste.stream().mapToLong(d -> CarburantService.montant(d.getCoupures())).sum();
    }
}
