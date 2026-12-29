package ht.arca.plateforme.rh.domaine;

/** Où en est la décision d'intérim d'un congé. */
public enum EtatInterim {
    /** Remplaçant désigné par le DG ou le DGA ; l'administrateur n'a pas encore ouvert ses accès. */
    DESIGNE,
    /** Rôles donnés au remplaçant pour la période. */
    ACTIF,
    /** Le DG ou le DGA a jugé qu'aucun intérim n'est nécessaire. */
    SANS_INTERIM,
    /** Arrêté par l'administrateur avant le retour du responsable. */
    TERMINE,
    /** Le congé n'aura pas lieu (annulé ou refusé). */
    ANNULE
}
