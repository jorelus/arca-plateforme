package ht.arca.plateforme.rh.domaine;

/** Nature d'une pièce du dossier du personnel. */
public enum CategoriePiece {
    IDENTITE, ACTE_NAISSANCE, DIPLOME, CV, CONTRAT, NOMINATION, AFFECTATION, EVALUATION, FORMATION, ATTESTATION,
    /** Lettres et courriers reçus ou envoyés au sujet de l'agent. */
    CORRESPONDANCE,
    /** Avertissements, blâmes et autres décisions disciplinaires. */
    DISCIPLINE,
    /** Certificats médicaux. */
    MEDICAL,
    CONGE, AUTRE
}
