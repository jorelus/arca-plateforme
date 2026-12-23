package ht.arca.plateforme.vehicules.domaine;

/** Ce qui s'est passé à une étape d'une demande de réparation. */
public enum NatureEtapeReparation {
    DEMANDE, MODIFICATION, DEVIS, ACCORD_LOGISTIQUE, ACCORD_DAB, ACCORD_DG, RESERVE, FIN_RESERVE, REVISION, REFUS, ENTREE_GARAGE, RETOUR,
    ANNULATION
}
