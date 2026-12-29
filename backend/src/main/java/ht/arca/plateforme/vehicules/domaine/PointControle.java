package ht.arca.plateforme.vehicules.domaine;

/** Ce que l'on regarde sur le véhicule, dans l'ordre où l'on en fait le tour. */
public enum PointControle {
    PNEUS("Pneus"), ROUE_SECOURS("Roue de secours et cric"), HUILE("Huile du moteur"), EAU("Eau du radiateur"),
    LIQUIDE_FREIN("Liquide de frein"), FEUX("Feux et klaxon"), CARROSSERIE("Carrosserie"), VITRES("Vitres et rétroviseurs"),
    INTERIEUR("Intérieur"), PAPIERS("Papiers à bord");

    private final String libelle;

    PointControle(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() { return libelle; }
}
