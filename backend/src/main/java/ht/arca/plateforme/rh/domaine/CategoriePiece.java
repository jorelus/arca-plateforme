package ht.arca.plateforme.rh.domaine;

/** Nature d'une pièce du dossier du personnel. */
public enum CategoriePiece {
    IDENTITE,
    /** Carte d'immatriculation fiscale (NIF) et acte de mariage : demandés pour la pension (décret de 2015, art. 8). */
    CARTE_FISCALE,
    ACTE_NAISSANCE, ACTE_MARIAGE, DIPLOME, CV, CONTRAT, NOMINATION, AFFECTATION, EVALUATION, FORMATION, ATTESTATION,
    /** Lettres et courriers reçus ou envoyés au sujet de l'agent. */
    CORRESPONDANCE,
    /** Avertissements, blâmes et autres décisions disciplinaires. */
    DISCIPLINE,
    /** Certificats médicaux. */
    MEDICAL,
    CONGE, AUTRE
}
