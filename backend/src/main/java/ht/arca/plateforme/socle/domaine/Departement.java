package ht.arca.plateforme.socle.domaine;

/** Les dix départements géographiques d'Haïti, pour situer une entité hors du siège. */
public enum Departement {
    ARTIBONITE("Artibonite"),
    CENTRE("Centre"),
    GRANDE_ANSE("Grand'Anse"),
    NIPPES("Nippes"),
    NORD("Nord"),
    NORD_EST("Nord-Est"),
    NORD_OUEST("Nord-Ouest"),
    OUEST("Ouest"),
    SUD("Sud"),
    SUD_EST("Sud-Est");

    private final String libelle;

    Departement(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
