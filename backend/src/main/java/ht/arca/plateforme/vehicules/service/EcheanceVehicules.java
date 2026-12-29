package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.IncidentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.RegistreVehicules;
import ht.arca.plateforme.vehicules.depot.ReleveKilometrageDepot;
import ht.arca.plateforme.vehicules.depot.RemplacementPieceDepot;
import ht.arca.plateforme.vehicules.depot.SignalementVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.AssuranceIncident;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.OperationEntretien;
import ht.arca.plateforme.vehicules.domaine.ParametresVehicules;
import ht.arca.plateforme.vehicules.domaine.PositionPneu;
import ht.arca.plateforme.vehicules.domaine.ReleveKilometrage;
import ht.arca.plateforme.vehicules.domaine.RemplacementPiece;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.TypeEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeIncident;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Échéances du parc (VEH-06, VEH-07, D-45, D-48, D-49) : prochain entretien fixé par le garage, pièces à
 * changer, assurance et documents, compteur non relevé depuis un mois. Un élément plus récent du même
 * genre remplace l'ancien. Chaque matin, les échéances proches ou dépassées sont signalées une fois.
 */
@Service
public class EcheanceVehicules {

    /** D-48 : le compteur se relève au moins une fois par mois. */
    static final int RELEVE_JOURS = 31;

    private final VehiculeDepot vehicules;
    private final EntretienVehiculeDepot entretiens;
    private final RemplacementPieceDepot remplacements;
    private final DocumentVehiculeDepot documents;
    private final ReleveKilometrageDepot releves;
    private final AffectationVehiculeDepot affectations;
    private final AgentDepot agents;
    private final SignalementVehiculeDepot signalements;
    private final IncidentVehiculeDepot incidents;
    private final IntervallesEntretien intervalles;
    private final RegistreVehicules registre;
    private final ParcService parc;
    private final DroitsService droits;
    private final NotificationService notifications;

    public EcheanceVehicules(VehiculeDepot vehicules, EntretienVehiculeDepot entretiens, RemplacementPieceDepot remplacements,
                             DocumentVehiculeDepot documents, ReleveKilometrageDepot releves,
                             AffectationVehiculeDepot affectations, AgentDepot agents,
                             SignalementVehiculeDepot signalements, IncidentVehiculeDepot incidents, IntervallesEntretien intervalles, RegistreVehicules registre,
                             ParcService parc, DroitsService droits, NotificationService notifications) {
        this.vehicules = vehicules;
        this.entretiens = entretiens;
        this.remplacements = remplacements;
        this.documents = documents;
        this.releves = releves;
        this.affectations = affectations;
        this.agents = agents;
        this.signalements = signalements;
        this.incidents = incidents;
        this.intervalles = intervalles;
        this.registre = registre;
        this.parc = parc;
        this.droits = droits;
        this.notifications = notifications;
    }

    /**
     * {@code SIGNALEMENT} : problème signalé et pas encore traité. {@code INCIDENT} : accident à déclarer à l'assurance,
     * ou panne sans réparation. {@code VIDANGE_INITIALE}, {@code FREINS}, {@code PNEUS} et
     * {@code BATTERIE} : jamais faits dans SIGA, donc comptés depuis l'entrée au parc ; leur objet est le véhicule.
     */
    public enum Nature {
        SIGNALEMENT, INCIDENT, ENTRETIEN_PREVU, ENTRETIEN, VIDANGE_INITIALE, FREINS, PNEUS, BATTERIE, REMPLACEMENT, DOCUMENT, RELEVE
    }

    public enum Etat { DEPASSEE, PROCHE, A_VENIR }

    public record Echeance(Nature nature, Long objetId, Long vehiculeId, String vehicule, String libelle, LocalDate date,
                           Integer kilometrage, int kilometrageActuel, Etat etat) {
    }

    /** Toutes les échéances du parc, les plus urgentes d'abord. */
    @Transactional(readOnly = true)
    public List<Echeance> toutes() {
        parc.exigerConsultation();
        return calculer();
    }

    @Transactional(readOnly = true)
    public List<Echeance> duVehicule(Vehicule v) {
        return trier(calculer(v, parc.parametres(), droits.aujourdhui()));
    }

