package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.MomentControle;
import ht.arca.plateforme.vehicules.domaine.NatureEtapeVehicule;
import ht.arca.plateforme.vehicules.domaine.OrigineReleve;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import ht.arca.plateforme.vehicules.domaine.TypeSignalement;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demandes de véhicule pour une mission (VEH-09). Un chef de service, un directeur ou son adjoint
 * demande (D-51), ou le gestionnaire du parc pour lui-même ou au nom d'une entité (Orelus, 28 déc. 2026) ; le directeur valide, d'office pour lui-même et son adjoint ; le directeur dont relève
 * le parc valide en dernier ; le gestionnaire du parc attribue un véhicule libre (D-52, RG-29) ; au
 * retour, le kilométrage est relevé (D-48). L'état du véhicule se contrôle au départ et au retour (Orelus, 29 déc. 2026).
 */
@Service
public class DemandeVehiculeService {

    private static final DateTimeFormatter DATE_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Set<Long> AUCUNE = Set.of(-1L);
    /** Le contrôle avant le départ se fait au plus tôt la veille : après, il ne dirait plus l'état au départ. */
    private static final Duration AVANT_DEPART = Duration.ofHours(24);

    private final DemandeVehiculeDepot depot;
    private final VehiculeDepot vehicules;
    private final AffectationVehiculeDepot affectations;
    private final EntretienVehiculeDepot entretiens;
    private final DocumentVehiculeDepot documents;
    private final VehiculeService parcVehicules;
    private final SignalementService signalements;
    private final ControlesMission controles;
    private final ParcService parc;
    private final AgentDepot agents;
    private final DemandeCongeDepot conges;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final NomsVehicules noms;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;
    private final ZoneId fuseau;

    public DemandeVehiculeService(DemandeVehiculeDepot depot, VehiculeDepot vehicules, AffectationVehiculeDepot affectations,
                                  EntretienVehiculeDepot entretiens, DocumentVehiculeDepot documents,
                                  VehiculeService parcVehicules, SignalementService signalements, ControlesMission controles, ParcService parc, AgentDepot agents,
                                  DemandeCongeDepot conges, DirectionDepot directions, CloisonnementService cloisonnement,
                                  DroitsService droits, NomsVehicules noms, NotificationService notifications,
                                  JournalAudit audit, Clock horloge, @Value("${arca.fuseau-affichage}") String fuseau) {
        this.depot = depot;
        this.vehicules = vehicules;
        this.affectations = affectations;
        this.entretiens = entretiens;
        this.documents = documents;
        this.parcVehicules = parcVehicules;
        this.signalements = signalements;
        this.controles = controles;
        this.parc = parc;
        this.agents = agents;
        this.conges = conges;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.noms = noms;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** Les heures saisies sont celles d'Haïti. */
    public record SaisieDemande(Long directionId, String motif, String destination, LocalDateTime depart,
                                LocalDateTime retour, Integer passagers, Boolean avecChauffeur, Integer version) {
    }

    /** Un véhicule du parc vis-à-vis d'une demande : libre, ou la raison pour laquelle il ne l'est pas. */
    public record Disponibilite(Vehicule vehicule, String empechement, String avertissement) {
    }

    /** Ce que l'agent connecté peut faire de la demande maintenant. */
    public record Actions(boolean modifier, boolean annuler, boolean valider, boolean refuser, boolean attribuer,
                          boolean controler, boolean retour) {
    }

    // Lecture ------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<DemandeVehicule> miennes(Pageable page) {
        return depot.duDemandeur(moi(), page);
    }

    @Transactional(readOnly = true)
    public Page<DemandeVehicule> aValider(Pageable page) {
        Perimetre p = cloisonnement.perimetre(PermissionsVehicules.DEMANDE_VALIDER);
        return depot.aValider(moi(), p.touteLArca(), nonVide(p.directions()), parc.donneValidationFinale(), page);
    }

    @Transactional(readOnly = true)
    public Page<DemandeVehicule> aAttribuer(Pageable page) {
        parc.exigerGestion();
        return depot.findByStatutOrderByDepartAscIdAsc(StatutDemandeVehicule.VALIDEE, page);
    }

