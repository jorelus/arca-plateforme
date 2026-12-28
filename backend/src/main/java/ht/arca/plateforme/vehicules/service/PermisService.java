package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.PermisChauffeurDepot;
import ht.arca.plateforme.vehicules.depot.RegistreVehicules;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.PermisChauffeur;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Permis de conduire de ceux qui conduisent (Orelus, 23 déc. 2026). La logistique et le chauffeur sont prévenus avant
 * l'expiration, avec le même délai que les papiers des véhicules. Un agent parti n'apparaît plus.
 */
@Service
public class PermisService {

    private final PermisChauffeurDepot depot;
    private final AgentDepot agents;
    private final AffectationVehiculeDepot affectations;
    private final DemandeVehiculeDepot demandes;
    private final VehiculeService vehicules;
    private final RegistreVehicules registre;
    private final ParcService parc;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;

    public PermisService(PermisChauffeurDepot depot, AgentDepot agents, AffectationVehiculeDepot affectations, DemandeVehiculeDepot demandes,
                         VehiculeService vehicules, RegistreVehicules registre, ParcService parc, DroitsService droits,
                         NotificationService notifications, JournalAudit audit) {
        this.depot = depot;
        this.agents = agents;
        this.affectations = affectations;
        this.demandes = demandes;
        this.vehicules = vehicules;
        this.registre = registre;
        this.parc = parc;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
    }

    public record SaisiePermis(Long agentId, String numero, String categorie, LocalDate dateDelivrance, LocalDate dateExpiration,
                               String observations, Integer version) {
    }

    public record Permis(Long id, Long agentId, String agent, String numero, String categorie, LocalDate dateDelivrance,
                         LocalDate dateExpiration, String observations, EcheanceVehicules.Etat etat, int version) {
    }

    /** Conduit une mission ou a un véhicule, sans permis enregistré. */
    public record SansPermis(Long agentId, String agent) {
    }

    /** Du plus urgent au plus lointain. */
    @Transactional(readOnly = true)
    public List<Permis> lister() {
        parc.exigerConsultation();
        return tous();
    }

    /** Agents qui conduisent (affectation ou mission) et dont le permis n'est pas enregistré. */
    @Transactional(readOnly = true)
    public List<SansPermis> manquants() {
        parc.exigerConsultation();
        Set<Long> connus = depot.findAll().stream().map(PermisChauffeur::getAgentId).collect(Collectors.toSet());
        return actifs(Stream.concat(affectations.findByDateFinIsNull().stream().map(AffectationVehicule::getAgentId),
                        demandes.findByStatutOrderByDepartAscIdAsc(StatutDemandeVehicule.ATTRIBUEE).stream().map(DemandeVehicule::getConducteurId))
                .filter(Objects::nonNull).filter(id -> !connus.contains(id)).collect(Collectors.toSet())).values().stream()
                .sorted(Comparator.comparing(Agent::getNomComplet)).map(a -> new SansPermis(a.getId(), a.getNomComplet())).toList();
    }

    /** Permis de l'agent connecté, s'il est enregistré. */
    @Transactional(readOnly = true)
    public List<Permis> mien() {
        Agent moi = vehicules.moi();
        return moi == null ? List.of() : depot.findByAgentId(moi.getId()).map(p -> vue(p, moi)).stream().toList();
    }

    /** Enregistre le permis d'un agent, un seul par agent. */
    @Transactional
    public Permis creer(SaisiePermis s) {
        parc.exigerGestion();
        Agent a = vehicules.agentActif(s.agentId());
        if (depot.findByAgentId(a.getId()).isPresent()) {
            throw new ErreurMetier("PERMIS_EXISTANT", "Le permis de " + a.getNomComplet() + " est déjà enregistré : modifiez-le.");
        }
        PermisChauffeur p = new PermisChauffeur(a.getId());
        remplir(p, s);
        p = depot.saveAndFlush(p);
        tracer(ActionAudit.CREATION, "Permis de conduire de " + a.getNomComplet(), p, null, etat(p));
        return vue(p, a);
    }

    /** Corrige un permis. */
    @Transactional
    public Permis modifier(Long id, SaisiePermis s) {
        PermisChauffeur p = gere(id);
        Saisies.verifierVersion(PermisChauffeur.class, p.getVersion(), s.version());
        Map<String, Object> avant = etat(p);
        remplir(p, s);
        Agent a = agents.findById(p.getAgentId()).orElseThrow();
        tracer(ActionAudit.MODIFICATION, "Permis de conduire de " + a.getNomComplet(), p, avant, etat(p));
        return vue(depot.saveAndFlush(p), a);
    }

    /** Supprime un permis. */
    @Transactional
    public void supprimer(Long id) {
        PermisChauffeur p = gere(id);
        depot.delete(p);
        tracer(ActionAudit.ANNULATION, "Suppression du permis de conduire de "
                + agents.findById(p.getAgentId()).map(Agent::getNomComplet).orElse("un agent"), p, etat(p), null);
    }

