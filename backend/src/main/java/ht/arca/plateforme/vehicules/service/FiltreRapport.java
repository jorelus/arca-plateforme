package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.TypeVehicule;

/**
 * Filtres du rapport du parc (Orelus, 23 déc. 2026) ; un filtre vide laisse tout passer. {@code chauffeurId} est un
 * agent, {@code directionId} une direction avec ses services, ou un seul service.
 */
public record FiltreRapport(Long vehiculeId, TypeVehicule type, Long directionId, Long chauffeurId, Carburant carburant) {

    /** Le filtre porte sur des véhicules : les génératrices et les bons remis aux entités n'en font plus partie. */
    boolean viseDesVehicules() {
        return vehiculeId != null || type != null || chauffeurId != null;
    }
}
