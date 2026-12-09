package ht.arca.plateforme.stock.domaine;

/** Nature d'un inventaire. */
public enum NatureInventaire {
    /** Inventaire périodique : chaque écart doit être justifié (STK-05). */
    PERIODIQUE,
    /** Reprise de l'inventaire initial, avant la mise en service (STK-06). */
    REPRISE
}
