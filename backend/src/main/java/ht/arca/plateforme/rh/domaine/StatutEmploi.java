package ht.arca.plateforme.rh.domaine;

/**
 * Statut d'emploi d'un agent ou d'une période de service. Le stagiaire est le lauréat d'un concours en
 * période probatoire (décret de 2005, art. 58). Le consultant travaille sur contrat de prestation : son congé
 * annuel est celui de son contrat ({@link Agent#getCongeAnnuelContrat()}).
 */
public enum StatutEmploi {
    FONCTIONNAIRE, CONTRACTUEL, STAGIAIRE, CONSULTANT, AUTRE
}
