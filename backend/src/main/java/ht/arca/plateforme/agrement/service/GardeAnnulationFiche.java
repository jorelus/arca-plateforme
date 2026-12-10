package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.domaine.Compagnie;

/** Refuse l'annulation d'une fiche qui a déjà servi (un certificat délivré, par exemple). */
public interface GardeAnnulationFiche {

    void verifierAnnulationFiche(Compagnie compagnie);
}
