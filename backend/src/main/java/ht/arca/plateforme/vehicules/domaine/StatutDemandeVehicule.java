package ht.arca.plateforme.vehicules.domaine;

/** Cycle d'une demande de véhicule pour une mission (D-51, D-52). */
public enum StatutDemandeVehicule {
    /** En attente du directeur du demandeur. */
    SOUMISE,
    /** Validée par la direction du demandeur, en attente du directeur dont relève le parc. */
    VALIDEE_DIRECTION,
    /** Validation finale acquise : le gestionnaire du parc attribue un véhicule. */
    VALIDEE,
    /** Véhicule attribué : la mission est prévue ou en cours. */
    ATTRIBUEE,
    /** Véhicule rendu, kilométrage relevé. */
    CLOTUREE,
    REFUSEE,
    ANNULEE;

    public boolean enValidation() {
        return this == SOUMISE || this == VALIDEE_DIRECTION;
    }

    /** Le gestionnaire du parc peut (ré)attribuer un véhicule. */
    public boolean attribuable() {
        return this == VALIDEE || this == ATTRIBUEE;
    }
}
