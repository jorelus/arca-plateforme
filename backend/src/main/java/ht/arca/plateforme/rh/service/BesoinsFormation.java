package ht.arca.plateforme.rh.service;

import java.util.List;

/**
 * Besoins de formation relevés ailleurs que dans le plan (décret du 17 mai 2005, art. 73 : l'évaluation sert à les
 * identifier). Le module Évaluation fournit l'implémentation ; ainsi RH ne dépend pas de lui.
 */
public interface BesoinsFormation {

    /** @param origine d'où vient le besoin, par exemple « Évaluation 2025-2026 » */
    record Besoin(Long agentId, String agent, Long directionId, String besoin, String origine) {
    }

    /** Besoins utiles au plan de cet exercice, limités à ce que la personne connectée a le droit de lire. */
    List<Besoin> pourLePlan(int exercice);
}
