package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.ReleveKilometrageDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.EtatReception;
import ht.arca.plateforme.vehicules.domaine.ModeAcquisition;
import ht.arca.plateforme.vehicules.domaine.OrigineReleve;
import ht.arca.plateforme.vehicules.domaine.ReleveKilometrage;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeAffectataire;
import ht.arca.plateforme.vehicules.domaine.TypeVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Véhicules du parc (VEH-01), affectations durables (VEH-02) et relevés du compteur (VEH-08, D-48). */
@Service
public class VehiculeService {

    static final int KM_MAX = 2_000_000;

    private final VehiculeDepot depot;
    private final AffectationVehiculeDepot affectations;
    private final ReleveKilometrageDepot releves;
    private final DemandeVehiculeDepot demandes;
    private final EntretienVehiculeDepot entretiens;
    private final ParcService parc;
    private final AgentDepot agents;
    private final DirectionDepot directions;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;

    public VehiculeService(VehiculeDepot depot, AffectationVehiculeDepot affectations, ReleveKilometrageDepot releves,
                           DemandeVehiculeDepot demandes, EntretienVehiculeDepot entretiens, ParcService parc,
                           AgentDepot agents, DirectionDepot directions, DroitsService droits,
                           NotificationService notifications, JournalAudit audit) {
        this.depot = depot;
        this.affectations = affectations;
        this.releves = releves;
        this.demandes = demandes;
        this.entretiens = entretiens;
        this.parc = parc;
        this.agents = agents;
        this.directions = directions;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
    }

    public record SaisieVehicule(String immatriculation, TypeVehicule type, String marque, String modele, Integer annee,
                                 String couleur, String numeroChassis, String numeroMoteur, Carburant carburant,
                                 Integer places, Integer kilometrage, LocalDate dateAcquisition, String fournisseur,
                                 BigDecimal valeurAcquisition, String observations, ModeAcquisition modeAcquisition,
                                 LocalDate dateReception, EtatReception etatReception, Long recuParId, Boolean plaqueEnAttente,
                                 Integer version) {
    }

    public record SaisieAffectation(TypeAffectataire type, Long agentId, Long directionId, LocalDate dateDebut,
                                    String observations) {
    }