    /** Chaque matin à 7 h, comme les échéances des véhicules : une alerte avant l'expiration, une autre après. */
    @Scheduled(cron = "${arca.vehicules.alerte-planification:0 0 7 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public void alerter() {
        Set<Long> gestionnaires = parc.gestionnaires();
        for (Permis p : tous()) {
            if (p.etat() == EcheanceVehicules.Etat.A_VENIR) {
                continue;
            }
            Long chauffeur = vehicules.compteDe(p.agentId()).orElse(null);
            if ((gestionnaires.isEmpty() && chauffeur == null)
                    || !registre.noterAlerte("PERMIS", p.id(), p.dateExpiration() + "/" + p.etat())) {
                continue;
            }
            boolean expire = p.etat() == EcheanceVehicules.Etat.DEPASSEE;
            String quand = (expire ? "Expiré le " : "Expire le ") + Saisies.dateFr(p.dateExpiration()) + ".";
            Set<Long> comptes = new LinkedHashSet<>(gestionnaires);
            comptes.remove(chauffeur);
            notifications.notifierTous(comptes, Module.VEHICULES, "PERMIS_CHAUFFEUR",
                    (expire ? "Permis expiré : " : "Permis à renouveler : ") + p.agent(), quand, "/vehicules/permis");
            if (chauffeur != null) {
                notifications.notifier(chauffeur, Module.VEHICULES, "PERMIS_CHAUFFEUR",
                        expire ? "Votre permis de conduire est expiré" : "Renouvelez votre permis de conduire",
                        quand + " Donnez ensuite les nouvelles dates à la logistique.", "/vehicules/mes-missions");
            }
        }
    }

    private List<Permis> tous() {
        List<PermisChauffeur> liste = depot.findAllByOrderByDateExpirationAscIdAsc();
        Map<Long, Agent> parId = actifs(liste.stream().map(PermisChauffeur::getAgentId).toList());
        return liste.stream().filter(p -> parId.containsKey(p.getAgentId())).map(p -> vue(p, parId.get(p.getAgentId()))).toList();
    }

    private Map<Long, Agent> actifs(Collection<Long> ids) {
        return agents.findAllById(ids).stream().filter(a -> a.getStatut() == StatutAgent.ACTIF)
                .collect(Collectors.toMap(Agent::getId, Function.identity()));
    }

    private PermisChauffeur gere(Long id) {
        parc.exigerGestion();
        return depot.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Permis introuvable."));
    }

    /** Contrôle les dates et reporte la saisie sur le permis. */
    private void remplir(PermisChauffeur p, SaisiePermis s) {
        p.setNumero(Saisies.obligatoire(s.numero(), 50, "Numéro du permis"));
        p.setCategorie(Saisies.texte(s.categorie(), 50, "Catégorie"));
        LocalDate fin = Saisies.present(s.dateExpiration(), "Date d'expiration");
        LocalDate debut = Saisies.pasFuture(s.dateDelivrance(), droits.aujourdhui(), "Date de délivrance");
        if (debut != null && !fin.isAfter(debut)) {
            throw new ErreurMetier("DATES_INVALIDES", "L'expiration doit suivre la délivrance.");
        }
        p.setDateDelivrance(debut);
        p.setDateExpiration(fin);
        p.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
    }

    /** Permis prêt à afficher, avec son état : expiré, proche ou à venir. */
    private Permis vue(PermisChauffeur p, Agent a) {
        LocalDate jour = droits.aujourdhui();
        LocalDate fin = p.getDateExpiration();
        return new Permis(p.getId(), a.getId(), a.getNomComplet(), p.getNumero(), p.getCategorie(), p.getDateDelivrance(), fin,
                p.getObservations(), fin.isBefore(jour) ? EcheanceVehicules.Etat.DEPASSEE
                : !fin.isAfter(jour.plusDays(parc.parametres().getEcheanceJours())) ? EcheanceVehicules.Etat.PROCHE
                : EcheanceVehicules.Etat.A_VENIR, p.getVersion());
    }

    /** Valeurs du permis gardées au journal d'audit. */
    private static Map<String, Object> etat(PermisChauffeur p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("agent_id", p.getAgentId());
        m.put("numero", p.getNumero());
        m.put("categorie", p.getCategorie());
        m.put("date_delivrance", Objects.toString(p.getDateDelivrance(), null));
        m.put("date_expiration", p.getDateExpiration().toString());
        return m;
    }

    private void tracer(ActionAudit action, String resume, PermisChauffeur p, Map<String, Object> avant, Map<String, Object> apres) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume).entite("permis_chauffeur", p.getId())
                .avant(avant).apres(apres).construire());
    }
}
