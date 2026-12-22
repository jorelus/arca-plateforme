package ht.arca.plateforme.rh.domaine;

/** Un prêt interne demandé par l'agent attend la DRH, puis le DG ou le DGA ; les autres sont accordés dès leur saisie. */
public enum EtatPret {
    /** Attend la DRH. */
    DEMANDE,
    /** Accord de la DRH donné, attend le DG ou le DGA. */
    VISE,
    ACCORDE,
    REFUSE
}
