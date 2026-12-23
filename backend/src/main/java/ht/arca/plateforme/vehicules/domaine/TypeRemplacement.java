package ht.arca.plateforme.vehicules.domaine;

/** Pièces dont le remplacement est suivi (D-46), élargies à toutes les pièces usagées changées. */
public enum TypeRemplacement {
    BATTERIE("Batterie"), PNEU("Pneu"), FILTRE("Filtre"), FREINS("Freins"), COURROIE("Courroie"), BOUGIE("Bougie"),
    AMORTISSEUR("Amortisseur"), AUTRE("Autre pièce");

    private final String libelle;

    TypeRemplacement(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() { return libelle; }
}
