package ht.arca.plateforme.vehicules.domaine;

/** Place d'un pneu sur le véhicule. */
public enum PositionPneu {
    AVANT_GAUCHE("avant gauche"), AVANT_DROIT("avant droit"), ARRIERE_GAUCHE("arrière gauche"), ARRIERE_DROIT("arrière droit"),
    SECOURS("de secours");

    private final String libelle;

    PositionPneu(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() { return libelle; }
}
