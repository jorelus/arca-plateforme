package ht.arca.plateforme.vehicules.domaine;

/** Ce qu'une facture du parc prouve. {@code PLEIN} : carburant d'un véhicule payé sans bons.
 * {@code RESERVE} : achat de carburant en gros. La facture d'une réparation est jointe à sa demande. */
public enum NatureAchat {
    VEHICULE, BONS, PLEIN, RESERVE, GENERATRICE, ENTRETIEN, REPARATION, PIECE, PAPIER, ACCIDENT
}
