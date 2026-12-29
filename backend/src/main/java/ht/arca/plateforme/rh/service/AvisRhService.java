package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Avis quotidiens à la RH : à 7 h, agents qui reprennent le travail après un congé et anniversaires du jour
 * (Orelus, 12 déc.) ; à 10 h, échéances du personnel : contrat, stage, position, retraite (Orelus, 29 déc.).
 * Les destinataires sont les gestionnaires RH dont la portée couvre l'affectation de l'agent ; chaque avis part
 * une seule fois.
 */
@Service
public class AvisRhService {

    private static final Logger LOG = LoggerFactory.getLogger(AvisRhService.class);

    private final DemandeCongeDepot conges;
    private final AgentDepot agents;
    private final EcheancesRhService echeances;
    private final TitulairesRequetes titulaires;
    private final NotificationService notifications;
    private final JdbcClient jdbc;
    private final Clock horloge;
    private final DroitsService droits;
    private final OrganigrammeService organigramme;

    public AvisRhService(DemandeCongeDepot conges, AgentDepot agents, EcheancesRhService echeances,
                         TitulairesRequetes titulaires, NotificationService notifications, JdbcClient jdbc, Clock horloge,
                         DroitsService droits, OrganigrammeService organigramme) {
        this.droits = droits;
        this.organigramme = organigramme;
        this.conges = conges;
        this.agents = agents;
        this.echeances = echeances;
        this.titulaires = titulaires;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    /** Envoie les avis du jour (retours de congé et anniversaires), chacun une seule fois, et renvoie leur nombre. */
    @Scheduled(cron = "${arca.rh.avis-planification:0 0 7 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public int aviser() {
        LocalDate jour = LocalDate.now(horloge);
        int envoyes = 0;
        for (DemandeConge d : conges.findByStatutAndDateReprise(StatutConge.ACCORDEE, jour)) {
            Agent a = agents.findById(d.getAgentId()).orElse(null);
            if (a == null || a.getStatut() != StatutAgent.ACTIF || !noter("RETOUR_CONGE", d.getId(), jour)) {
                continue;
            }
            String titre = "Retour de congé : " + nom(a);
            String message = nom(a) + " reprend le travail aujourd'hui ("
                    + d.getType().getLibelle().toLowerCase(java.util.Locale.ROOT)
                    + " du " + Textes.dateFr(d.getDateDebut()) + " au " + Textes.dateFr(d.getDateFin()) + ").";
            List<Long> rh = destinataires(a, jour);
            notifications.notifierTous(rh, Module.RH, "RETOUR_CONGE", titre, message, "/rh/personnel/" + a.getId());
            // Le supérieur n'ouvre pas le dossier du personnel : son avis mène à la demande de congé.
            notifications.notifierTous(superieurs(a).stream().filter(id -> !rh.contains(id)).toList(),
                    Module.RH, "RETOUR_CONGE", titre, message, "/rh/conges/" + d.getId());
            envoyes++;
        }
        for (Agent a : agents.enActivite(true, List.of(-1L))) {
            if (a.getStatut() != StatutAgent.ACTIF || !estSonAnniversaire(a.getDateNaissance(), jour)
                    || !noter("ANNIVERSAIRE", a.getId(), jour)) {
                continue;
            }
            notifications.notifierTous(destinataires(a, jour), Module.RH, "ANNIVERSAIRE",
                    "Anniversaire : " + nom(a),
                    nom(a) + " fête son anniversaire aujourd'hui.",
                    "/rh/personnel/" + a.getId());
            envoyes++;
        }
        if (envoyes > 0) {
            LOG.info("RH : {} avis du jour envoyé(s).", envoyes);
        }
        return envoyes;
    }

    /** Envoie les avis d'échéance (contrat, stage, position, retraite), chacun une seule fois, et renvoie leur nombre. */
    @Scheduled(cron = "${arca.rh.echeances-planification:0 0 10 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public int aviserEcheances() {
        LocalDate jour = LocalDate.now(horloge);
        int envoyes = 0;
        for (EcheancesRhService.Echeance e : echeances.aSuivre(agents.enActivite(true, List.of(-1L)), jour)) {
            envoyes += aviser(e, jour) ? 1 : 0;
        }
        if (envoyes > 0) {
            LOG.info("RH : {} avis d'échéance envoyé(s).", envoyes);
        }
        return envoyes;
    }

    /**
     * Un avis à l'approche, un autre une fois la date passée. La date de l'échéance sert de clé : si la RH la
     * repousse (contrat renouvelé), la nouvelle date sera annoncée à son tour.
     */
    private boolean aviser(EcheancesRhService.Echeance e, LocalDate jour) {
        boolean depassee = e.depassee(jour);
        String type = e.nature().name() + (depassee ? "_DEPASSEE" : "");
        if (!noter(type, e.objetId(), e.date())) {
            return false;
        }
        Agent a = e.agent();
        notifications.notifierTous(destinataires(a, jour), Module.RH, type,
                e.nature().libelle() + (depassee ? " dépassée : " : " : ") + nom(a),
                "Échéance " + (depassee ? "dépassée depuis le " : "le ") + Textes.dateFr(e.date()) + ". " + e.conseil(),
                "/rh/personnel/" + a.getId());
        return true;
    }

    /** Né un 29 février : fêté le 28 les années non bissextiles. */
    public static boolean estSonAnniversaire(LocalDate naissance, LocalDate jour) {
        if (naissance == null) {
            return false;
        }
        MonthDay n = MonthDay.from(naissance);
        if (n.equals(MonthDay.of(2, 29)) && !jour.isLeapYear()) {
            n = MonthDay.of(2, 28);
        }
        return n.equals(MonthDay.from(jour));
    }

    private List<Long> destinataires(Agent a, LocalDate jour) {
        return titulaires.titulaires(PermissionsRh.DOSSIER_LIRE, a.getDirectionId(), jour).stream()
                .filter(id -> !id.equals(a.getUtilisateurId())).toList();
    }

    /**
     * Supérieur à prévenir d'un retour de congé (Orelus, 28 déc.) : le chef de service de l'agent, ou son directeur
     * s'il n'a pas de chef de service ou s'il l'est lui-même. Ce sont ceux qui donnent leur avis sur ses congés.
     * Pour un directeur, personne d'autre que la RH.
     */
    private List<Long> superieurs(Agent a) {
        List<Long> chefs = droits.titulaires(PermissionsRh.CONGE_AVIS_SERVICE, a.getDirectionId());
        if (!chefs.isEmpty() && !chefs.contains(a.getUtilisateurId())) {
            return chefs;
        }
        List<Long> directeurs = organigramme.entiteDeRangDirection(a.getDirectionId())
                .map(d -> droits.titulaires(PermissionsRh.CONGE_AVIS_DIRECTION, d.getId())).orElse(List.of());
        return directeurs.contains(a.getUtilisateurId()) ? List.of() : directeurs;
    }

    private boolean noter(String nature, Long objetId, LocalDate jour) {
        return jdbc.sql("INSERT INTO rh.avis_envoye (nature, objet_id, jour) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                .params(nature, objetId, jour).update() == 1;
    }

    private static String nom(Agent a) {
        return a.getPrenom() + " " + a.getNom();
    }
}
