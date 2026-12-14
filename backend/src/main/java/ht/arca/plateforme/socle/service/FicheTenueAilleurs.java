package ht.arca.plateforme.socle.service;

import java.util.Optional;

/**
 * Un module métier peut tenir la fiche d'un compte (nom, prénom, fonction, rattachement, courriel,
 * téléphone) : c'est le cas du dossier du personnel (RH). Le socle n'en dépend pas : il demande
 * seulement, par cette interface, si la fiche est tenue ailleurs (Orelus, 14 déc. : saisie unique).
 */
public interface FicheTenueAilleurs {

    /** Référence de la fiche qui tient ce compte (par exemple le matricule de son dossier), ou vide. */
    Optional<String> referenceDe(Long utilisateurId);
}
