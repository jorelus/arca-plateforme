package ht.arca.plateforme.stock.domaine;

/** Nature d'un mouvement de stock. */
public enum TypeMouvement {
    /** Livraison reçue (STK-02). */
    ENTREE,
    /** Fournitures servies sur une demande (STK-03). */
    SORTIE,
    /** Écart justifié constaté à l'inventaire (STK-05). */
    AJUSTEMENT,
    /** Quantité reprise de l'inventaire initial, avant la mise en service (STK-06). */
    REPRISE
}
