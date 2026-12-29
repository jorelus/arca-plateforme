package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.MotifDepart;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.CompteService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.socle.service.Permissions;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Départ d'un agent (processus 4.3, RG-26). Le gestionnaire RH ouvre le départ (date, motif) ; la
 * plateforme liste les biens encore affectés à l'agent ; le départ n'est clôturé qu'une fois la
 * liste vide. À la clôture, ou dès le lendemain de la date de départ si le dossier n'est pas encore clôturé, les
 * administrateurs sont prévenus de désactiver le compte de l'agent ; il reste sur leur accueil tant que ce n'est
 * pas fait (séparation des rôles : RH ne touche pas aux comptes).
 */
@Service
public class DepartService {

    private final DossierService dossiers;
    private final ProtectionService protection;
    private final List<BiensAffectes> sources;
    private final DroitsService droits;
    private final AttributionRoleDepot attributions;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;
    private final AgentDepot agents;
    private final CompteService comptes;
    private final CloisonnementService cloisonnement;
    private final JdbcClient jdbc;

    public DepartService(DossierService dossiers, ProtectionService protection, List<BiensAffectes> sources, DroitsService droits,
                         AttributionRoleDepot attributions, NotificationService notifications, JournalAudit audit, Clock horloge,
                         AgentDepot agents, CompteService comptes, CloisonnementService cloisonnement, JdbcClient jdbc) {
        this.agents = agents;
        this.comptes = comptes;
        this.cloisonnement = cloisonnement;
        this.jdbc = jdbc;
        this.dossiers = dossiers;
        this.protection = protection;
        this.sources = sources;
        this.droits = droits;
        this.attributions = attributions;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** Ouvre le départ d'un agent en activité ; la clôture ne vient qu'après la restitution des biens. */
    @Transactional
    public Agent ouvrir(Long agentId, LocalDate date, MotifDepart motif, String observations) {
        Agent a = dossiers.gerable(agentId);
        if (a.getStatut() != StatutAgent.ACTIF) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "Un départ est déjà ouvert ou clôturé pour cet agent.");
        }
        if (date == null || motif == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "La date et le motif du départ sont obligatoires.");
        }
        if (date.isBefore(a.getDateEntree())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Le départ ne peut pas précéder la date d'entrée.");
        }
        if (motif == MotifDepart.RETRAITE) {
            protection.verifierDepart(a, date);
        }
        a.setStatut(StatutAgent.DEPART_EN_COURS);
        a.setDateDepart(date);
        a.setMotifDepart(motif);
        a.setObservationsDepart(Textes.nettoyer(observations));
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Ouverture du départ de l'agent " + a.getMatricule())
                .entite("agent", a.getId())
                .apres(Map.of("date_depart", date.toString(), "motif", motif.name()))
                .construire());
        return a;
    }

    /** Annule un départ en cours : l'agent redevient actif. */
    @Transactional
    public Agent annuler(Long agentId) {
        Agent a = dossiers.gerable(agentId);
        if (a.getStatut() != StatutAgent.DEPART_EN_COURS) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "Aucun départ en cours pour cet agent.");
        }
        a.setStatut(StatutAgent.ACTIF);
        a.setDateDepart(null);
        a.setMotifDepart(null);
        a.setObservationsDepart(null);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.ANNULATION,
                        "Annulation du départ de l'agent " + a.getMatricule())
                .entite("agent", a.getId())
                .construire());
        return a;
    }

    /** Biens encore affectés à l'agent, tous modules confondus (INF-08). */
    @Transactional(readOnly = true)
    public List<BiensAffectes.Bien> biensARestituer(Long agentId) {
        Agent a = dossiers.gerable(agentId);
        return biens(a);
    }

    /** Clôture le départ ; refusé tant que l'agent a encore des biens à rendre (RG-26). */
    @Transactional
    public Agent cloturer(Long agentId) {
        Agent a = dossiers.gerable(agentId);
        if (a.getStatut() != StatutAgent.DEPART_EN_COURS) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "Ouvrez d'abord le départ de l'agent.");
        }
        List<BiensAffectes.Bien> restants = biens(a);
        if (!restants.isEmpty()) {
            throw new ErreurMetier("BIENS_NON_RESTITUES", restants.size()
                    + " bien(s) encore affecté(s) à l'agent : le départ ne peut être clôturé qu'après leur "
                    + "restitution ou leur réaffectation (RG-26).");
        }
        a.cloturerDepart(horloge.instant(), DossierService.connecte().id());
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Clôture du départ de l'agent " + a.getMatricule())
                .entite("agent", a.getId())
                .apres(Map.of("statut", StatutAgent.SORTI.name()))
                .construire());
        if (a.getUtilisateurId() != null) {
            prevenirAdministrateurs(a, "DEPART_CLOTURE", "Départ clôturé : compte à désactiver",
                    "Le départ de l'agent " + a.getNomComplet() + " (" + a.getMatricule() + ") est clôturé au "
                            + Textes.dateFr(a.getDateDepart()) + ".");
        }
        return a;
    }

    /**
     * Chaque matin : agents dont la date de départ est passée sans que le dossier soit clôturé (biens à rendre, par
     * exemple) et dont le compte est encore ouvert. Un seul avis par départ et par date.
     */
    @Scheduled(cron = "${arca.rh.avis-planification:0 0 7 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public int rappelerComptesOuverts() {
        int envoyes = 0;
        for (Agent a : agents.partisAvecCompteOuvert(LocalDate.now(horloge))) {
            if (a.getStatut() != StatutAgent.DEPART_EN_COURS || !noter(a)) {
                continue; // la clôture a déjà prévenu les administrateurs
            }
            prevenirAdministrateurs(a, "DEPART_ECHU", "Agent parti : compte encore ouvert",
                    a.getNomComplet() + " (" + a.getMatricule() + ") a quitté l'ARCA le "
                            + Textes.dateFr(a.getDateDepart()) + " ; son dossier n'est pas encore clôturé.");
            envoyes++;
        }
        return envoyes;
    }

    /** Agents partis dont le compte reste à désactiver, parmi ceux que l'administrateur connecté gère. */
    @Transactional(readOnly = true)
    public List<Agent> comptesADesactiver() {
        Perimetre p = cloisonnement.perimetre(Permissions.UTILISATEUR_GERER);
        return agents.partisAvecCompteOuvert(LocalDate.now(horloge)).stream()
                .filter(a -> p.couvre(a.getDirectionId())).toList();
    }

    private void prevenirAdministrateurs(Agent a, String type, String titre, String constat) {
        List<String> dirigees = comptes.entitesDirigees(a.getUtilisateurId());
        notifications.notifierTous(attributions.titulairesActifs(Permissions.ROLE_ADMIN, droits.aujourdhui()).stream()
                        .filter(id -> !id.equals(a.getUtilisateurId())).toList(),
                Module.RH, type, titre,
                constat + " Désactivez son compte sur la plateforme : ses rôles seront retirés avec lui."
                        + (dirigees.isEmpty() ? "" : " Il reste à remplacer dans l'organigramme : responsable de "
                                + String.join(", ", dirigees) + "."),
                "/administration/comptes/" + a.getUtilisateurId());
    }

    private boolean noter(Agent a) {
        return jdbc.sql("INSERT INTO rh.avis_envoye (nature, objet_id, jour) VALUES ('DEPART_ECHU', ?, ?) ON CONFLICT DO NOTHING")
                .params(a.getId(), a.getDateDepart()).update() == 1;
    }

    private List<BiensAffectes.Bien> biens(Agent a) {
        List<BiensAffectes.Bien> tous = new ArrayList<>();
        sources.forEach(s -> tous.addAll(s.aRestituer(a.getId(), a.getUtilisateurId())));
        return tous;
    }
}
