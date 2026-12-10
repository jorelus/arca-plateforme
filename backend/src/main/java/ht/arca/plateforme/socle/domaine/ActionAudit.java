package ht.arca.plateforme.socle.domaine;

/** Actions inscrites au journal d'audit en V1 (annexe A.7, SOC-09). */
public enum ActionAudit {
    CONNEXION, ECHEC_CONNEXION, DECONNEXION, CREATION, MODIFICATION, DESACTIVATION,
    ATTRIBUTION_ROLE, RETRAIT_ROLE, CONSULTATION_SENSIBLE, EXPORT, IMPRESSION, REIMPRESSION, ANNULATION,
    /** Mode « Voir comme cet agent » (lecture seule). */
    DEBUT_APERCU, FIN_APERCU
}
