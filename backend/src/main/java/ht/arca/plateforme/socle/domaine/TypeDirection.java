package ht.arca.plateforme.socle.domaine;

/**
 * Niveaux de l'organigramme : le Conseil d'administration (racine), la Direction générale, qui lui
 * rend compte, puis directions et unités (même rang, rattachées à la DG), puis services, puis
 * sections.
 * <p>
 * Dans l'administration publique, une unité est assimilée à une direction : elle est dirigée par
 * un coordonnateur et peut comprendre des services. Les sections sont prévues sous les services,
 * même si l'ARCA n'en a pas encore.
 * <p>
 * Le Conseil d'administration (D-55) figure dans l'organigramme pour le représenter fidèlement,
 * mais il n'a ni données métier, ni place dans les circuits de validation, ni compte rattaché :
 * ses membres n'ont pas de compte sur la plateforme.
 */
public enum TypeDirection {
    CONSEIL_ADMINISTRATION("Président du conseil d'administration"),
    DIRECTION_GENERALE("Directeur général"),
    DIRECTION("Directeur"),
    UNITE("Coordonnateur"),
    /** Cellule rattachée à la DG (Orelus, 15 déc. 2026) : même rang qu'une unité. */
    CELLULE("Responsable de cellule"),
    SERVICE("Chef de service"),
    SECTION("Chef de section");

    private final String titreResponsable;

    TypeDirection(String titreResponsable) {
        this.titreResponsable = titreResponsable;
    }

    /** Intitulé de l'adjoint du responsable, s'il y en a un : seulement le DGA à la Direction générale. */
    public String titreAdjoint() {
        return this == DIRECTION_GENERALE ? "Directeur général adjoint" : null;
    }

    /** Intitulé de la personne qui dirige l'entité (directeur, coordonnateur, chef de service…). */
    public String titreResponsable() {
        return titreResponsable;
    }

    /**
     * Rang « direction » : une direction, une unité ou une cellule. Quand un circuit de validation vise
     * « le directeur », il s'agit du responsable de l'entité de ce rang (le coordonnateur pour une unité).
     */
    public boolean estDeRangDirection() {
        return this == DIRECTION || this == UNITE || this == CELLULE;
    }

    /**
     * Entité unique, fixée à l'installation : ni créée, ni retirée, ni déplacée depuis l'interface
     * (le Conseil d'administration et la Direction générale).
     */
    public boolean estFixe() {
        return this == CONSEIL_ADMINISTRATION || this == DIRECTION_GENERALE;
    }

    /**
     * Un compte peut-il y être rattaché, ou un rôle porter sur elle ? Pas sur le Conseil
     * d'administration : ses membres n'ont pas de compte (D-55).
     */
    public boolean accueilleDesComptes() {
        return this != CONSEIL_ADMINISTRATION;
    }

    /** Niveaux auxquels une entité de ce type peut être rattachée. */
    public boolean accepteCommeParent(TypeDirection parent) {
        return switch (this) {
            case CONSEIL_ADMINISTRATION -> false;
            case DIRECTION_GENERALE -> parent == CONSEIL_ADMINISTRATION;
            case DIRECTION, UNITE, CELLULE -> parent == DIRECTION_GENERALE;
            case SERVICE -> parent != null && parent.estDeRangDirection();
            case SECTION -> parent == SERVICE;
        };
    }
}