    /** Demandes visibles : toutes pour la logistique, sinon les siennes et celles de son périmètre. */
    @Transactional(readOnly = true)
    public Page<DemandeVehicule> visibles(StatutDemandeVehicule statut, Pageable page) {
        Perimetre demande = cloisonnement.perimetre(PermissionsVehicules.DEMANDE_CREER);
        Perimetre valide = cloisonnement.perimetre(PermissionsVehicules.DEMANDE_VALIDER);
        Set<Long> dirs = new HashSet<>(demande.directions());
        dirs.addAll(valide.directions());
        return depot.visibles(parc.peutConsulter() || demande.touteLArca() || valide.touteLArca(), moi(), nonVide(dirs),
                statut, page);
    }

    /** Donne la demande si l'utilisateur peut la voir ; sinon elle est dite introuvable. */
    @Transactional(readOnly = true)
    public DemandeVehicule visible(Long id) {
        DemandeVehicule d = depot.findById(id).orElseThrow(DemandeVehiculeService::introuvable);
        if (!d.getDemandeurId().equals(moi()) && !parc.peutConsulter() && !conducteur(d)
                && !cloisonnement.perimetre(PermissionsVehicules.DEMANDE_CREER).couvre(d.getDirectionId())
                && !cloisonnement.perimetre(PermissionsVehicules.DEMANDE_VALIDER).couvre(d.getDirectionId())) {
            throw introuvable();
        }
        d.getEtapes().size();
        return d;
    }

    /** Actions permises sur la demande, selon son état et le rôle de l'utilisateur. */
    @Transactional(readOnly = true)
    public Actions actions(DemandeVehicule d) {
        boolean demandeur = d.getDemandeurId().equals(moi());
        boolean valide = peutValider(d);
        boolean gere = parc.peutGerer();
        Instant maintenant = horloge.instant();
        boolean partie = d.enMission(maintenant);
        return new Actions(demandeur && d.modifiable(),
                demandeur && (d.getStatut().enValidation() || d.getStatut() == StatutDemandeVehicule.VALIDEE
                        || (d.getStatut() == StatutDemandeVehicule.ATTRIBUEE && !partie)),
                valide, valide || (gere && d.getStatut() == StatutDemandeVehicule.VALIDEE),
                gere && d.getStatut().attribuable() && !partie,
                controleOuvert(d, maintenant) && (demandeur || gere || conducteur(d)) && !controles.departFait(d),
                partie && (demandeur || gere || conducteur(d)));
    }

    // Demande ------------------------------------------------------------------------------------

