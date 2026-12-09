package ht.arca.plateforme.stock.domaine;

/** Cycle d'une demande de fournitures (STK-03, D-31, D-43). */
public enum StatutDemande {
    /** En attente du chef de service. */
    SOUMISE,
    /** Validée par le chef de service, en attente du directeur. */
    VALIDEE_CHEF,
    /**
     * Validée par le directeur de la direction demandeuse ; le magasin relève d'une autre direction,
     * dont le directeur donne la validation finale (D-43).
     */
    VALIDEE_DIRECTION,
    /** Validation finale acquise : le gestionnaire peut la servir (RG-15). */
    VALIDEE,
    PARTIELLEMENT_SERVIE,
    SERVIE,
    /** Servie en partie, puis close par le gestionnaire : le reste ne sera pas servi. */
    CLOTUREE,
    REFUSEE,
    ANNULEE;

    /** En attente d'une validation (chef, directeur ou validation finale). */
    public boolean enValidation() {
        return this == SOUMISE || this == VALIDEE_CHEF || this == VALIDEE_DIRECTION;
    }

    /** Le demandeur peut encore l'annuler : rien n'a été servi. */
    public boolean annulable() {
        return enValidation() || this == VALIDEE;
    }

    public boolean aServir() {
        return this == VALIDEE || this == PARTIELLEMENT_SERVIE;
    }
}
