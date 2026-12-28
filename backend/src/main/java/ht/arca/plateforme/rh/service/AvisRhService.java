package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.NotificationService;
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
 * Avis du matin à la RH (Orelus, 12 déc.) : agents qui reprennent le travail après un congé, et
 * anniversaires du jour. Les destinataires sont les gestionnaires RH dont la portée couvre
 * l'affectation de l'agent ; chaque avis part une seule fois par jour.
 */
@Service
public class AvisRhService {

    private static final Logger LOG = LoggerFactory.getLogger(AvisRhService.class);

    private final DemandeCongeDepot conges;
    private final AgentDepot agents;
    private final TitulairesRequetes titulaires;
    private final NotificationService notifications;
    private final JdbcClient jdbc;
    private final Clock horloge;

    public AvisRhService(DemandeCongeDepot conges, AgentDepot agents, TitulairesRequetes titulaires,
                         NotificationService notifications, JdbcClient jdbc, Clock horloge) {
        this.conges = conges;
        this.agents = agents;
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
            notifications.notifierTous(destinataires(a, jour), Module.RH, "RETOUR_CONGE",
                    "Retour de congé : " + nom(a),
                    nom(a) + " reprend le travail aujourd'hui (" + d.getType().getLibelle().toLowerCase(java.util.Locale.ROOT)
                            + " du " + Textes.dateFr(d.getDateDebut()) + " au " + Textes.dateFr(d.getDateFin()) + ").",
                    "/rh/personnel/" + a.getId());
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

    private boolean noter(String nature, Long objetId, LocalDate jour) {
        return jdbc.sql("INSERT INTO rh.avis_envoye (nature, objet_id, jour) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                .params(nature, objetId, jour).update() == 1;
    }

    private static String nom(Agent a) {
        return a.getPrenom() + " " + a.getNom();
    }
}
