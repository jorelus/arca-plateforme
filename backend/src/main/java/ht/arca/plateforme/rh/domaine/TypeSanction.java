package ht.arca.plateforme.rh.domaine;

/**
 * Sanctions disciplinaires inscrites au dossier (décret du 17 mai 2005, art. 188). L'avertissement n'y est
 * pas : seul le blâme est inscrit dans le premier groupe (art. 189). La mise en disponibilité d'office
 * s'enregistre dans la carrière ({@link MotifDisponibilite#DISCIPLINE}).
 */
public enum TypeSanction {
    /** Effacé après trois ans sans autre sanction (art. 189). */
    BLAME,
    /** De un à cinq trentièmes du traitement. */
    RETENUE_TRAITEMENT,
    SUSPENSION_SEMAINE,
    ABAISSEMENT_ECHELON,
    /** De un à trois mois, avec retenue de salaire. */
    SUSPENSION_LONGUE,
    RETROGRADATION,
    REVOCATION,
    /** Sanction d'un contractuel, prévue par son contrat (art. 187). */
    PREVUE_AU_CONTRAT
}
