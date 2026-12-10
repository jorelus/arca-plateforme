package ht.arca.plateforme.rh.service;

import java.util.List;

/**
 * Biens encore affectés à un agent (RG-26). Les modules qui confient des biens (Patrimoine et
 * équipements, Véhicules) fournissent chacun une implémentation ; le module RH les interroge toutes
 * avant de clôturer un départ. Ainsi RH ne dépend d'aucun de ces modules.
 */
public interface BiensAffectes {

    /** Un bien à restituer ou à réaffecter. */
    record Bien(String module, String reference, String libelle) {
    }

    /**
     * @param agentId       dossier RH de l'agent
     * @param utilisateurId son compte sur la plateforme, s'il en a un (sinon {@code null})
     */
    List<Bien> aRestituer(Long agentId, Long utilisateurId);
}
