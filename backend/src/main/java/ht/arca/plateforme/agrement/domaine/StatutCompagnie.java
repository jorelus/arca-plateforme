package ht.arca.plateforme.agrement.domaine;

/**
 * Statut d'une compagnie au registre. Suspendue et retirée suivent une décision de
 * l'administration (D-26) ; le nom reste indisponible. Annulée = fiche saisie par erreur,
 * seul cas où le nom redevient libre.
 */
public enum StatutCompagnie {
    AGREEE, SUSPENDUE, RETIREE, ANNULEE
}
