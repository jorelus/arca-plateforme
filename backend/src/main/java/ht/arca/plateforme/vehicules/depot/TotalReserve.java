package ht.arca.plateforme.vehicules.depot;

import java.math.BigDecimal;

/** Somme de gallons et de montants ; vide (null) quand il n'y a aucune ligne. */
public record TotalReserve(BigDecimal gallons, BigDecimal montant) {
}
