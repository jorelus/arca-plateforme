package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.Sanction;
import ht.arca.plateforme.rh.domaine.TypeSanction;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/** Durées des sanctions et effacement du blâme (décret du 17 mai 2005, art. 188 et 189). */
final class ReglesDiscipline {

    private static final int ANNEES_EFFACEMENT = 3;

    private ReglesDiscipline() {
    }

    /** Vérifie la durée selon la sanction, dans les limites de l'art. 188 du décret. */
    static void verifierDuree(DisciplineService.Saisie s) {
        switch (s.type()) {
            case RETENUE_TRAITEMENT -> {
                if (s.joursRetenus() == null || s.joursRetenus() < 1 || s.joursRetenus() > 5) {
                    throw new ErreurMetier("DUREE_DEPASSEE",
                            "La retenue va de un à cinq trentièmes du traitement (art. 188).");
                }
            }
            case SUSPENSION_SEMAINE -> {
                exigerDates(s);
                if (!s.dateFin().equals(s.dateDebut().plusDays(6))) {
                    throw new ErreurMetier("DUREE_DEPASSEE", "Cette suspension dure une semaine (art. 188) : elle finit le "
                            + Textes.dateFr(s.dateDebut().plusDays(6)) + ".");
                }
            }
            case SUSPENSION_LONGUE -> {
                exigerDates(s);
                LocalDate auPlusTot = s.dateDebut().plusMonths(1).minusDays(1);
                LocalDate auPlusTard = s.dateDebut().plusMonths(3).minusDays(1);
                if (s.dateFin().isBefore(auPlusTot) || s.dateFin().isAfter(auPlusTard)) {
                    throw new ErreurMetier("DUREE_DEPASSEE",
                            "Cette suspension dure de un à trois mois (art. 188) : elle finit entre le "
                                    + Textes.dateFr(auPlusTot) + " et le " + Textes.dateFr(auPlusTard) + ".");
                }
            }
            default -> { }
        }
    }

    private static void exigerDates(DisciplineService.Saisie s) {
        if (s.dateDebut() == null || s.dateFin() == null) {
            throw new ErreurMetier("DATES_OBLIGATOIRES", "Indiquez le début et la fin de la suspension.");
        }
    }

    /**
     * Date d'effacement d'un blâme : trois ans après la décision, si aucune sanction n'est intervenue pendant
     * cette période ({@code disponibilites} : dates des mises en disponibilité d'office, tenues dans la
     * carrière). Null pour les autres sanctions et pour un blâme suivi d'une sanction : ils restent inscrits.
     */
    static LocalDate effacement(Sanction s, List<Sanction> toutes, Collection<LocalDate> disponibilites) {
        if (s.getType() != TypeSanction.BLAME) {
            return null;
        }
        LocalDate terme = s.getDateDecision().plusYears(ANNEES_EFFACEMENT);
        boolean suivi = Stream.concat(
                        toutes.stream().filter(x -> x != s).map(Sanction::getDateDecision), disponibilites.stream())
                .anyMatch(d -> !d.isBefore(s.getDateDecision()) && d.isBefore(terme));
        return suivi ? null : terme;
    }
}
