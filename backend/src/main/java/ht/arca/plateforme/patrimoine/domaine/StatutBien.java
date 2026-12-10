package ht.arca.plateforme.patrimoine.domaine;

/** État d'un bien. Qu'il soit affecté ou non se lit dans ses affectations. */
public enum StatutBien {
    EN_SERVICE,
    EN_REPARATION,
    /** Sorti de l'usage sur décision ; reste à l'inventaire et ne peut plus être affecté (RG-24). */
    REFORME
}
