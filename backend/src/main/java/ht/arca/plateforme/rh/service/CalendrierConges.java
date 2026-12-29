package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.JourFerieDepot;
import ht.arca.plateforme.rh.domaine.JourFerie;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Jours ouvrables (du lundi au vendredi, hors jours fériés), date de reprise et exercice des congés.
 * L'exercice commence à {@code arca.rh.debut-exercice} (MM-JJ) ; il porte le numéro de l'année où il
 * commence : avec un début au 1er octobre, l'exercice 2026 va du 1er octobre 2026 au 30 septembre 2027.
 */
@Component
public class CalendrierConges {

    private final JourFerieDepot feries;
    private final MonthDay debutExercice;
    /** Date fixe d'ouverture des jours de l'exercice ; null = date anniversaire de l'entrée en service. */
    private final MonthDay ouvertureConges;

    public CalendrierConges(JourFerieDepot feries, @Value("${arca.rh.debut-exercice:10-01}") String debutExercice,
                            @Value("${arca.rh.ouverture-conges:ANNIVERSAIRE}") String ouvertureConges) {
        this.feries = feries;
        this.debutExercice = MonthDay.parse("--" + debutExercice);
        this.ouvertureConges = "ANNIVERSAIRE".equalsIgnoreCase(ouvertureConges.trim()) ? null
                : MonthDay.parse("--" + ouvertureConges.trim());
    }

    /**
     * Premier jour où les jours de congé annuel de l'exercice sont utilisables pour un agent entré en
     * service le {@code dateEntree} ; avant, seul le report de l'exercice passé l'est. Par défaut, la
     * date anniversaire de son entrée qui tombe dans l'exercice, et jamais moins d'un an après
     * l'entrée (Code du travail, art. 123 : congé « après une année de service »).
     */
    public LocalDate ouverture(int exercice, LocalDate dateEntree) {
        LocalDate debut = debutExercice(exercice);
        LocalDate d;
        if (ouvertureConges != null) {
            d = ouvertureConges.atYear(exercice);
            d = d.isBefore(debut) ? ouvertureConges.atYear(exercice + 1) : d;
        } else if (dateEntree == null) {
            d = debut;
        } else {
            d = MonthDay.from(dateEntree).atYear(exercice);
            d = d.isBefore(debut) ? MonthDay.from(dateEntree).atYear(exercice + 1) : d;
        }
        if (dateEntree != null && d.isBefore(dateEntree.plusYears(1))) {
            d = dateEntree.plusYears(1);
        }
        return d;
    }

    /**
     * Ouverture des jours de l'exercice pour un agent contractuel : il a droit au congé dès le
     * troisième mois après la signature de son contrat (règle ARCA, Orelus 16 déc. 2026) : date du
     * contrat (à défaut, d'entrée en service) plus trois mois, et au plus tôt le début de l'exercice.
     */
    public LocalDate ouvertureContractuel(int exercice, LocalDate dateContrat) {
        LocalDate debut = debutExercice(exercice);
        if (dateContrat == null) {
            return debut;
        }
        LocalDate d = dateContrat.plusMonths(3);
        return d.isBefore(debut) ? debut : d;
    }

    /** Dernier jour de l'exercice. */
    public LocalDate finExercice(int exercice) {
        return debutExercice(exercice + 1).minusDays(1);
    }

    /** Nombre de jours ouvrables entre deux dates incluses, sans les week-ends ni les jours fériés. */
    public int joursOuvrables(LocalDate debut, LocalDate fin) {
        Set<LocalDate> f = feries(debut, fin);
        int n = 0;
        for (LocalDate d = debut; !d.isAfter(fin); d = d.plusDays(1)) {
            if (ouvrable(d, f)) {
                n++;
            }
        }
        return n;
    }

    /** Week-ends et jours fériés de la période, dates incluses. */
    public List<LocalDate> joursNonOuvrables(LocalDate debut, LocalDate fin) {
        Set<LocalDate> f = feries(debut, fin);
        return debut.datesUntil(fin.plusDays(1)).filter(d -> !ouvrable(d, f)).toList();
    }

    /** Premier jour ouvrable après la fin du congé. */
    public LocalDate dateReprise(LocalDate fin) {
        Set<LocalDate> f = feries(fin, fin.plusDays(30));
        LocalDate d = fin.plusDays(1);
        while (!ouvrable(d, f)) {
            d = d.plusDays(1);
        }
        return d;
    }

    /**
     * Congé à cheval sur deux exercices (Orelus, 21 déc. 2026 : SIGA doit le mentionner) : jours
     * ouvrables de chaque exercice. Ici selon le calendrier ; dans une demande, selon l'imputation.
     */
    public record Chevauchement(String exerciceDebut, int joursExerciceDebut, String exerciceSuivant,
                                int joursExerciceSuivant) {
    }

    /** {@code null} si le congé tient dans un seul exercice. */
    public Chevauchement chevauchement(LocalDate debut, LocalDate fin) {
        int ex = exercice(debut);
        if (exercice(fin) == ex) {
            return null;
        }
        LocalDate dernier = finExercice(ex);
        return new Chevauchement(libelleExercice(ex), joursOuvrables(debut, dernier), libelleExercice(ex + 1),
                joursOuvrables(dernier.plusDays(1), fin));
    }

    public int exercice(LocalDate date) {
        return MonthDay.from(date).isBefore(debutExercice) ? date.getYear() - 1 : date.getYear();
    }

    /** Premier jour de l'exercice. */
    public LocalDate debutExercice(int exercice) {
        return debutExercice.atYear(exercice);
    }

    /** Libellé de l'exercice : « 2026 » si l'exercice suit l'année civile, sinon « 2026-2027 ». */
    public String libelleExercice(int exercice) {
        return debutExercice.equals(MonthDay.of(1, 1)) ? String.valueOf(exercice) : exercice + "-" + (exercice + 1);
    }

    private Set<LocalDate> feries(LocalDate debut, LocalDate fin) {
        Set<LocalDate> s = new HashSet<>();
        feries.findByDateBetweenOrderByDateAsc(debut, fin).stream().map(JourFerie::getDate).forEach(s::add);
        return s;
    }

    private static boolean ouvrable(LocalDate d, Set<LocalDate> feries) {
        return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY && !feries.contains(d);
    }
}
