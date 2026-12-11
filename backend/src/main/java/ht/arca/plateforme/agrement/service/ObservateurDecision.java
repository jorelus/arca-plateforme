package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.domaine.Compagnie;
import ht.arca.plateforme.agrement.domaine.DecisionAgrement;

/**
 * Prévenu dans la transaction quand une décision change le statut d'une compagnie
 * (suspension, levée, retrait) : le certificat en vigueur suit la compagnie (B.12).
 */
public interface ObservateurDecision {

    void decisionEnregistree(Compagnie compagnie, DecisionAgrement decision);
}
