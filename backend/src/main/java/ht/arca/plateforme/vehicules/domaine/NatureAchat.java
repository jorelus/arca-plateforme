package ht.arca.plateforme.vehicules.domaine;

/** Ce qu'une facture du parc prouve. {@code PLEIN} : carburant d'un véhicule payé sans bons. La facture d'une réparation est jointe à sa demande. */
public enum NatureAchat {
    VEHICULE, BONS, PLEIN, GENERATRICE, ENTRETIEN, REPARATION, PIECE, PAPIER, ACCIDENT
}
