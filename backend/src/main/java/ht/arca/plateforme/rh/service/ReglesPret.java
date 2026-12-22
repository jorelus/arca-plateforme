package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.domaine.Pret;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Suivi du remboursement d'un prêt. Le solde du jour part du dernier relevé du prêteur, ou à défaut du montant
 * emprunté, et baisse d'une mensualité par mois écoulé. Les intérêts ne sont pas connus : un relevé saisi de
 * temps en temps recale le calcul.
 */
public final class ReglesPret {

    private ReglesPret() {
    }

    /** {@code solde} et {@code fin} sont nuls quand il manque une donnée pour les calculer. */
    public record Suivi(BigDecimal solde, LocalDate fin) {
    }

    public static Suivi au(LocalDate jour, Pret p) {
        if (p.getRembourseLe() != null) {
            return new Suivi(BigDecimal.ZERO, p.getRembourseLe());
        }
        boolean releve = p.getSoldeReleve() != null;
        BigDecimal base = releve ? p.getSoldeReleve() : p.getMontant();
        LocalDate depuis = releve ? p.getSoldeAu() : p.getDatePret();
        if (depuis == null || p.getMensualite() == null) {
            return new Suivi(releve ? base : null, p.getDateFin());
        }
        long mois = Math.max(0, ChronoUnit.MONTHS.between(depuis, jour));
        BigDecimal solde = base.subtract(p.getMensualite().multiply(BigDecimal.valueOf(mois))).max(BigDecimal.ZERO);
        long echeances = base.divide(p.getMensualite(), 0, RoundingMode.CEILING).longValueExact();
        // Une mensualité dérisoire donnerait une fin sans aucun sens : on ne l'affiche pas.
        LocalDate calculee = echeances > 1200 ? null : depuis.plusMonths(echeances);
        return new Suivi(solde, p.getDateFin() != null ? p.getDateFin() : calculee);
    }
}
