package ht.arca.plateforme.rh.domaine;

/** Motif de départ d'un agent. */
public enum MotifDepart {
    DEMISSION, RETRAITE,
    /** Incapacité permanente : pension sans condition d'âge (décret du 9 octobre 2015, art. 20 à 22). */
    INCAPACITE,
    FIN_CONTRAT, REVOCATION, DECES, MUTATION_EXTERNE, AUTRE
}
