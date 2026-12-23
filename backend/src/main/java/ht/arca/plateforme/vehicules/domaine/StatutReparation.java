package ht.arca.plateforme.vehicules.domaine;

/** Où en est une demande de réparation ; {@code VALIDEE} : accordée, le véhicule n'est pas encore au garage. */
public enum StatutReparation {
    DEMANDEE("À examiner par la logistique"),
    A_VALIDER_DAB("À valider par le directeur administratif"),
    A_VALIDER_DG("À valider par la Direction générale"),
    VALIDEE("Accordée"),
    EN_REPARATION("Au garage"),
    TERMINEE("Terminée"),
    REFUSEE("Refusée"),
    ANNULEE("Annulée");

    private final String libelle;

    StatutReparation(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }

    /** Encore ouverte : une seule à la fois par véhicule. */
    public boolean ouverte() {
        return this != TERMINEE && this != REFUSEE && this != ANNULEE;
    }

    /** Personne n'a encore accordé la réparation. */
    public boolean enExamen() {
        return this == DEMANDEE || this == A_VALIDER_DAB || this == A_VALIDER_DG;
    }
}
