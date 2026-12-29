package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.service.PostesService.Liberation;
import ht.arca.plateforme.rh.service.PostesService.Ligne;
import ht.arca.plateforme.rh.service.PostesService.Occupant;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Avis du matin sur les postes (Orelus, 29 déc. 2026) : la direction et la RH sont prévenues quand un poste se libère
 * (départ, mutation, retraite) ; la direction l'est aussi quand un départ est annoncé.
 */
@Service
public class AvisPostesService {

    private final PostesService postes;
    private final DirectionDepot directions;
    private final TitulairesRequetes titulaires;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JdbcClient jdbc;
    private final Clock horloge;

    public AvisPostesService(PostesService postes, DirectionDepot directions, TitulairesRequetes titulaires,
                             DroitsService droits, NotificationService notifications, JdbcClient jdbc, Clock horloge) {
        this.postes = postes;
        this.directions = directions;
        this.titulaires = titulaires;
        this.droits = droits;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    /** Compare les places vacantes à celles déjà signalées, et renvoie le nombre d'avis. */
    @Scheduled(cron = "${arca.rh.avis-planification:0 0 9 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public int aviser() {
        LocalDate jour = LocalDate.now(horloge);
        int envoyes = 0;
        for (Ligne l : postes.calculer().lignes()) {
            if (l.poste() == null) {
                continue;
            }
            Long id = l.poste().getId();
            int connus = jdbc.sql("SELECT vacants_signales FROM rh.poste_prevu WHERE id = ?").param(id)
                    .query(Integer.class).single();
            if (l.vacants() != connus) {
                jdbc.sql("UPDATE rh.poste_prevu SET vacants_signales = ? WHERE id = ?").params(l.vacants(), id).update();
            }
            String poste = "« " + l.intitule() + " » (" + directions.findById(l.directionId())
                    .map(Direction::getLibelle).orElse("?") + ")";
            if (l.vacants() > connus) {
                List<Long> direction = droits.titulaires(PermissionsRh.POSTE_DEMANDER, l.directionId());
                String constat = "Le poste " + poste + " compte " + l.vacants()
                        + (l.vacants() > 1 ? " places vacantes." : " place vacante.");
                notifications.notifierTous(direction, Module.RH, "POSTE_VACANT", "Poste vacant : " + l.intitule(),
                        constat + " Vous pouvez demander à la RH de le pourvoir.", "/rh/postes?demander=" + id);
                notifications.notifierTous(titulaires.titulaires(PermissionsRh.POSTE_VERIFIER, l.directionId(), jour).stream()
                                .filter(u -> !direction.contains(u)).toList(),
                        Module.RH, "POSTE_VACANT", "Poste vacant : " + l.intitule(), constat, "/rh/postes");
                envoyes++;
            }
            if (l.bientotLibres() > 0) {
                for (Occupant o : l.occupants()) {
                    envoyes += o.libreLe() != null && annoncer(l, o, poste) ? 1 : 0;
                }
            }
        }
        return envoyes;
    }

    /**
     * Départ à venir, annoncé une fois par date à la direction (la RH le sait déjà). La date d'une retraite n'est pas
     * donnée : elle révélerait l'âge de l'agent, qui reste dans son dossier (RG-20).
     */
    private boolean annoncer(Ligne l, Occupant o, String poste) {
        List<Long> direction = droits.titulaires(PermissionsRh.POSTE_DEMANDER, l.directionId()).stream()
                .filter(u -> !u.equals(o.agent().getUtilisateurId())).toList();
        if (direction.isEmpty() || jdbc.sql("INSERT INTO rh.avis_envoye (nature, objet_id, jour) VALUES ('POSTE_A_LIBERER', ?, ?) "
                + "ON CONFLICT DO NOTHING").params(o.agent().getId(), o.libreLe()).update() == 0) {
            return false;
        }
        notifications.notifierTous(direction, Module.RH, "POSTE_A_LIBERER", "Poste bientôt libre : " + l.intitule(),
                "Une place du poste " + poste + (o.raison() == Liberation.DEPART
                        ? " se libère le " + Textes.dateFr(o.libreLe()) + "." : " devrait se libérer dans les prochains mois.")
                        + " Vous pouvez déjà demander à la RH de le pourvoir.",
                "/rh/postes?demander=" + l.poste().getId());
        return true;
    }
}