    /** Chaque matin à 9 h : une notification par échéance proche, puis une autre si elle est dépassée. */
    @Scheduled(cron = "${arca.vehicules.alerte-planification:0 0 9 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public void alerter() {
        LocalDate jour = droits.aujourdhui();
        Set<Long> gestionnaires = parc.gestionnaires();
        for (Echeance e : calculer()) {
            // Un signalement ou un incident a prévenu la logistique au moment où il a été déclaré.
            if (e.etat() == Etat.A_VENIR || e.nature() == Nature.SIGNALEMENT || e.nature() == Nature.INCIDENT) {
                continue;
            }
            String repere = e.nature() == Nature.RELEVE ? jour.toString().substring(0, 7)
                    : e.date() + "/" + e.kilometrage() + "/" + e.etat();
            Set<Long> comptes = new LinkedHashSet<>(gestionnaires);
            Long agent = e.nature() == Nature.RELEVE ? compteAffectataire(e.vehiculeId()) : null;
            if ((comptes.isEmpty() && agent == null) || !registre.noterAlerte(e.nature().name(), e.objetId(), repere)) {
                continue;
            }
            String titre = e.libelle() + (e.etat() == Etat.DEPASSEE && e.nature() != Nature.RELEVE ? " : échéance dépassée" : "");
            notifications.notifierTous(comptes, Module.VEHICULES, "ECHEANCE_VEHICULE", titre,
                    e.vehicule() + ". " + quand(e), "/vehicules/parc/" + e.vehiculeId());
            if (agent != null && !comptes.contains(agent)) {
                notifications.notifier(agent, Module.VEHICULES, "RELEVE_A_FAIRE", "Relevez le compteur de votre véhicule",
                        e.vehicule() + ". " + quand(e), "/vehicules/mes-missions");
            }
        }
    }

    private Long compteAffectataire(Long vehiculeId) {
        return affectations.findByVehiculeIdAndDateFinIsNull(vehiculeId).map(a -> a.getAgentId())
                .flatMap(agents::findById).map(Agent::getUtilisateurId).orElse(null);
    }

    /** Date ou kilométrage prévu, en une phrase pour la notification. */
    private static String quand(Echeance e) {
        if (e.nature() == Nature.RELEVE) {
            return "Compteur relevé pour la dernière fois il y a plus d'un mois.";
        }
        String km = e.kilometrage() == null ? "" : "à " + e.kilometrage() + " km (compteur : " + e.kilometrageActuel() + " km)";
        String date = e.date() == null ? "" : "le " + Saisies.dateFr(e.date());
        return "Prévu " + date + (km.isEmpty() || date.isEmpty() ? "" : " ou ") + km + ".";
    }

    /** Échéances de tous les véhicules qui ne sont pas réformés. */
    private List<Echeance> calculer() {
        ParametresVehicules p = parc.parametres();
        LocalDate jour = droits.aujourdhui();
        return trier(vehicules.findByStatutNotOrderByImmatriculation(StatutVehicule.REFORME).stream()
                .flatMap(v -> calculer(v, p, jour).stream()).toList());
    }

    private static List<Echeance> trier(List<Echeance> liste) {
        return liste.stream().sorted(Comparator.comparing(Echeance::etat)
                .thenComparing(Echeance::date, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Echeance::vehicule)).toList();
    }