    /**
     * Dépose une demande. Elle part au directeur de l'entité, se valide d'office quand c'est lui qui demande, et passe
     * à la validation finale quand le gestionnaire du parc demande pour une entité sans directeur désigné.
     */
    @Transactional
    public DemandeVehicule soumettre(SaisieDemande s) {
        Long direction = s.directionId() != null ? s.directionId() : CloisonnementService.utilisateurCourant().directionId();
        // Le gestionnaire du parc demande aussi pour les autres : c'est le directeur de l'entité choisie qui valide.
        boolean pourUneAutre = !cloisonnement.perimetre(PermissionsVehicules.DEMANDE_CREER).couvre(direction);
        if (pourUneAutre && !parc.peutGerer()) {
            throw ErreurMetier.interdit("Vous ne pouvez demander un véhicule que pour votre service ou votre direction.");
        }
        directions.findById(direction)
                .filter(e -> e.isActif() && e.getType() != TypeDirection.CONSEIL_ADMINISTRATION)
                .orElseThrow(() -> new ErreurMetier("ENTITE_INCONNUE", "Direction ou service inconnu."));
        if (parc.parametres().getServiceGestionnaireId() == null) {
            throw new ErreurMetier("PARC_NON_CONFIGURE",
                    "Le parc de véhicules n'est pas encore prêt : le gestionnaire du parc doit d'abord enregistrer un véhicule.");
        }
        Instant maintenant = horloge.instant();
        DemandeVehicule d = new DemandeVehicule(direction, moi(), maintenant);
        decrire(d, s);
        List<Long> valideurs = droits.titulaires(PermissionsVehicules.DEMANDE_VALIDER, direction);
        // Sans directeur désigné (la Direction générale, par exemple), la demande attendrait sans fin : le directeur
        // administratif reste seul à la valider.
        boolean sansDirecteur = pourUneAutre && valideurs.isEmpty();
        d.etape(NatureEtapeVehicule.SOUMISSION, moi(), maintenant,
                sansDirecteur ? "Aucun directeur désigné pour cette entité : validation finale seulement." : null);
        d = depot.save(d);
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION, "Demande de véhicule pour " + d.getDestination())
                .entite("demande_vehicule", d.getId()).construire());
        if (cloisonnement.perimetre(PermissionsVehicules.DEMANDE_OFFICE).couvre(direction)) {
            validerDirection(d, "Validée d'office");
        } else if (sansDirecteur) {
            d.setStatut(StatutDemandeVehicule.VALIDEE_DIRECTION);
            avertirValidationFinale(d);
        } else {
            avertir(valideurs, "DEMANDE_VEHICULE_A_VALIDER",
                    "Demande de véhicule à valider", resume(d), d);
        }
        return d;
    }

    /** Le demandeur corrige sa demande tant que personne ne l'a examinée. */
    @Transactional
    public DemandeVehicule modifier(Long id, SaisieDemande s) {
        DemandeVehicule d = verrouiller(id);
        Saisies.verifierVersion(DemandeVehicule.class, d.getVersion(), s.version());
        if (!d.getDemandeurId().equals(moi())) {
            throw ErreurMetier.interdit("Seul le demandeur peut modifier sa demande.");
        }
        if (!d.modifiable()) {
            throw new ErreurMetier("DEJA_TRAITEE", "Cette demande a déjà été examinée : annulez-la et faites-en une autre.");
        }
        decrire(d, s);
        d.etape(NatureEtapeVehicule.MODIFICATION, moi(), horloge.instant(), null);
        tracer(d, ActionAudit.MODIFICATION, "Modification de la demande de véhicule n° " + id);
        return depot.saveAndFlush(d);
    }

    /** Annule la demande et prévient la logistique si elle s'en occupait déjà. */
    @Transactional
    public DemandeVehicule annuler(Long id, String motif) {
        DemandeVehicule d = verrouiller(id);
        if (!actions(d).annuler()) {
            throw new ErreurMetier("ANNULATION_IMPOSSIBLE", "Cette demande ne peut plus être annulée.");
        }
        boolean attribuee = d.getStatut() == StatutDemandeVehicule.ATTRIBUEE;
        boolean validee = d.getStatut() == StatutDemandeVehicule.VALIDEE;
        d.setStatut(StatutDemandeVehicule.ANNULEE);
        d.etape(NatureEtapeVehicule.ANNULATION, moi(), horloge.instant(), Saisies.texte(motif, 1000, "Motif"));
        tracer(d, ActionAudit.ANNULATION, "Annulation de la demande de véhicule n° " + id);
        if (attribuee || validee) {
            avertir(parc.gestionnaires(), "MISSION_ANNULEE", "Mission annulée", resume(d), d);
        }
        if (attribuee) {
            avertirConducteur(d, "MISSION_ANNULEE", "Mission annulée");
        }
        return depot.saveAndFlush(d);
    }

    // Validation ---------------------------------------------------------------------------------

    /** Validation du directeur, puis validation finale, selon l'étape en cours. */
    @Transactional
    public DemandeVehicule valider(Long id, String commentaire) {
        DemandeVehicule d = verrouiller(id);
        exigerValidation(d);
        String c = Saisies.texte(commentaire, 1000, "Commentaire");
        if (d.getStatut() == StatutDemandeVehicule.SOUMISE) {
            validerDirection(d, c);
        } else {
            validerEnDernier(d, c);
        }
        tracer(d, ActionAudit.MODIFICATION, "Validation de la demande de véhicule n° " + id);
        return depot.saveAndFlush(d);
    }

    /** Refuse la demande avec un motif ; après la validation, seule la logistique peut encore refuser. */
    @Transactional
    public DemandeVehicule refuser(Long id, String motif) {
        DemandeVehicule d = verrouiller(id);
        if (d.getStatut() == StatutDemandeVehicule.VALIDEE) {
            parc.exigerGestion();
        } else {
            exigerValidation(d);
        }
        String m = Saisies.obligatoire(motif, 1000, "Motif du refus");
        d.setStatut(StatutDemandeVehicule.REFUSEE);
        d.etape(NatureEtapeVehicule.REFUS, moi(), horloge.instant(), m);
        tracer(d, ActionAudit.MODIFICATION, "Refus de la demande de véhicule n° " + id);
        avertir(List.of(d.getDemandeurId()), "DEMANDE_VEHICULE_REFUSEE", "Demande de véhicule refusée",
                resume(d) + " Motif : " + m, d);
        return depot.saveAndFlush(d);
    }

    /** Étape de la direction ; le directeur dont relève aussi le parc donne les deux validations à la fois. */
    private void validerDirection(DemandeVehicule d, String commentaire) {
        d.setStatut(StatutDemandeVehicule.VALIDEE_DIRECTION);
        d.etape(NatureEtapeVehicule.VALIDATION_DIRECTEUR, moi(), horloge.instant(), commentaire);
        if (parc.donneValidationFinale()) {
            validerEnDernier(d, commentaire);
            return;
        }
        avertirValidationFinale(d);
    }

    private void avertirValidationFinale(DemandeVehicule d) {
        avertir(droits.titulaires(PermissionsVehicules.DEMANDE_VALIDER, parc.parametres().getServiceGestionnaireId()),
                "DEMANDE_VEHICULE_A_VALIDER", "Demande de véhicule : validation finale", resume(d), d);
    }

    /** Validation finale : la logistique peut attribuer un véhicule et le demandeur est prévenu. */
    private void validerEnDernier(DemandeVehicule d, String commentaire) {
        d.setStatut(StatutDemandeVehicule.VALIDEE);
        d.etape(NatureEtapeVehicule.VALIDATION_FINALE, moi(), horloge.instant(), commentaire);
        avertir(parc.gestionnaires(), "VEHICULE_A_ATTRIBUER", "Véhicule à attribuer", resume(d), d);
        avertir(List.of(d.getDemandeurId()), "DEMANDE_VEHICULE_VALIDEE", "Demande de véhicule validée",
                resume(d) + " Le gestionnaire du parc va attribuer un véhicule.", d);
    }

    /** Dit si l'utilisateur est le valideur de l'étape en cours ; jamais pour sa propre demande. */
    private boolean peutValider(DemandeVehicule d) {
        if (d.getDemandeurId().equals(moi())) {
            return false;
        }
        return switch (d.getStatut()) {
            case SOUMISE -> cloisonnement.perimetre(PermissionsVehicules.DEMANDE_VALIDER).couvre(d.getDirectionId());
            case VALIDEE_DIRECTION -> parc.donneValidationFinale();
            default -> false;
        };
    }

    /** Refuse la validation, en disant pourquoi. */
    private void exigerValidation(DemandeVehicule d) {
        if (!d.getStatut().enValidation()) {
            throw new ErreurMetier("DEJA_TRAITEE", "Cette demande n'attend plus de validation.");
        }
        if (d.getDemandeurId().equals(moi())) {
            throw ErreurMetier.interdit("Personne ne valide sa propre demande.");
        }
        if (!peutValider(d)) {
            throw ErreurMetier.interdit("Ce n'est pas à vous de valider cette demande.");
        }
    }

    // Attribution (RG-29) ------------------------------------------------------------------------

    /** Tout le parc en activité, avec ce qui empêche ou non de l'attribuer à cette mission. */
    @Transactional(readOnly = true)
    public List<Disponibilite> disponibilites(Long id) {
        parc.exigerGestion();
        DemandeVehicule d = depot.findById(id).orElseThrow(DemandeVehiculeService::introuvable);
        return vehicules.findByStatutNotOrderByImmatriculation(StatutVehicule.REFORME).stream()
                .map(v -> new Disponibilite(v, empechement(v, d).orElse(null), avertissement(v, d)))
                .toList();
    }

    /** Attribue un véhicule et un conducteur. Le verrou empêche de donner le même véhicule à deux missions. */
    @Transactional
    public DemandeVehicule attribuer(Long id, Long vehiculeId, Long conducteurId) {
        parc.exigerGestion();
        parc.verrouillerReservations();
        DemandeVehicule d = verrouiller(id);
        if (!d.getStatut().attribuable()) {
            throw new ErreurMetier("NON_ATTRIBUABLE", "Cette demande n'attend pas de véhicule.");
        }
        if (d.enMission(horloge.instant())) {
            throw new ErreurMetier("MISSION_COMMENCEE", "La mission a commencé : enregistrez d'abord le retour.");
        }
        Vehicule v = parcVehicules.verrouiller(Saisies.present(vehiculeId, "Véhicule"));
        empechement(v, d).ifPresent(raison -> {
            throw new ErreurMetier("VEHICULE_INDISPONIBLE", v.getImmatriculation() + " : " + raison);
        });
        if (d.isAvecChauffeur() && conducteurId == null) {
            throw new ErreurMetier("CHAUFFEUR_OBLIGATOIRE", "Cette mission demande un chauffeur.");
        }
        Agent conducteur = conducteurId == null ? null : parcVehicules.agentActif(conducteurId);
        if (conducteur != null) {
            exigerLibre(conducteur, d);
        }
        Long ancien = d.getConducteurId();
        boolean nouveau = d.getStatut() == StatutDemandeVehicule.VALIDEE;
        if (ancien != null && !ancien.equals(conducteurId)) {
            avertirConducteur(d, "MISSION_RETIREE", "Mission confiée à un autre chauffeur");
        }
        d.attribuer(v.getId(), conducteurId);
        d.etape(NatureEtapeVehicule.ATTRIBUTION, moi(), horloge.instant(),
                v.getLibelle() + (conducteur == null ? "" : ", conduit par " + conducteur.getNomComplet()));
        tracer(d, ActionAudit.MODIFICATION, "Attribution du véhicule " + v.getLibelle() + " à la demande n° " + id);
        avertir(List.of(d.getDemandeurId()), "VEHICULE_ATTRIBUE",
                nouveau ? "Un véhicule vous est attribué" : "Votre mission change de véhicule ou de chauffeur",
                v.getLibelle() + (conducteur == null ? "" : ", conduit par " + conducteur.getNomComplet()) + ". " + resume(d), d);
        avertirConducteur(d, "MISSION_CONFIEE", "Mission à conduire : " + d.getDestination());
        return depot.saveAndFlush(d);
    }

    /** Raison pour laquelle le véhicule ne peut pas faire cette mission ; vide s'il est libre. */
    private Optional<String> empechement(Vehicule v, DemandeVehicule d) {
        if (v.getStatut() != StatutVehicule.EN_SERVICE) {
            return Optional.of(v.getStatut() == StatutVehicule.EN_ENTRETIEN ? "en entretien."
                    : v.getStatut() == StatutVehicule.REFORME ? "réformé." : "hors service.");
        }
        Optional<String> affecte = affectations.findByVehiculeIdAndDateFinIsNull(v.getId())
                .map(a -> "affecté à " + noms.affectataire(a) + ".");
        if (affecte.isPresent()) {
            return affecte;
        }
        Optional<String> mission = depot.occupantVehicule(v.getId(), d.getDepart(), d.getRetour(), horloge.instant()).stream()
                .filter(m -> !m.getId().equals(d.getId())).findFirst()
                .map(m -> "déjà en mission à " + m.getDestination() + " du " + dateHeure(m.getDepart()) + " au "
                        + dateHeure(m.getRetour()) + ".");
        if (mission.isPresent()) {
            return mission;
        }
        LocalDate du = jour(d.getDepart());
        LocalDate au = jour(d.getRetour());
        Optional<String> entretien = entretiens.findByVehiculeIdAndStatutIn(v.getId(),
                        List.of(StatutEntretien.PLANIFIE, StatutEntretien.EN_COURS)).stream()
                .filter(e -> chevauche(e, du, au)).findFirst()
                .map(e -> "entretien prévu le " + Saisies.dateFr(e.getDateDebut()) + ".");
        if (entretien.isPresent()) {
            return entretien;
        }
        // Le chauffeur occupe aussi une place.
        int personnes = d.getPassagers() + (d.isAvecChauffeur() ? 1 : 0);
        if (v.getPlaces() != null && v.getPlaces() < personnes) {
            return Optional.of(v.getPlaces() + " place(s) pour " + personnes + " personne(s).");
        }
        return Optional.empty();
    }

    static boolean chevauche(EntretienVehicule e, LocalDate du, LocalDate au) {
        LocalDate fin = e.getDateFinPrevue() == null ? e.getDateDebut() : e.getDateFinPrevue();
        return !e.getDateDebut().isAfter(au) && !fin.isBefore(du);
    }

    /** L'assurance échue n'empêche pas d'attribuer, mais le gestionnaire doit le savoir. */
    private String avertissement(Vehicule v, DemandeVehicule d) {
        LocalDate fin = documents.findByVehiculeIdOrderByDateEcheanceDescIdDesc(v.getId()).stream()
                .filter(x -> x.getType() == TypeDocument.ASSURANCE).map(DocumentVehicule::getDateEcheance)
                .findFirst().orElse(null);
        if (fin == null) {
            return "Aucune assurance enregistrée.";
        }
        return fin.isBefore(jour(d.getRetour())) ? "L'assurance se termine le " + Saisies.dateFr(fin) + "." : null;
    }

    /** Le chauffeur ne doit être ni en mission ni en congé pendant la période. */
    private void exigerLibre(Agent conducteur, DemandeVehicule d) {
        depot.occupantConducteur(conducteur.getId(), d.getDepart(), d.getRetour(), horloge.instant()).stream()
                .filter(m -> !m.getId().equals(d.getId())).findFirst().ifPresent(m -> {
                    throw new ErreurMetier("CHAUFFEUR_INDISPONIBLE", conducteur.getNomComplet() + " conduit déjà la mission à "
                            + m.getDestination() + " du " + dateHeure(m.getDepart()) + " au " + dateHeure(m.getRetour()) + ".");
                });
        if (!conges.accordeesSur(List.of(conducteur.getId()), jour(d.getDepart()), jour(d.getRetour())).isEmpty()) {
            throw new ErreurMetier("CHAUFFEUR_INDISPONIBLE", conducteur.getNomComplet() + " n'est pas disponible à ces dates.");
        }
    }

    // Départ et retour (D-48) --------------------------------------------------------------------

    /** État du véhicule avant de partir, par le chauffeur, le demandeur ou la logistique. */
    @Transactional
    public DemandeVehicule controlerDepart(Long id, SaisieControle controle) {
        DemandeVehicule d = verrouiller(id);
        exigerParticipant(d);
        Instant maintenant = horloge.instant();
        if (!controleOuvert(d, maintenant)) {
            throw new ErreurMetier("CONTROLE_FERME", d.getStatut() == StatutDemandeVehicule.ATTRIBUEE
                    ? "Le contrôle se fait dans les 24 heures avant le départ." : "Cette mission n'attend pas de contrôle au départ.");
        }
        if (controles.departFait(d)) {
            throw new ErreurMetier("CONTROLE_DEJA_FAIT", "L'état du véhicule au départ est déjà enregistré.");
        }
        Vehicule v = parcVehicules.verrouiller(d.getVehiculeId());
        controles.enregistrer(d, v, MomentControle.DEPART, controle, maintenant);
        d.etape(NatureEtapeVehicule.CONTROLE_DEPART, moi(), maintenant, null);
        tracer(d, ActionAudit.MODIFICATION, "Contrôle avant le départ du véhicule " + v.getLibelle());
        return depot.saveAndFlush(d);
    }

    private static boolean controleOuvert(DemandeVehicule d, Instant maintenant) {
        return d.getStatut() == StatutDemandeVehicule.ATTRIBUEE && !d.getDepart().minus(AVANT_DEPART).isAfter(maintenant);
    }

    /** Le demandeur, le chauffeur et la logistique suivent la mission sur place ; pour les autres, elle est introuvable. */
    private void exigerParticipant(DemandeVehicule d) {
        if (!d.getDemandeurId().equals(moi()) && !conducteur(d) && !parc.peutGerer()) {
            throw introuvable();
        }
    }

    /** Enregistre le retour : compteur, date, état du véhicule et autre problème éventuel. La mission est alors terminée. */
    @Transactional
    public DemandeVehicule enregistrerRetour(Long id, Integer kilometrage, LocalDateTime retour, String probleme, SaisieControle controle) {
        DemandeVehicule d = verrouiller(id);
        exigerParticipant(d);
        Instant maintenant = horloge.instant();
        if (!d.enMission(maintenant)) {
            throw new ErreurMetier("PAS_EN_MISSION", d.getStatut() == StatutDemandeVehicule.ATTRIBUEE
                    ? "La mission n'a pas encore commencé." : "Cette mission n'attend pas de retour.");
        }
        Instant effectif = retour == null ? maintenant : instant(retour);
        if (effectif.isBefore(d.getDepart()) || effectif.isAfter(maintenant)) {
            throw new ErreurMetier("DATES_INVALIDES", "Le retour se situe entre le départ et maintenant.");
        }
        Vehicule v = parcVehicules.verrouiller(d.getVehiculeId());
        int depart = v.getKilometrage();
        parcVehicules.avancer(v, kilometrage, jour(effectif), OrigineReleve.MISSION);
        controles.enregistrer(d, v, MomentControle.RETOUR, controle, maintenant);
        String p = Saisies.texte(probleme, 1000, "Problème constaté");
        d.cloturer(depart, v.getKilometrage(), effectif, p);
        d.etape(NatureEtapeVehicule.RETOUR, moi(), maintenant, (v.getKilometrage() - depart) + " km parcourus");
        tracer(d, ActionAudit.MODIFICATION, "Retour de mission du véhicule " + v.getLibelle());
        if (p != null) {
            signalements.inscrire(v, TypeSignalement.AUTRE, p);
        }
        return depot.saveAndFlush(d);
    }

    // Mon espace ---------------------------------------------------------------------------------

    /** Missions que l'agent connecté doit conduire ou dont le retour n'est pas enregistré. */
    @Transactional(readOnly = true)
    public List<DemandeVehicule> mesMissions() {
        Agent moi = parcVehicules.moi();
        return moi == null ? List.of()
                : depot.findByConducteurIdAndStatutOrderByDepart(moi.getId(), StatutDemandeVehicule.ATTRIBUEE);
    }

    // Outils -------------------------------------------------------------------------------------

    /** Contrôle les dates et reporte la saisie sur la demande. */
    private void decrire(DemandeVehicule d, SaisieDemande s) {
        Instant depart = instant(Saisies.present(s.depart(), "Départ"));
        Instant retour = instant(Saisies.present(s.retour(), "Retour prévu"));
        if (!retour.isAfter(depart)) {
            throw new ErreurMetier("DATES_INVALIDES", "Le retour doit suivre le départ.");
        }
        if (depart.isBefore(horloge.instant())) {
            throw new ErreurMetier("DATE_PASSEE", "Le départ est déjà passé.");
        }
        d.decrire(Saisies.obligatoire(s.motif(), 500, "Motif de la mission"),
                Saisies.obligatoire(s.destination(), 200, "Destination"), depart, retour,
                Saisies.entre(Saisies.present(s.passagers(), "Nombre de passagers"), 1, 100, "Nombre de passagers"),
                Boolean.TRUE.equals(s.avecChauffeur()));
    }

    private DemandeVehicule verrouiller(Long id) {
        visible(id);
        return depot.verrouiller(id).orElseThrow(DemandeVehiculeService::introuvable);
    }

    private boolean conducteur(DemandeVehicule d) {
        Agent moi = d.getConducteurId() == null ? null : parcVehicules.moi();
        return moi != null && moi.getId().equals(d.getConducteurId());
    }

    /** Prévient le conducteur, s'il a un compte. */
    private void avertirConducteur(DemandeVehicule d, String type, String titre) {
        if (d.getConducteurId() != null) {
            agents.findById(d.getConducteurId()).map(Agent::getUtilisateurId)
                    .ifPresent(u -> notifications.notifier(u, Module.VEHICULES, type, titre, resume(d), "/vehicules/mes-missions"));
        }
    }

    private void avertir(Collection<Long> comptes, String type, String titre, String message, DemandeVehicule d) {
        notifications.notifierTous(sansMoi(comptes), Module.VEHICULES, type, titre, message, "/vehicules/demandes/" + d.getId());
    }

    private static Collection<Long> sansMoi(Collection<Long> comptes) {
        return comptes.stream().filter(c -> !c.equals(moi())).toList();
    }

    private void tracer(DemandeVehicule d, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite("demande_vehicule", d.getId())
                .apres(Map.of("statut", d.getStatut().name())).construire());
    }

    private String resume(DemandeVehicule d) {
        return noms.direction(d.getDirectionId()) + " : " + d.getDestination() + ", du " + dateHeure(d.getDepart()) + " au "
                + dateHeure(d.getRetour()) + ".";
    }

    private Instant instant(LocalDateTime t) {
        return t.atZone(fuseau).toInstant();
    }

    private LocalDate jour(Instant i) {
        return i.atZone(fuseau).toLocalDate();
    }

    private String dateHeure(Instant i) {
        return i.atZone(fuseau).format(DATE_HEURE);
    }

    private static Collection<Long> nonVide(Set<Long> ids) {
        return ids.isEmpty() ? new ArrayList<>(AUCUNE) : ids;
    }

    private static Long moi() {
        return CloisonnementService.utilisateurCourant().id();
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Demande introuvable.");
    }
}
