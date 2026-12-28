package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.domaine.PeriodeService;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ancienneté totale d'un agent (état de carrière du formulaire de congé) : somme des périodes de
 * service, chevauchements comptés une fois. Sans période saisie, elle court depuis la date
 * d'entrée. Une période sans fin court jusqu'à la date de référence.
 */
public record Anciennete(int annees, int mois) {

    /**
     * Calcule l'ancienneté à une date. Les périodes de service qui se chevauchent sont fusionnées, pour ne pas
     * compter deux fois les mêmes jours ; sans période, on compte depuis l'entrée.
     */
    public static Anciennete calculer(LocalDate dateEntree, LocalDate dateSortie, List<PeriodeService> periodes,
                                      LocalDate reference) {
        LocalDate fin = dateSortie != null && dateSortie.isBefore(reference) ? dateSortie : reference;
        List<LocalDate[]> intervalles = new ArrayList<>();
        if (periodes.isEmpty()) {
            intervalles.add(new LocalDate[] {dateEntree, fin});
        } else {
            for (PeriodeService p : periodes) {
                LocalDate f = p.getDateFin() == null || p.getDateFin().isAfter(fin) ? fin : p.getDateFin();
                intervalles.add(new LocalDate[] {p.getDateDebut(), f});
            }
        }
        intervalles.sort(Comparator.comparing(i -> i[0]));
        long jours = 0;
        LocalDate debutCourant = null;
        LocalDate finCourante = null;
        for (LocalDate[] i : intervalles) {
            if (i[1].isBefore(i[0])) {
                continue;
            }
            if (debutCourant == null || i[0].isAfter(finCourante.plusDays(1))) {
                if (debutCourant != null) {
                    jours += finCourante.toEpochDay() - debutCourant.toEpochDay() + 1;
                }
                debutCourant = i[0];
                finCourante = i[1];
            } else if (i[1].isAfter(finCourante)) {
                finCourante = i[1];
            }
        }
        if (debutCourant != null) {
            jours += finCourante.toEpochDay() - debutCourant.toEpochDay() + 1;
        }
        // Mois complets : on rapporte le total de jours à une date de départ fictive.
        Period p = Period.between(LocalDate.of(2000, 1, 1), LocalDate.of(2000, 1, 1).plusDays(jours));
        return new Anciennete(p.getYears(), p.getMonths());
    }

    @Override
    public String toString() {
        return annees + " an(s) et " + mois + " mois";
    }
}