    /** Échéances d'un véhicule : entretiens, pièces, papiers, signalements, incidents et compteur. */
    private List<Echeance> calculer(Vehicule v, ParametresVehicules p, LocalDate jour) {
        if (v.getStatut() == StatutVehicule.REFORME) {
            return List.of();
        }
        List<Echeance> liste = new ArrayList<>();
        List<EntretienVehicule> tous = entretiens.findByVehiculeIdOrderByDateDebutDescIdDesc(v.getId());
        tous.stream().filter(e -> e.getStatut() == StatutEntretien.PLANIFIE)
                .forEach(e -> liste.add(echeance(Nature.ENTRETIEN_PREVU, e.getId(), v, libelle(e.getType()) + " au garage",
                        e.getDateDebut(), null, p.getRappelJours(), 0, jour)));
        signalements.findByVehiculeIdAndTraiteLeIsNullOrderByDateAscIdAsc(v.getId()).forEach(x -> liste.add(new Echeance(
                Nature.SIGNALEMENT, x.getId(), v.getId(), v.getLibelle(), x.getType().getLibelle() + " : " + x.getDescription(),
                x.getDate(), null, v.getKilometrage(), Etat.DEPASSEE)));
        incidents.findByVehiculeIdAndClosLeIsNullOrderByDateAscIdAsc(v.getId()).forEach(i -> {
            boolean panne = i.getType() == TypeIncident.PANNE;
            if (panne ? i.getEntretienId() == null : i.getAssurance() == AssuranceIncident.A_DECLARER) {
                liste.add(new Echeance(Nature.INCIDENT, i.getId(), v.getId(), v.getLibelle(), panne
                        ? "Panne à réparer : " + i.getCirconstances() : "Accident à déclarer à l'assurance",
                        i.getDate(), null, v.getKilometrage(), Etat.DEPASSEE));
            }
        });

        // Fréquences réglées (Orelus, 23 déc. 2026) ; ce que le garage a fixé passe avant (D-45).
        Map<OperationEntretien, IntervallesEntretien.Intervalle> frequences = intervalles.applicables(v.getId());
        Depart entree = releves.findFirstByVehiculeIdOrderByDateAscIdAsc(v.getId())
                .map(r -> new Depart(r.getDate(), r.getKilometrage())).orElse(new Depart(null, null));
        List<EntretienVehicule> faits = tous.stream().filter(e -> e.getStatut() == StatutEntretien.TERMINE)
                .sorted(Comparator.comparing(EntretienVehicule::getDateFin).thenComparing(EntretienVehicule::getId).reversed()).toList();
        EntretienVehicule courant = faits.stream().filter(EcheanceVehicules::courant).findFirst().orElse(null);
        EntretienVehicule dernier = faits.stream()
                .filter(e -> courant(e) || e.getProchainKilometrage() != null || e.getProchaineDate() != null).findFirst().orElse(null);
        Depart vidange = v.getCarburant() == Carburant.ELECTRIQUE ? new Depart(null, null) : courant == null ? entree
                : new Depart(courant.getDateFin(), courant.getKilometrage());
        ajouter(liste, dernier == null ? Nature.VIDANGE_INITIALE : Nature.ENTRETIEN, dernier == null ? v.getId() : dernier.getId(), v,
                dernier == null ? "Vidange" : "Prochain entretien", dernier == null ? null : dernier.getProchaineDate(),
                dernier == null ? null : dernier.getProchainKilometrage(), vidange, frequences.get(OperationEntretien.VIDANGE), p, jour);

        List<RemplacementPiece> changees = remplacements.findByVehiculeIdOrderByDateDescIdDesc(v.getId());
        premiers(changees, r -> r.getLibelle().toLowerCase(Locale.ROOT)).forEach(r -> ajouter(liste, Nature.REMPLACEMENT, r.getId(), v,
                r.getLibelle() + " : à remplacer", r.getProchaineDate(), r.getProchainKilometrage(),
                new Depart(r.getDate(), r.getKilometrage()), operation(r) == null ? null : frequences.get(operation(r)), p, jour));
        Set<OperationEntretien> connues = changees.stream().map(EcheanceVehicules::operation).collect(java.util.stream.Collectors.toSet());
        for (OperationEntretien o : List.of(OperationEntretien.FREINS, OperationEntretien.PNEUS, OperationEntretien.BATTERIE)) {
            if (!connues.contains(o)) {
                ajouter(liste, Nature.valueOf(o.name()), v.getId(), v, switch (o) {
                    case FREINS -> "Freins à contrôler";
                    case PNEUS -> "Pneus à contrôler";
                    default -> "Batterie à contrôler";
                }, null, null, entree, frequences.get(o), p, jour);
            }
        }
        premiers(documents.findByVehiculeIdOrderByDateEcheanceDescIdDesc(v.getId()), d -> d.getType() == TypeDocument.AUTRE
                ? "AUTRE/" + String.valueOf(d.getOrganisme()).toLowerCase(Locale.ROOT) : d.getType().name())
                .forEach(d -> liste.add(echeance(Nature.DOCUMENT, d.getId(), v, libelle(d), d.getDateEcheance(), null,
                        p.getEcheanceJours(), 0, jour)));
        LocalDate releve = releves.findFirstByVehiculeIdOrderByDateDescIdDesc(v.getId()).map(ReleveKilometrage::getDate).orElse(null);
        if (releve != null && releve.plusDays(RELEVE_JOURS).isBefore(jour)) {
            liste.add(new Echeance(Nature.RELEVE, v.getId(), v.getId(), v.getLibelle(), "Compteur à relever",
                    releve.plusDays(RELEVE_JOURS), null, v.getKilometrage(), Etat.DEPASSEE));
        }
        return liste;
    }

