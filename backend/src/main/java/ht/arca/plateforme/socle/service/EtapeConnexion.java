package ht.arca.plateforme.socle.service;

/** Étapes restant à franchir avant d'être connecté. */
public enum EtapeConnexion {
    /** Saisir le code à 6 chiffres (administrateur dont la double authentification est configurée). */
    TOTP_A_SAISIR,
    /** Remplacer le mot de passe provisoire (RG-03). */
    MOT_DE_PASSE_A_CHANGER,
    /** Enregistrer l'application d'authentification (administrateur, première fois). */
    TOTP_A_CONFIGURER
}
