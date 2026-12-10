package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.depot.Destinataires;
import ht.arca.plateforme.patrimoine.depot.LicenceDepot;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Licence;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Échéances des garanties et des licences (INF-04). La liste se consulte à l'écran ; chaque matin,
 * les gestionnaires concernés reçoivent une alerte par échéance qui arrive dans le délai
 * {@code arca.patrimoine.alerte-jours} (30 jours par défaut), une seule fois par échéance.
 */
@Service
public class EcheanceService {

    private static final Logger LOG = LoggerFactory.getLogger(EcheanceService.class);

    private final BienDepot biens;
    private final LicenceDepot licences;
    private final Destinataires destinataires;
    private final DroitsService droits;
    private final CloisonnementService cloisonnement;
    private final NotificationService notifications;
    private final Clock horloge;
    private final int joursAlerte;

    public EcheanceService(BienDepot biens, LicenceDepot licences, Destinataires destinataires, DroitsService droits,
                           CloisonnementService cloisonnement, NotificationService notifications, Clock horloge,
                           @Value("${arca.patrimoine.alerte-jours:30}") int joursAlerte) {
        this.biens = biens;
        this.licences = licences;
        this.destinataires = destinataires;
        this.droits = droits;
        this.cloisonnement = cloisonnement;
        this.notifications = notifications;
        this.horloge = horloge;
        this.joursAlerte = joursAlerte;
    }

    public enum Nature { GARANTIE, LICENCE }

    /** Une échéance : fin de garantie d'un bien ou expiration d'une licence. */
    public record Echeance(Nature nature, Long objetId, String reference, String libelle, LocalDate date,
                           long joursRestants) {
    }

    /** Échéances visibles par l'agent, passées comprises, jusqu'à {@code jours} jours d'ici. */
    @Transactional(readOnly = true)
    public List<Echeance> lister(Integer jours) {
        Perimetre info = cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER);
        Perimetre logi = cloisonnement.perimetre(PermissionsPatrimoine.LOGISTIQUE_GERER);
        Perimetre consult = cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER);
        if (info.estVide() && logi.estVide() && consult.estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires du patrimoine.");
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        int delai = jours == null ? joursAlerte : Math.max(0, Math.min(jours, 366));
        List<Echeance> resultat = new ArrayList<>();
        for (Bien b : biens.garantieFinissantAvant(aujourdhui.plusDays(delai))) {
            Perimetre gestion = b.getCategorie().getDomaine() == ht.arca.plateforme.patrimoine.domaine.Domaine.INFORMATIQUE ? info : logi;
            if (gestion.couvre(b.getDirectionId()) || consult.couvre(b.getDirectionId())) {
                resultat.add(echeance(b, aujourdhui));
            }
        }
        for (Licence l : licences.expirantAvant(aujourdhui.plusDays(delai))) {
            if (info.couvre(l.getDirectionId()) || consult.couvre(l.getDirectionId())) {
                resultat.add(echeance(l, aujourdhui));
            }
        }
        resultat.sort(Comparator.comparing(Echeance::date).thenComparing(Echeance::reference));
        return resultat;
    }

    /** Alerte du matin : prévient les gestionnaires des échéances proches, une fois chacune. */
    @Scheduled(cron = "${arca.patrimoine.alerte-planification:0 0 7 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public int alerter() {
        LocalDate aujourdhui = LocalDate.now(horloge);
        LocalDate limite = aujourdhui.plusDays(joursAlerte);
        int envoyees = 0;
        for (Bien b : biens.garantieFinissantAvant(limite)) {
            if (b.getFinGarantie().isBefore(aujourdhui)
                    || !destinataires.noterAlerte(Nature.GARANTIE.name(), b.getId(), b.getFinGarantie())) {
                continue;
            }
            notifications.notifierTous(gestionnaires(PermissionsPatrimoine.gerer(b.getCategorie().getDomaine()),
                            b.getDirectionId(), aujourdhui), Module.PATRIMOINE, "GARANTIE_PROCHE",
                    "Fin de garantie : " + b.getNumeroInventaire(),
                    "La garantie de " + b.getLibelle() + " finit le " + b.getFinGarantie() + ".",
                    "/patrimoine/biens/" + b.getId());
            envoyees++;
        }
        for (Licence l : licences.expirantAvant(limite)) {
            if (l.getDateExpiration().isBefore(aujourdhui)
                    || !destinataires.noterAlerte(Nature.LICENCE.name(), l.getId(), l.getDateExpiration())) {
                continue;
            }
            notifications.notifierTous(gestionnaires(PermissionsPatrimoine.INFORMATIQUE_GERER, l.getDirectionId(), aujourdhui),
                    Module.PATRIMOINE, "LICENCE_PROCHE", "Licence à renouveler : " + l.getLogiciel().getNom(),
                    "La licence " + l.getLogiciel().getNom() + (l.getReference() == null ? "" : " (" + l.getReference() + ")")
                            + " expire le " + l.getDateExpiration() + ".",
                    "/patrimoine/licences/" + l.getId());
            envoyees++;
        }
        if (envoyees > 0) {
            LOG.info("Patrimoine : {} alerte(s) d'échéance envoyée(s).", envoyees);
        }
        return envoyees;
    }

    private List<Long> gestionnaires(String permission, Long direction, LocalDate jour) {
        Set<Long> ids = new LinkedHashSet<>(droits.titulaires(permission, direction));
        ids.addAll(destinataires.pourTouteLArca(permission, jour));
        return List.copyOf(ids);
    }

    private static Echeance echeance(Bien b, LocalDate aujourdhui) {
        return new Echeance(Nature.GARANTIE, b.getId(), b.getNumeroInventaire(), b.getLibelle(), b.getFinGarantie(),
                ChronoUnit.DAYS.between(aujourdhui, b.getFinGarantie()));
    }

    private static Echeance echeance(Licence l, LocalDate aujourdhui) {
        return new Echeance(Nature.LICENCE, l.getId(), l.getReference() == null ? "Licence " + l.getId() : l.getReference(),
                l.getLogiciel().getNom(), l.getDateExpiration(), ChronoUnit.DAYS.between(aujourdhui, l.getDateExpiration()));
    }
}
