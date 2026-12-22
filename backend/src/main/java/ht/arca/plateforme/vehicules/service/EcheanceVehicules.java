package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.RegistreVehicules;
import ht.arca.plateforme.vehicules.depot.ReleveKilometrageDepot;
import ht.arca.plateforme.vehicules.depot.RemplacementPieceDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.ParametresVehicules;
import ht.arca.plateforme.vehicules.domaine.PositionPneu;
import ht.arca.plateforme.vehicules.domaine.ReleveKilometrage;
import ht.arca.plateforme.vehicules.domaine.RemplacementPiece;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.TypeEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeRemplacement;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Échéances du parc (VEH-06, VEH-07, D-45, D-48, D-49) : prochain entretien fixé par le garage, batteries
 * et pneus, assurance et documents, compteur non relevé depuis un mois. Un élément plus récent du même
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
    private final RegistreVehicules registre;
    private final ParcService parc;
    private final DroitsService droits;
    private final NotificationService notifications;

    public EcheanceVehicules(VehiculeDepot vehicules, EntretienVehiculeDepot entretiens, RemplacementPieceDepot remplacements,
                             DocumentVehiculeDepot documents, ReleveKilometrageDepot releves,
                             AffectationVehiculeDepot affectations, AgentDepot agents, RegistreVehicules registre,
                             ParcService parc, DroitsService droits, NotificationService notifications) {
        this.vehicules = vehicules;
        this.entretiens = entretiens;
        this.remplacements = remplacements;
        this.documents = documents;
        this.releves = releves;
        this.affectations = affectations;
        this.agents = agents;
        this.registre = registre;
        this.parc = parc;
        this.droits = droits;
        this.notifications = notifications;
    }

    public enum Nature { ENTRETIEN_PREVU, ENTRETIEN, REMPLACEMENT, DOCUMENT, RELEVE }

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

    /** Chaque matin à 7 h : une notification par échéance proche, puis une autre si elle est dépassée. */
    @Scheduled(cron = "${arca.vehicules.alerte-planification:0 0 7 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public void alerter() {
        LocalDate jour = droits.aujourdhui();
        Set<Long> gestionnaires = parc.gestionnaires();
        for (Echeance e : calculer()) {
            if (e.etat() == Etat.A_VENIR) {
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

    private static String quand(Echeance e) {
        if (e.nature() == Nature.RELEVE) {
            return "Compteur relevé pour la dernière fois il y a plus d'un mois.";
        }
        String km = e.kilometrage() == null ? "" : "à " + e.kilometrage() + " km (compteur : " + e.kilometrageActuel() + " km)";
        String date = e.date() == null ? "" : "le " + Saisies.dateFr(e.date());
        return "Prévu " + date + (km.isEmpty() || date.isEmpty() ? "" : " ou ") + km + ".";
    }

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

    private List<Echeance> calculer(Vehicule v, ParametresVehicules p, LocalDate jour) {
        if (v.getStatut() == StatutVehicule.REFORME) {
            return List.of();
        }
        List<Echeance> liste = new ArrayList<>();
        List<EntretienVehicule> tous = entretiens.findByVehiculeIdOrderByDateDebutDescIdDesc(v.getId());
        tous.stream().filter(e -> e.getStatut() == StatutEntretien.PLANIFIE)
                .forEach(e -> liste.add(echeance(Nature.ENTRETIEN_PREVU, e.getId(), v, libelle(e.getType()) + " au garage",
                        e.getDateDebut(), null, p.getRappelJours(), 0, jour)));
        // Le dernier entretien courant fait foi, même si le garage n'a pas fixé le suivant.
        tous.stream().filter(e -> e.getStatut() == StatutEntretien.TERMINE)
                .filter(e -> e.getType() == TypeEntretien.VIDANGE || e.getType() == TypeEntretien.REVISION
                        || e.getProchainKilometrage() != null || e.getProchaineDate() != null)
                .max(Comparator.comparing(EntretienVehicule::getDateFin).thenComparing(EntretienVehicule::getId))
                .filter(e -> e.getProchainKilometrage() != null || e.getProchaineDate() != null)
                .ifPresent(e -> liste.add(echeance(Nature.ENTRETIEN, e.getId(), v, "Prochain entretien",
                        e.getProchaineDate(), e.getProchainKilometrage(), p.getRappelJours(), p.getRappelKm(), jour)));
        premiers(remplacements.findByVehiculeIdOrderByDateDescIdDesc(v.getId()), r -> r.getType() + "/" + r.getPosition())
                .filter(r -> r.getProchainKilometrage() != null || r.getProchaineDate() != null)
                .forEach(r -> liste.add(echeance(Nature.REMPLACEMENT, r.getId(), v, libelle(r),
                        r.getProchaineDate(), r.getProchainKilometrage(), p.getRappelJours(), p.getRappelKm(), jour)));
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

    /** Le premier élément de chaque genre : les listes vont du plus récent au plus ancien. */
    private static <T> java.util.stream.Stream<T> premiers(List<T> liste, Function<T, String> genre) {
        Set<String> vus = new HashSet<>();
        return liste.stream().filter(x -> vus.add(genre.apply(x)));
    }

    private static Echeance echeance(Nature nature, Long objetId, Vehicule v, String libelle, LocalDate date, Integer km,
                                     int rappelJours, int rappelKm, LocalDate jour) {
        boolean depassee = (date != null && date.isBefore(jour)) || (km != null && v.getKilometrage() >= km);
        boolean proche = (date != null && !date.isAfter(jour.plusDays(rappelJours)))
                || (km != null && v.getKilometrage() >= km - rappelKm);
        return new Echeance(nature, objetId, v.getId(), v.getLibelle(), libelle, date, km, v.getKilometrage(),
                depassee ? Etat.DEPASSEE : proche ? Etat.PROCHE : Etat.A_VENIR);
    }

    private static String libelle(TypeEntretien t) {
        return switch (t) {
            case VIDANGE -> "Vidange";
            case REVISION -> "Révision";
            case REPARATION -> "Réparation";
            case AUTRE -> "Entretien";
        };
    }

    private static String libelle(RemplacementPiece r) {
        return r.getType() == TypeRemplacement.BATTERIE ? "Batterie à remplacer" : "Pneu " + libelle(r.getPosition()) + " à remplacer";
    }

    private static String libelle(PositionPneu p) {
        return switch (p) {
            case AVANT_GAUCHE -> "avant gauche";
            case AVANT_DROIT -> "avant droit";
            case ARRIERE_GAUCHE -> "arrière gauche";
            case ARRIERE_DROIT -> "arrière droit";
            case SECOURS -> "de secours";
        };
    }

    private static String libelle(DocumentVehicule d) {
        return switch (d.getType()) {
            case ASSURANCE -> "Assurance à renouveler";
            case IMMATRICULATION -> "Immatriculation à renouveler";
            case INSPECTION -> "Inspection à refaire";
            case AUTRE -> "Document à renouveler" + (d.getOrganisme() == null ? "" : " (" + d.getOrganisme() + ")");
        };
    }
}
