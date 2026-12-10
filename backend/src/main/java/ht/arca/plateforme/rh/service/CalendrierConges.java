package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.JourFerieDepot;
import ht.arca.plateforme.rh.domaine.JourFerie;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashSet;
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

    public CalendrierConges(JourFerieDepot feries, @Value("${arca.rh.debut-exercice:10-01}") String debutExercice) {
        this.feries = feries;
        this.debutExercice = MonthDay.parse("--" + debutExercice);
    }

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

    /** Premier jour ouvrable après la fin du congé. */
    public LocalDate dateReprise(LocalDate fin) {
        Set<LocalDate> f = feries(fin, fin.plusDays(30));
        LocalDate d = fin.plusDays(1);
        while (!ouvrable(d, f)) {
            d = d.plusDays(1);
        }
        return d;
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