    // Véhicules ----------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Vehicule> tous() {
        parc.exigerConsultation();
        return depot.findAllByOrderByImmatriculation();
    }

    @Transactional(readOnly = true)
    public Vehicule visible(Long id) {
        parc.exigerConsultation();
        return trouver(id);
    }

    /** Ajoute un véhicule au parc, avec son premier relevé de compteur. */
    @Transactional
    public Vehicule creer(SaisieVehicule s) {
        parc.exigerEnregistrement();
        parc.rattacherSiBesoin();
        int km = Saisies.entre(Saisies.present(s.kilometrage(), "Kilométrage"), 0, KM_MAX, "Kilométrage");
        Saisies.present(s.modeAcquisition(), "Mode d'acquisition");
        Vehicule v = new Vehicule(immatriculation(s, null), km);
        v.setStatut(StatutVehicule.EN_SERVICE);
        remplir(v, s, null);
        v = depot.saveAndFlush(v);
        releves.save(new ReleveKilometrage(v.getId(),
                v.getModeAcquisition() == ModeAcquisition.DEJA_AU_PARC ? droits.aujourdhui() : v.getDateReception(), km, OrigineReleve.INITIAL, null));
        tracer(ActionAudit.CREATION, "Véhicule " + v.getLibelle(), v, null, etat(v));
        return v;
    }

    /** Modifie la fiche ; le kilométrage se change par un relevé. */
    @Transactional
    public Vehicule modifier(Long id, SaisieVehicule s) {
        Vehicule v = modifiable(id);
        Saisies.verifierVersion(Vehicule.class, v.getVersion(), s.version());
        Map<String, Object> avant = etat(v);
        v.setImmatriculation(immatriculation(s, id));
        remplir(v, s, id);
        tracer(ActionAudit.MODIFICATION, "Véhicule " + v.getLibelle(), v, avant, etat(v));
        return depot.saveAndFlush(v);
    }

    /**
     * Met le véhicule hors service, avec un motif et une date, ou le remet en service. La logistique et le directeur dont
     * elle relève le peuvent (Orelus, 23 déc. 2026) ; la logistique ne revient pas sur la décision du directeur.
     */
    @Transactional
    public Vehicule changerStatut(Long id, StatutVehicule statut, String motif, LocalDate date) {
        boolean directeur = parc.donneValidationFinale();
        if (!directeur) {
            parc.exigerGestion();
        }
        Vehicule v = enUsage(id);
        if (statut != StatutVehicule.EN_SERVICE && statut != StatutVehicule.HORS_SERVICE) {
            throw new ErreurMetier("STATUT_INVALIDE", "Choisissez « en service » ou « hors service ».");
        }
        if (v.getStatut() == StatutVehicule.EN_ENTRETIEN) {
            throw new ErreurMetier("EN_ENTRETIEN", "Terminez d'abord l'entretien en cours.");
        }
        if (v.isHorsServiceDab() && !directeur) {
            throw ErreurMetier.interdit("Le directeur a mis ce véhicule hors service : lui seul peut le remettre en service.");
        }
        Map<String, Object> avant = etat(v);
        if (statut == StatutVehicule.EN_SERVICE) {
            v.remettreEnService();
        } else {
            v.mettreHorsService(Saisies.pasFuture(date == null ? droits.aujourdhui() : date, droits.aujourdhui(), "Date"),
                    Saisies.obligatoire(motif, 500, "Motif"), directeur);
        }
        String resume = "Véhicule " + v.getLibelle() + (statut == StatutVehicule.EN_SERVICE ? " remis en service"
                : " mis hors service : " + v.getHorsServiceMotif());
        tracer(ActionAudit.MODIFICATION, resume, v, avant, etat(v));
        if (directeur && !parc.peutGerer()) {
            notifications.notifierTous(parc.gestionnaires(), Module.VEHICULES, "STATUT_VEHICULE",
                    v.getLibelle() + (statut == StatutVehicule.EN_SERVICE ? " : remis en service" : " : mis hors service"),
                    statut == StatutVehicule.EN_SERVICE ? "Décision du directeur." : "Décision du directeur. Motif : " + v.getHorsServiceMotif(),
                    "/vehicules/parc/" + v.getId());
        }
        return depot.saveAndFlush(v);
    }

    /** Sortie du parc : rien ne se supprime, l'historique reste. */
    @Transactional
    public Vehicule reformer(Long id, LocalDate date, String decision, String motif) {
        parc.verrouillerReservations();
        Vehicule v = modifiable(id);
        if (affectations.findByVehiculeIdAndDateFinIsNull(id).isPresent()) {
            throw new ErreurMetier("VEHICULE_AFFECTE", "Ce véhicule est encore affecté : enregistrez d'abord sa restitution.");
        }
        if (!demandes.findByVehiculeIdAndStatut(id, StatutDemandeVehicule.ATTRIBUEE).isEmpty()) {
            throw new ErreurMetier("MISSION_PREVUE", "Ce véhicule est attribué à une mission qui n'est pas terminée.");
        }
        if (!entretiens.findByVehiculeIdAndStatutIn(id, List.of(StatutEntretien.PLANIFIE, StatutEntretien.EN_COURS)).isEmpty()) {
            throw new ErreurMetier("ENTRETIEN_OUVERT", "Terminez ou supprimez d'abord les entretiens prévus.");
        }
        LocalDate jour = Saisies.pasFuture(Saisies.present(date, "Date de la réforme"), droits.aujourdhui(), "Date de la réforme");
        Map<String, Object> avant = etat(v);
        v.reformer(jour, Saisies.obligatoire(decision, 150, "Référence de la décision"), Saisies.texte(motif, 500, "Motif"));
        tracer(ActionAudit.DESACTIVATION, "Réforme du véhicule " + v.getLibelle(), v, avant, etat(v));
        return depot.saveAndFlush(v);
    }

    // Affectations durables ----------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<AffectationVehicule> historique(Long vehiculeId) {
        visible(vehiculeId);
        return affectations.findByVehiculeIdOrderByDateDebutDescIdDesc(vehiculeId);
    }

    /** Affecte le véhicule à une entité ou à un agent, s'il est libre et sans mission prévue. */
    @Transactional
    public AffectationVehicule affecter(Long vehiculeId, SaisieAffectation s) {
        parc.verrouillerReservations();
        Vehicule v = modifiable(vehiculeId);
        if (affectations.findByVehiculeIdAndDateFinIsNull(vehiculeId).isPresent()) {
            throw new ErreurMetier("VEHICULE_AFFECTE", "Ce véhicule est déjà affecté : enregistrez d'abord sa restitution.");
        }
        if (!demandes.findByVehiculeIdAndStatut(vehiculeId, StatutDemandeVehicule.ATTRIBUEE).isEmpty()) {
            throw new ErreurMetier("MISSION_PREVUE",
                    "Ce véhicule est attribué à une mission : terminez-la ou attribuez-lui un autre véhicule.");
        }
        LocalDate debut = Saisies.pasFuture(s.dateDebut() == null ? droits.aujourdhui() : s.dateDebut(),
                droits.aujourdhui(), "Date de remise");
        affectations.findByVehiculeIdOrderByDateDebutDescIdDesc(vehiculeId).stream()
                .map(AffectationVehicule::getDateFin).filter(Objects::nonNull).max(LocalDate::compareTo)
                .filter(debut::isBefore).ifPresent(fin -> {
                    throw new ErreurMetier("DATES_INVALIDES",
                            "Le véhicule était encore affecté à une autre personne jusqu'au " + Saisies.dateFr(fin) + ".");
                });
        TypeAffectataire type = Saisies.present(s.type(), "Bénéficiaire");
        Agent agent = null;
        Direction entite = null;
        if (type == TypeAffectataire.AGENT) {
            agent = agentActif(s.agentId());
        } else {
            entite = directions.findById(Saisies.present(s.directionId(), "Direction ou service")).filter(Direction::isActif)
                    .orElseThrow(() -> new ErreurMetier("ENTITE_INCONNUE", "Direction ou service inconnu."));
        }
        AffectationVehicule a = affectations.save(new AffectationVehicule(vehiculeId, type,
                agent == null ? null : agent.getId(), entite == null ? null : entite.getId(), debut,
                Saisies.texte(s.observations(), 500, "Observations")));
        String beneficiaire = agent == null ? entite.getLibelle() : agent.getNomComplet();
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION,
                        "Affectation du véhicule " + v.getLibelle() + " à " + beneficiaire)
                .entite("affectation_vehicule", a.getId()).construire());
        if (agent != null && agent.getUtilisateurId() != null) {
            notifications.notifier(agent.getUtilisateurId(), Module.VEHICULES, "VEHICULE_AFFECTE",
                    "Un véhicule vous est affecté", v.getLibelle() + ". Relevez son compteur au moins une fois par mois.",
                    "/vehicules/mes-missions");
        }
        return a;
    }

    /** Enregistre la restitution du véhicule. */
    @Transactional
    public AffectationVehicule restituer(Long vehiculeId, LocalDate date, String observations) {
        parc.verrouillerReservations();
        parc.exigerGestion();
        Vehicule v = trouver(vehiculeId);
        AffectationVehicule a = affectations.findByVehiculeIdAndDateFinIsNull(vehiculeId)
                .orElseThrow(() -> new ErreurMetier("NON_AFFECTE", "Ce véhicule n'est affecté à personne."));
        LocalDate fin = Saisies.pasFuture(date == null ? droits.aujourdhui() : date, droits.aujourdhui(), "Date de restitution");
        if (fin.isBefore(a.getDateDebut())) {
            throw new ErreurMetier("DATES_INVALIDES", "La restitution ne peut pas précéder la remise.");
        }
        a.clore(fin, Saisies.texte(observations, 500, "Observations"));
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Restitution du véhicule " + v.getLibelle())
                .entite("affectation_vehicule", a.getId()).construire());
        return a;
    }

    /** Compteur à l'arrivée ; vide si le véhicule était déjà au parc avant SIGA. */
    @Transactional(readOnly = true)
    public Integer compteurAReception(Vehicule v) {
        return v.getModeAcquisition() == null || v.getModeAcquisition() == ModeAcquisition.DEJA_AU_PARC ? null
                : releves.findFirstByVehiculeIdAndOrigine(v.getId(), OrigineReleve.INITIAL).map(ReleveKilometrage::getKilometrage).orElse(null);
    }

    // Compteur -----------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ReleveKilometrage> releves(Long vehiculeId) {
        visible(vehiculeId);
        return releves.findTop50ByVehiculeIdOrderByDateDescIdDesc(vehiculeId);
    }

    /** Relevé du compteur, par le gestionnaire du parc ou par l'agent à qui le véhicule est affecté. */
    @Transactional
    public ReleveKilometrage relever(Long vehiculeId, Integer kilometrage, LocalDate date) {
        if (!parc.peutGerer() && !affecteAMoi(vehiculeId)) {
            throw ErreurMetier.introuvable("Véhicule introuvable.");
        }
        Vehicule v = verrouiller(vehiculeId);
        if (v.getStatut() == StatutVehicule.REFORME) {
            throw new ErreurMetier("VEHICULE_REFORME", "Ce véhicule est réformé.");
        }
        LocalDate jour = Saisies.pasFuture(date == null ? droits.aujourdhui() : date, droits.aujourdhui(), "Date du relevé");
        releves.findFirstByVehiculeIdOrderByDateDescIdDesc(vehiculeId).filter(r -> jour.isBefore(r.getDate())).ifPresent(r -> {
            throw new ErreurMetier("DATES_INVALIDES", "Le dernier relevé date du " + Saisies.dateFr(r.getDate()) + ".");
        });
        return avancer(v, kilometrage, jour, OrigineReleve.RELEVE);
    }

    /** Corrige une erreur de saisie : seul cas où le compteur peut reculer, avec un motif. */
    @Transactional
    public ReleveKilometrage corriger(Long vehiculeId, Integer kilometrage, String motif) {
        parc.exigerGestion();
        Vehicule v = verrouiller(vehiculeId);
        int km = Saisies.entre(Saisies.present(kilometrage, "Kilométrage"), 0, KM_MAX, "Kilométrage");
        String m = Saisies.obligatoire(motif, 500, "Motif de la correction");
        int avant = v.getKilometrage();
        v.setKilometrage(km);
        ReleveKilometrage r = releves.save(new ReleveKilometrage(vehiculeId, droits.aujourdhui(), km, OrigineReleve.CORRECTION, m));
        tracer(ActionAudit.MODIFICATION, "Correction du compteur du véhicule " + v.getLibelle() + " : " + m, v,
                Map.of("kilometrage", avant), Map.of("kilometrage", km));
        return r;
    }

    /** Fait avancer le compteur ; un compteur ne recule pas. Le véhicule doit être verrouillé. */
    ReleveKilometrage avancer(Vehicule v, Integer kilometrage, LocalDate jour, OrigineReleve origine) {
        int km = Saisies.entre(Saisies.present(kilometrage, "Kilométrage"), 0, KM_MAX, "Kilométrage");
        if (km < v.getKilometrage()) {
            throw new ErreurMetier("COMPTEUR_RECULE", "Le compteur était déjà à " + v.getKilometrage()
                    + " km : vérifiez le chiffre lu. En cas d'erreur passée, le gestionnaire du parc peut la corriger.");
        }
        int avant = v.getKilometrage();
        v.setKilometrage(km);
        LocalDate dernier = releves.findFirstByVehiculeIdOrderByDateDescIdDesc(v.getId())
                .map(ReleveKilometrage::getDate).orElse(jour);
        ReleveKilometrage r = releves.save(new ReleveKilometrage(v.getId(), jour.isBefore(dernier) ? dernier : jour, km, origine, null));
        tracer(ActionAudit.MODIFICATION, "Relevé du compteur du véhicule " + v.getLibelle(), v,
                Map.of("kilometrage", avant), Map.of("kilometrage", km));
        return r;
    }

    /**
     * Compteur lu au moment d'un plein. Un bon saisi en retard, après un relevé plus récent, garde son
     * kilométrage sans toucher au compteur.
     */
    void compteurDuPlein(Vehicule v, Integer kilometrage, LocalDate jour) {
        boolean ancien = kilometrage != null && kilometrage <= v.getKilometrage()
                && releves.findFirstByVehiculeIdOrderByDateDescIdDesc(v.getId()).filter(r -> jour.isBefore(r.getDate())).isPresent();
        if (ancien) {
            Saisies.entre(kilometrage, 0, KM_MAX, "Kilométrage");
        } else {
            avancer(v, kilometrage, jour, OrigineReleve.CARBURANT);
        }
    }

    // Agents -------------------------------------------------------------------------------------

    /** Agents en activité, pour choisir un chauffeur ou un bénéficiaire. */
    @Transactional(readOnly = true)
    public List<Agent> agents(String q) {
        // Le directeur dont relève la logistique, et ceux qui donnent les bons d'une entité, choisissent aussi un chauffeur.
        if (!parc.peutDeclarer() && !parc.suitDesBons()) {
            throw ErreurMetier.interdit("Seuls la logistique et ceux qui suivent les bons d'une entité cherchent un agent.");
        }
        String motif = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        return agents.rechercher(true, List.of(-1L), List.of(StatutAgent.ACTIF), null, motif, PageRequest.of(0, 30)).getContent();
    }

    Agent agentActif(Long id) {
        return agents.findById(Saisies.present(id, "Agent")).filter(a -> a.getStatut() == StatutAgent.ACTIF)
                .orElseThrow(() -> new ErreurMetier("AGENT_INCONNU", "Agent inconnu ou plus en activité."));
    }

    boolean enActivite(Long agentId) {
        return agents.findById(agentId).filter(a -> a.getStatut() == StatutAgent.ACTIF).isPresent();
    }

    /** Compte de l'agent, s'il en a un. */
    Optional<Long> compteDe(Long agentId) {
        return agentId == null ? Optional.empty() : agents.findById(agentId).map(Agent::getUtilisateurId);
    }

    /** Dossier RH de l'agent connecté, s'il en a un. */
    Agent moi() {
        return agents.findByUtilisateurId(CloisonnementService.utilisateurCourant().id()).orElse(null);
    }

    /** Véhicules affectés à l'agent connecté. */
    @Transactional(readOnly = true)
    public List<Vehicule> miens() {
        Agent moi = moi();
        return moi == null ? List.of() : affectations.findByAgentIdAndDateFinIsNull(moi.getId()).stream()
                .map(a -> trouver(a.getVehiculeId())).toList();
    }

    @Transactional(readOnly = true)
    public LocalDate dernierReleve(Long vehiculeId) {
        return releves.findFirstByVehiculeIdOrderByDateDescIdDesc(vehiculeId).map(ReleveKilometrage::getDate).orElse(null);
    }

    private boolean affecteAMoi(Long vehiculeId) {
        Agent moi = moi();
        return moi != null && affectations.findByVehiculeIdAndDateFinIsNull(vehiculeId)
                .filter(a -> moi.getId().equals(a.getAgentId())).isPresent();
    }

    // Outils -------------------------------------------------------------------------------------

    Vehicule trouver(Long id) {
        return depot.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Véhicule introuvable."));
    }

    Vehicule verrouiller(Long id) {
        return depot.verrouiller(id).orElseThrow(() -> ErreurMetier.introuvable("Véhicule introuvable."));
    }

    /** Véhicule que le gestionnaire peut modifier : pas un véhicule réformé. */
    Vehicule modifiable(Long id) {
        parc.exigerGestion();
        return enUsage(id);
    }

    /** Véhicule verrouillé, pas réformé ; l'appelant a contrôlé les droits. */
    Vehicule enUsage(Long id) {
        Vehicule v = verrouiller(id);
        if (v.getStatut() == StatutVehicule.REFORME) {
            throw new ErreurMetier("VEHICULE_REFORME", "Ce véhicule est réformé : sa fiche ne change plus.");
        }
        return v;
    }

    /** Met la plaque en majuscules et refuse celle d'un autre véhicule. */
    private String immatriculation(SaisieVehicule s, Long id) {
        String saisie = s.immatriculation();
        if (Boolean.TRUE.equals(s.plaqueEnAttente())) {
            // Reçu avant sa plaque : le véhicule s'enregistre quand même, avec un repère tiré de son châssis.
            String chassis = Saisies.obligatoire(s.numeroChassis(), 50, "Numéro de châssis (la plaque manque)");
            saisie = "ATTENTE " + chassis.substring(Math.max(0, chassis.length() - 8));
        }
        String i = Saisies.obligatoire(saisie, 20, "Immatriculation").toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (depot.immatriculationPrise(i, id)) {
            throw new ErreurMetier("IMMATRICULATION_PRISE", "Un véhicule porte déjà la plaque " + i + ".");
        }
        return i;
    }

    /** Contrôle la saisie et la reporte sur le véhicule. */
    private void remplir(Vehicule v, SaisieVehicule s, Long id) {
        LocalDate jour = droits.aujourdhui();
        v.setType(Saisies.present(s.type(), "Type de véhicule"));
        v.setMarque(Saisies.obligatoire(s.marque(), 100, "Marque"));
        v.setModele(Saisies.obligatoire(s.modele(), 100, "Modèle"));
        v.setAnnee(Saisies.entre(s.annee(), 1950, jour.getYear(), "Année"));
        v.setCouleur(Saisies.texte(s.couleur(), 50, "Couleur"));
        String chassis = Saisies.texte(s.numeroChassis(), 50, "Numéro de châssis");
        if (chassis != null && depot.chassisPris(chassis, id)) {
            throw new ErreurMetier("CHASSIS_PRIS", "Un véhicule porte déjà ce numéro de châssis.");
        }
        v.setNumeroChassis(chassis);
        v.setNumeroMoteur(Saisies.texte(s.numeroMoteur(), 50, "Numéro de moteur"));
        v.setCarburant(Saisies.present(s.carburant(), "Carburant"));
        v.setPlaces(Saisies.entre(s.places(), 1, 100, "Places"));
        v.setDateAcquisition(Saisies.pasFuture(s.dateAcquisition(), jour, "Date d'acquisition"));
        v.setFournisseur(Saisies.texte(s.fournisseur(), 150, "Fournisseur"));
        v.setValeurAcquisition(Saisies.montant(s.valeurAcquisition(), "Valeur d'acquisition"));
        v.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
        v.setPlaqueEnAttente(Boolean.TRUE.equals(s.plaqueEnAttente()));
        recevoir(v, s, jour);
    }

    /**
     * Réception complète pour un achat, un don ou un transfert. Elle peut manquer pour un véhicule déjà au parc avant SIGA,
     * ou enregistré avant ce suivi tant qu'on ne choisit pas de mode.
     */
    private void recevoir(Vehicule v, SaisieVehicule s, LocalDate jour) {
        ModeAcquisition mode = v.getModeAcquisition() == null ? s.modeAcquisition() : Saisies.present(s.modeAcquisition(), "Mode d'acquisition");
        LocalDate date = Saisies.pasFuture(s.dateReception(), jour, "Date de réception");
        if (mode != null && mode != ModeAcquisition.DEJA_AU_PARC) {
            Saisies.present(date, "Date de réception");
            Saisies.present(s.etatReception(), "État à la réception");
            Saisies.present(s.recuParId(), "Reçu par");
        }
        if (date != null && v.getDateAcquisition() != null && date.isBefore(v.getDateAcquisition())) {
            throw new ErreurMetier("DATES_INVALIDES", "La réception ne peut pas précéder l'acquisition.");
        }
        // Un agent parti depuis reste celui qui a reçu le véhicule ; un nouveau nom vient toujours d'un dossier RH actif.
        if (s.recuParId() != null && !s.recuParId().equals(v.getRecuParId())) {
            agentActif(s.recuParId());
        }
        v.recevoir(mode, date, s.etatReception(), s.recuParId());
    }

    /** Inscrit l'action au journal d'audit. */
    private void tracer(ActionAudit action, String resume, Vehicule v, Map<String, Object> avant, Map<String, Object> apres) {
        EvenementAudit.Builder e = EvenementAudit.de(Module.VEHICULES, action, resume).entite("vehicule", v.getId());
        if (avant != null) {
            e = e.avant(avant);
        }
        audit.enregistrer(e.apres(apres).construire());
    }

    /** Valeurs du véhicule gardées au journal d'audit. */
    private static Map<String, Object> etat(Vehicule v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("immatriculation", v.getImmatriculation());
        m.put("type", v.getType().name());
        m.put("marque", v.getMarque());
        m.put("modele", v.getModele());
        m.put("numero_chassis", v.getNumeroChassis());
        m.put("carburant", v.getCarburant().name());
        m.put("kilometrage", v.getKilometrage());
        m.put("statut", v.getStatut().name());
        m.put("mode_acquisition", v.getModeAcquisition() == null ? null : v.getModeAcquisition().name());
        m.put("date_reception", v.getDateReception());
        m.put("etat_reception", v.getEtatReception() == null ? null : v.getEtatReception().name());
        m.put("recu_par_id", v.getRecuParId());
        m.put("hors_service_le", v.getHorsServiceLe());
        m.put("hors_service_motif", v.getHorsServiceMotif());
        return m;
    }
}
