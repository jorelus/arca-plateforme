package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import ht.arca.plateforme.rh.domaine.ProtectionSociale;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeEvenementCarriere;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * Droit à la pension civile de retraite (décret du 9 octobre 2015, Le Moniteur n° 205) : 58 ans ET soixante mois
 * cotisés (art. 4), pour les fonctionnaires et les contractuels (art. 2 et 5) ; rente anticipée dès 55 ans, au choix
 * de l'agent (art. 2, 12). Le montant n'est pas calculé : il ne relève pas de l'ARCA (Orelus, 29 déc. 2026).
 */
public final class ReglesRetraite {

    static final int AGE_NORMAL = 58;
    static final int AGE_ANTICIPE = 55;
    static final int MOIS_COTISES = 60;

    private ReglesRetraite() {
    }

    /**
     * {@code concerne} : faux pour un stagiaire ou un consultant, sans aucune date. {@code anticipeeLe} et
     * {@code normaleLe} réunissent l'âge et les soixante mois ; nulles sans date de naissance.
     */
    public record Echeances(boolean concerne, LocalDate anticipeeLe, LocalDate normaleLe, LocalDate age58Le,
                            LocalDate soixanteMoisLe, int moisCotises) {
    }

    /**
     * Les mois cotisés sont présumés depuis l'entrée à l'ARCA, plus ceux d'une autre institution, moins les mois sans
     * cotisation et les disponibilités (l'agent y perd ses droits à la retraite : décret du 17 mai 2005, art. 135).
     */
    public static Echeances de(Agent a, ProtectionSociale p, List<EvenementCarriere> carriere, LocalDate jour) {
        return de(a, p == null ? null : p.getMoisCotisesAilleurs(), p == null ? null : p.getMoisSansCotisation(),
                carriere, jour);
    }

    static Echeances de(Agent a, Integer ailleurs, Integer sansCotisation, List<EvenementCarriere> carriere,
                        LocalDate jour) {
        if (a.getStatutEmploi() != StatutEmploi.FONCTIONNAIRE && a.getStatutEmploi() != StatutEmploi.CONTRACTUEL) {
            return new Echeances(false, null, null, null, null, 0);
        }
        int correction = (ailleurs == null ? 0 : ailleurs) - (sansCotisation == null ? 0 : sansCotisation);
        LocalDate soixante = a.getDateEntree().plusMonths(Math.max(0, MOIS_COTISES - correction));
        LocalDate arret = a.getDateDepart() != null && a.getDateDepart().isBefore(jour) ? a.getDateDepart() : jour;
        long joursPerdus = 0;
        List<EvenementCarriere> disponibilites = carriere.stream()
                .filter(e -> e.getType() == TypeEvenementCarriere.DISPONIBILITE)
                .sorted(Comparator.comparing(EvenementCarriere::getDateEffet)).toList();
        for (EvenementCarriere d : disponibilites) {
            LocalDate debut = d.getDateEffet().isBefore(a.getDateEntree()) ? a.getDateEntree() : d.getDateEffet();
            LocalDate fin = ReglesCarriere.finEffective(d, carriere);
            if (fin == null) {
                fin = jour.isBefore(debut) ? debut : jour; // sans terme connu : comptée jusqu'à ce jour
            }
            if (fin.isBefore(debut)) {
                continue;
            }
            if (debut.isBefore(soixante)) {
                soixante = soixante.plusDays(ChronoUnit.DAYS.between(debut, fin) + 1);
            }
            LocalDate finEcoulee = fin.isAfter(arret) ? arret : fin;
            if (!finEcoulee.isBefore(debut)) {
                joursPerdus += ChronoUnit.DAYS.between(debut, finEcoulee) + 1;
            }
        }
        long aLArca = Math.max(0, ChronoUnit.MONTHS.between(a.getDateEntree(), arret.minusDays(joursPerdus)));
        LocalDate naissance = a.getDateNaissance();
        return new Echeances(true, auPlusTard(naissance, AGE_ANTICIPE, soixante),
                auPlusTard(naissance, AGE_NORMAL, soixante),
                naissance == null ? null : naissance.plusYears(AGE_NORMAL), soixante,
                (int) Math.max(0, aLArca + correction));
    }

    /** La plus tardive des deux dates : l'âge atteint et les soixante mois cotisés. */
    private static LocalDate auPlusTard(LocalDate naissance, int age, LocalDate soixanteMois) {
        if (naissance == null) {
            return null;
        }
        LocalDate anniversaire = naissance.plusYears(age);
        return anniversaire.isAfter(soixanteMois) ? anniversaire : soixanteMois;
    }
}
