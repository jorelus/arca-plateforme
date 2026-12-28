package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.domaine.EtatPret;
import ht.arca.plateforme.rh.domaine.Pret;
import ht.arca.plateforme.rh.domaine.TypePret;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;

/**
 * Suivi du remboursement d'un prêt (Orelus, 22 déc.). Un prêt interne est sans intérêt : le solde baisse d'une
 * mensualité par mois écoulé, retenue sur le salaire. Les intérêts d'un prêt à la banque sont à la discrétion de
 * celle-ci : SIGA ne calcule rien et montre seulement le solde relevé.
 */
public final class ReglesPret {

    private ReglesPret() {
    }

    /** {@code solde} et {@code fin} sont nuls quand il manque une donnée pour les calculer. */
    public record Suivi(BigDecimal solde, LocalDate fin) {
    }

    /**
     * Solde restant et fin prévue d'un prêt à une date. Pour un prêt interne, on déduit une mensualité par mois
     * écoulé depuis le dernier relevé ou, à défaut, depuis le prêt.
     */
    public static Suivi au(LocalDate jour, Pret p) {
        if (p.getRembourseLe() != null) {
            return new Suivi(BigDecimal.ZERO, p.getRembourseLe());
        }
        if (p.getType() == TypePret.BANQUE) {
            return new Suivi(p.getSoldeReleve(), p.getDateFin());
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

    /** Retenue du mois sur le salaire : la mensualité d'un prêt interne accordé, sans dépasser le solde. */
    public static BigDecimal retenue(LocalDate jour, Pret p) {
        if (p.getType() != TypePret.INTERNE || p.getEtat() != EtatPret.ACCORDE || p.getRembourseLe() != null
                || p.getMensualite() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal solde = au(jour, p).solde();
        return solde == null ? p.getMensualite() : p.getMensualite().min(solde);
    }

    public static BigDecimal retenues(LocalDate jour, Collection<Pret> prets) {
        return prets.stream().map(p -> retenue(jour, p)).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
