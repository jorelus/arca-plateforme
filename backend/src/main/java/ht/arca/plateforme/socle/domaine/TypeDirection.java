package ht.arca.plateforme.socle.domaine;

/**
 * Niveaux de l'organigramme (quatre au plus) : Direction générale, puis directions et unités
 * (même rang, rattachées à la DG), puis services, puis sections.
 * <p>
 * Dans l'administration publique, une unité est assimilée à une direction : elle est dirigée par
 * un coordonnateur et peut comprendre des services. Les sections sont prévues sous les services,
 * même si l'ARCA n'en a pas encore.
 */
public enum TypeDirection {
    DIRECTION_GENERALE("Directeur général"),
    DIRECTION("Directeur"),
    UNITE("Coordonnateur"),
    SERVICE("Chef de service"),
    SECTION("Chef de section");

    private final String titreResponsable;

    TypeDirection(String titreResponsable) {
        this.titreResponsable = titreResponsable;
    }

    /** Intitulé de la personne qui dirige l'entité (directeur, coordonnateur, chef de service…). */
    public String titreResponsable() {
        return titreResponsable;
    }

    /**
     * Rang « direction » : une direction ou une unité. Quand un circuit de validation vise
     * « le directeur », il s'agit du responsable de l'entité de ce rang (le coordonnateur pour une unité).
     */
    public boolean estDeRangDirection() {
        return this == DIRECTION || this == UNITE;
    }

    /** Niveaux auxquels une entité de ce type peut être rattachée. */
    public boolean accepteCommeParent(TypeDirection parent) {
        return switch (this) {
            case DIRECTION_GENERALE -> false;
            case DIRECTION, UNITE -> parent == DIRECTION_GENERALE;
            case SERVICE -> parent != null && parent.estDeRangDirection();
            case SECTION -> parent == SERVICE;
        };
    }
}
