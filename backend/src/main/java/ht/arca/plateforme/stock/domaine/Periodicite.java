package ht.arca.plateforme.stock.domaine;

import java.time.LocalDate;
import java.time.temporal.IsoFields;

/** Rythme d'une dotation (D-50). */
public enum Periodicite {
    HEBDOMADAIRE, MENSUELLE;

    /** Période qui contient le jour : « 2026-12 » pour un mois, « 2026-S50 » pour une semaine ISO. */
    public String periode(LocalDate jour) {
        return switch (this) {
            case MENSUELLE -> String.format("%d-%02d", jour.getYear(), jour.getMonthValue());
            case HEBDOMADAIRE -> String.format("%d-S%02d", jour.get(IsoFields.WEEK_BASED_YEAR),
                    jour.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
        };
    }
}
