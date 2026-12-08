package ht.arca.plateforme.stock.domaine;

/** Cycle d'une demande de fournitures (STK-03, D-31). */
public enum StatutDemande {
    /** En attente du chef de service. */
    SOUMISE,
    /** Validée par le chef de service, en attente du directeur. */
    VALIDEE_CHEF,
    /** Validée par le directeur : le gestionnaire peut la servir (RG-15). */
    VALIDEE,
    PARTIELLEMENT_SERVIE,
    SERVIE,
    /** Servie en partie, puis close par le gestionnaire : le reste ne sera pas servi. */
    CLOTUREE,
    REFUSEE,
    ANNULEE;

    public boolean aServir() {
        return this == VALIDEE || this == PARTIELLEMENT_SERVIE;
    }
}
