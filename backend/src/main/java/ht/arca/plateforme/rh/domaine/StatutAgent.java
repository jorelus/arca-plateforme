package ht.arca.plateforme.rh.domaine;

/**
 * Statut du dossier. Un départ s'ouvre ({@code DEPART_EN_COURS}) puis n'est clôturé
 * ({@code SORTI}) qu'une fois les biens affectés restitués ou réaffectés (RG-26).
 */
public enum StatutAgent {
    ACTIF, DEPART_EN_COURS, SORTI
}
