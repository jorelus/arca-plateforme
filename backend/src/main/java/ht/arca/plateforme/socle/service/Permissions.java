package ht.arca.plateforme.socle.service;

/** Codes des permissions du socle (chargées par la migration V1_02). */
public final class Permissions {

    public static final String ORGANIGRAMME_LIRE = "SOCLE_ORGANIGRAMME_LIRE";
    public static final String ORGANIGRAMME_GERER = "SOCLE_ORGANIGRAMME_GERER";
    public static final String UTILISATEUR_LIRE = "SOCLE_UTILISATEUR_LIRE";
    public static final String UTILISATEUR_GERER = "SOCLE_UTILISATEUR_GERER";
    public static final String ROLE_LIRE = "SOCLE_ROLE_LIRE";
    public static final String ROLE_GERER = "SOCLE_ROLE_GERER";
    public static final String ROLE_ATTRIBUER = "SOCLE_ROLE_ATTRIBUER";
    public static final String AUDIT_LIRE = "SOCLE_AUDIT_LIRE";
    public static final String AUDIT_EXPORTER = "SOCLE_AUDIT_EXPORTER";

    public static final String ROLE_ADMIN = "ADMIN_PLATEFORME";
    public static final String ROLE_DIRECTION_GENERALE = "DIRECTION_GENERALE";
    public static final String ROLE_AUDITEUR_INTERNE = "AUDITEUR_INTERNE";

    private Permissions() {
    }
}