    /** D'où part le compte : dernière opération, ou entrée au parc. */
    private record Depart(LocalDate date, Integer kilometrage) {
    }

    private static boolean courant(EntretienVehicule e) {
        return e.getType() == TypeEntretien.VIDANGE || e.getType() == TypeEntretien.REVISION;
    }

    /** Opération suivie dont relève une pièce changée ; vide pour les autres pièces et la roue de secours. */
    private static OperationEntretien operation(RemplacementPiece r) {
        return switch (r.getType()) {
            case FREINS -> OperationEntretien.FREINS;
            case PNEU -> r.getPosition() == PositionPneu.SECOURS ? null : OperationEntretien.PNEUS;
            case BATTERIE -> OperationEntretien.BATTERIE;
            default -> null;
        };
    }

    /** Date et kilométrage fixés, complétés par la fréquence réglée : la première échéance atteinte compte. */
    private static void ajouter(List<Echeance> liste, Nature nature, Long objetId, Vehicule v, String libelle, LocalDate date, Integer km,
                                Depart depart, IntervallesEntretien.Intervalle frequence, ParametresVehicules p, LocalDate jour) {
        LocalDate d = date != null || depart.date() == null || frequence == null || frequence.mois() == null ? date
                : depart.date().plusMonths(frequence.mois());
        Integer k = km != null || depart.kilometrage() == null || frequence == null || frequence.kilometres() == null ? km
                : Integer.valueOf(depart.kilometrage() + frequence.kilometres());
        if (d != null || k != null) {
            liste.add(echeance(nature, objetId, v, libelle, d, k, p.getRappelJours(), p.getRappelKm(), jour));
        }
    }

    /** Le premier élément de chaque genre : les listes vont du plus récent au plus ancien. */
    private static <T> java.util.stream.Stream<T> premiers(List<T> liste, Function<T, String> genre) {
        Set<String> vus = new HashSet<>();
        return liste.stream().filter(x -> vus.add(genre.apply(x)));
    }

    /** Crée l'échéance : dépassée ou proche dès que la date ou le kilométrage l'est. */
    private static Echeance echeance(Nature nature, Long objetId, Vehicule v, String libelle, LocalDate date, Integer km,
                                     int rappelJours, int rappelKm, LocalDate jour) {
        boolean depassee = (date != null && date.isBefore(jour)) || (km != null && v.getKilometrage() >= km);
        boolean proche = (date != null && !date.isAfter(jour.plusDays(rappelJours)))
                || (km != null && v.getKilometrage() >= km - rappelKm);
        return new Echeance(nature, objetId, v.getId(), v.getLibelle(), libelle, date, km, v.getKilometrage(),
                depassee ? Etat.DEPASSEE : proche ? Etat.PROCHE : Etat.A_VENIR);
    }

    /** Nom du type d'entretien, en clair. */
    static String libelle(TypeEntretien t) {
        return switch (t) {
            case VIDANGE -> "Vidange";
            case REVISION -> "Révision";
            case REPARATION -> "Réparation";
            case AUTRE -> "Entretien";
        };
    }

    /** Rappel qui convient au type de papier. */
    private static String libelle(DocumentVehicule d) {
        return switch (d.getType()) {
            case ASSURANCE -> "Assurance à renouveler";
            case VIGNETTE -> "Vignette à renouveler";
            case IMMATRICULATION -> "Plaque d'immatriculation à renouveler";
            case VITRES_TEINTEES -> "Autorisation de vitres teintées à renouveler";
            case INSPECTION -> "Inspection à refaire";
            case AUTRE -> "Document à renouveler" + (d.getOrganisme() == null ? "" : " (" + d.getOrganisme() + ")");
        };
    }
}
