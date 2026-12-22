package ht.arca.plateforme.rh.domaine;

/** Événement de la carrière d'un agent (décret du 17 mai 2005). */
public enum TypeEvenementCarriere {
    /** Art. 62 et 63. */
    PROLONGATION_STAGE,
    /** Fin de stage et nomination dans un grade (art. 64). */
    TITULARISATION,
    PROMOTION,
    /** Art. 127 à 134. */
    DETACHEMENT,
    /** Art. 135 à 143. */
    DISPONIBILITE,
    /** Retour après un détachement ou une disponibilité. */
    REINTEGRATION;

    /** Position statutaire hors de l'activité (art. 102) : l'agent n'est plus à son poste. */
    public boolean estPosition() {
        return this == DETACHEMENT || this == DISPONIBILITE;
    }
}
