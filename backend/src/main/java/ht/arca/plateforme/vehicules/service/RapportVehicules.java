package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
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
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.OrigineReleve;
import ht.arca.plateforme.vehicules.domaine.PieceEntretien;
import ht.arca.plateforme.vehicules.domaine.ReleveKilometrage;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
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
    private final RemplacementPieceDepot remplacements;
    private final DocumentVehiculeDepot documents;
    private final ReleveKilometrageDepot releves;
    private final BonCarburantDepot bons;
    private final DotationCarburantDepot dotations;
    private final PieceEntretienDepot pieces;
    private final ArticleDepot articles;
    private final EcheanceVehicules echeances;
    private final ConsommationVehicules consommation;
    private final CarburantService carburant;
    private final BonsEntiteService entites;
    private final ParcService parc;
    private final NomsVehicules noms;
    private final ZoneId fuseau;

    public RapportVehicules(VehiculeDepot vehicules, AffectationVehiculeDepot affectations, DemandeVehiculeDepot demandes,
                            EntretienVehiculeDepot entretiens, RemplacementPieceDepot remplacements,
                            DocumentVehiculeDepot documents, ReleveKilometrageDepot releves, BonCarburantDepot bons, DotationCarburantDepot dotations,
                            PieceEntretienDepot pieces, ArticleDepot articles, EcheanceVehicules echeances, ConsommationVehicules consommation,
                            CarburantService carburant, BonsEntiteService entites, ParcService parc, NomsVehicules noms,
                            @Value("${arca.fuseau-affichage}") String fuseau) {
        this.vehicules = vehicules;
        this.affectations = affectations;
        this.demandes = demandes;
        this.entretiens = entretiens;
        this.remplacements = remplacements;
        this.documents = documents;
        this.releves = releves;
        this.bons = bons;
        this.dotations = dotations;
        this.pieces = pieces;
        this.articles = articles;
        this.echeances = echeances;
        this.consommation = consommation;
        this.carburant = carburant;
        this.entites = entites;
        this.parc = parc;
        this.noms = noms;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** {@code sansGallons} : bons qui ne portent pas leurs gallons, donc absents du total en gallons. */
    public record Conso(int bons, BigDecimal gallons, BigDecimal montant, int sansGallons) {
    }

    /**
     * {@code entretien} : entretiens terminés et pièces changées. {@code kmParGallon} : vide si un bon n'a pas ses gallons.
     * {@code consommation} : derniers pleins comparés à l'habitude, vide s'il y en a trop peu.
     */
    public record LigneVehicule(Long id, String libelle, String affectation, int missions, int kilometres, Conso carburant,
                                BigDecimal entretien, BigDecimal kmParGallon, ConsommationVehicules.Bilan consommation) {
    }

    /** {@code directionId} vide : bons remis par la logistique elle-même. {@code reste} : aujourd'hui, en gourdes. */
    public record LigneEntite(Long directionId, String libelle, int bonsRecus, long montantRecu, Conso donnes, Long reste) {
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

    public record Rapport(LocalDate du, LocalDate au, Conso vehicules, Conso generatrices, Conso total,
                          List<LigneVehicule> parVehicule, List<LigneEntite> parEntite, List<LignePersonne> personnes,
                          List<LigneGeneratrice> parGeneratrice, List<LigneMois> parMois, List<LigneService> services,
                          List<LignePiece> pieces, List<LignePapiers> papiers, List<DetailBon> bons) {
    }

    @Transactional(readOnly = true)
    public Rapport rapport(LocalDate du, LocalDate au) {
        parc.exigerConsultation();
        if (du.isAfter(au)) {
            throw new ErreurMetier("DATES_INVALIDES", "La date de fin précède la date de début.");
        }
        if (du.plusYears(ANNEES_MAX).isBefore(au)) {
            throw new ErreurMetier("PERIODE_TROP_LONGUE", "Choisissez une période de " + ANNEES_MAX + " ans au plus.");
        }
        List<BonCarburant> valables = bons.entre(du, au, null, null).stream().filter(b -> !b.isAnnule()).toList();
        List<BonCarburant> duParc = valables.stream().filter(b -> b.getVehiculeId() != null).toList();
        List<BonCarburant> desGeneratrices = valables.stream().filter(b -> b.getBienId() != null).toList();
        Map<Long, Vehicule> parId = vehicules.findAll().stream().collect(Collectors.toMap(Vehicule::getId, Function.identity()));
        Map<Long, String> generatrices = carburant.biensDes(valables).values().stream()
                .collect(Collectors.toMap(Bien::getId, g -> g.getNumeroInventaire() + " · " + g.getLibelle()));
        List<DotationCarburant> remises = dotations.findByDateRemiseBetween(du, au);
        List<EcheanceVehicules.Echeance> aVenir = echeances.toutes();
        return new Rapport(du, au, conso(duParc), conso(desGeneratrices), conso(valables),
                parVehicule(du, au, duParc, parId), parEntite(duParc, remises), personnes(remises),
                grouper(desGeneratrices, BonCarburant::getBienId).entrySet().stream()
                        .map(e -> new LigneGeneratrice(e.getKey(), generatrices.getOrDefault(e.getKey(), "Génératrice"), conso(e.getValue())))
                        .sorted(Comparator.comparing(LigneGeneratrice::libelle)).toList(),
                parMois(du, au, duParc, desGeneratrices), services(parId.values(), aVenir), pieces(du, au, parId),
                papiers(parId.values(), aVenir),
                valables.stream().map(b -> new DetailBon(b.getNumero(), b.getDate(),
                        b.getVehiculeId() != null ? parId.get(b.getVehiculeId()).getLibelle()
                                : generatrices.getOrDefault(b.getBienId(), "Génératrice"),
                        noms.direction(b.getDirectionId()), b.getCarburant(), b.getGallons(), b.getMontant(), b.getKilometrage(),
                        b.getStation(), b.getRetirePar())).toList());
    }

    /** Le même rapport, en fichier Excel. */
    @Transactional(readOnly = true)
    public byte[] classeur(LocalDate du, LocalDate au) {
        return ClasseurRapport.de(rapport(du, au));
    }

    private List<LigneVehicule> parVehicule(LocalDate du, LocalDate au, List<BonCarburant> duParc, Map<Long, Vehicule> parId) {
        Map<Long, List<BonCarburant>> parVehicule = grouper(duParc, BonCarburant::getVehiculeId);
        Map<Long, Long> missions = demandes.findByStatutAndRetourEffectifGreaterThanEqualAndRetourEffectifLessThan(
                        StatutDemandeVehicule.CLOTUREE, debut(du), debut(au.plusDays(1)))
                .stream().collect(Collectors.groupingBy(DemandeVehicule::getVehiculeId, Collectors.counting()));
        Map<Long, Integer> kilometres = kilometres(du, au);
        Map<Long, BigDecimal> couts = new HashMap<>();
        entretiens.findByDateFinBetween(du, au).stream().filter(e -> e.getCout() != null)
                .forEach(e -> couts.merge(e.getVehiculeId(), e.getCout(), BigDecimal::add));
        remplacements.findByDateBetween(du, au).stream().filter(r -> r.getCout() != null)
                .forEach(r -> couts.merge(r.getVehiculeId(), r.getCout(), BigDecimal::add));
        Map<Long, AffectationVehicule> affectes = affectations.findByDateFinIsNull().stream()
                .collect(Collectors.toMap(AffectationVehicule::getVehiculeId, Function.identity()));
        // Un véhicule réformé reste dans le rapport des périodes où il a servi.
        return parId.values().stream()
                .filter(v -> v.getStatut() != StatutVehicule.REFORME || parVehicule.containsKey(v.getId()) || missions.containsKey(v.getId())
                        || couts.containsKey(v.getId()) || kilometres.getOrDefault(v.getId(), 0) > 0)
                .sorted(Comparator.comparing(Vehicule::getImmatriculation))
                .map(v -> {
                    Conso c = conso(parVehicule.getOrDefault(v.getId(), List.of()));
                    int km = kilometres.getOrDefault(v.getId(), 0);
                    return new LigneVehicule(v.getId(), v.getLibelle(),
                            affectes.containsKey(v.getId()) ? noms.affectataire(affectes.get(v.getId())) : null,
                            missions.getOrDefault(v.getId(), 0L).intValue(), km, c, couts.getOrDefault(v.getId(), BigDecimal.ZERO),
                            km == 0 || c.sansGallons() > 0 || c.gallons().signum() == 0 ? null
                                    : ConsommationVehicules.arrondi(km / c.gallons().doubleValue()),
                            consommation.bilan(v.getId()).orElse(null));
                })
                .toList();
    }

    /** Somme des avancées du compteur pendant la période ; une correction n'est pas un trajet. */
    private Map<Long, Integer> kilometres(LocalDate du, LocalDate au) {
        Map<Long, Integer> parcourus = new HashMap<>();
        ReleveKilometrage precedent = null;
        for (ReleveKilometrage r : releves.findByDateLessThanEqualOrderByVehiculeIdAscDateAscIdAsc(au)) {
            if (precedent != null && precedent.getVehiculeId().equals(r.getVehiculeId()) && !r.getDate().isBefore(du)
                    && r.getOrigine() != OrigineReleve.CORRECTION) {
                parcourus.merge(r.getVehiculeId(), Math.max(0, r.getKilometrage() - precedent.getKilometrage()), Integer::sum);
            }
            precedent = r;
        }
        return parcourus;
    }

    private List<LigneEntite> parEntite(List<BonCarburant> duParc, List<DotationCarburant> remises) {
        Map<Long, List<BonCarburant>> donnes = grouper(duParc.stream().filter(b -> b.getDirectionId() != null).toList(),
                BonCarburant::getDirectionId);
        Map<Long, List<DotationCarburant>> recus = remises.stream().filter(d -> d.getDirectionId() != null)
                .collect(Collectors.groupingBy(DotationCarburant::getDirectionId));
        Map<Long, Map<Integer, Long>> soldes = entites.soldes();
        Set<Long> ids = new TreeSet<>(donnes.keySet());
        ids.addAll(recus.keySet());
        List<LigneEntite> lignes = new ArrayList<>(ids.stream().map(id -> new LigneEntite(id, noms.direction(id),
                nombre(recus.getOrDefault(id, List.of())), montant(recus.getOrDefault(id, List.of())),
                conso(donnes.getOrDefault(id, List.of())),
                soldes.getOrDefault(id, Map.of()).entrySet().stream().mapToLong(e -> e.getKey() * e.getValue()).sum()))
                .sorted(Comparator.comparing(LigneEntite::libelle, String.CASE_INSENSITIVE_ORDER)).toList());
        List<BonCarburant> directs = duParc.stream().filter(b -> b.getDirectionId() == null).toList();
        if (!directs.isEmpty()) {
            lignes.add(new LigneEntite(null, "Remis par la logistique", 0, 0, conso(directs), null));
        }
        return lignes;
    }

    private List<LignePersonne> personnes(List<DotationCarburant> remises) {
        return remises.stream().filter(d -> d.getDirectionId() == null)
                .collect(Collectors.groupingBy(noms::beneficiaire)).entrySet().stream()
                .map(e -> new LignePersonne(e.getKey(), nombre(e.getValue()), montant(e.getValue())))
                .sorted(Comparator.comparing(LignePersonne::nom, String.CASE_INSENSITIVE_ORDER)).toList();
    }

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
