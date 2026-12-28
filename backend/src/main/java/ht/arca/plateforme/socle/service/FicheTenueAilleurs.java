package ht.arca.plateforme.socle.service;

import java.util.Optional;
import java.util.Set;

/**
 * Un module métier peut tenir la fiche d'un compte (nom, prénom, fonction, rattachement, courriel,
 * téléphone) : c'est le cas du dossier du personnel (RH). Le socle n'en dépend pas : il demande
 * seulement, par cette interface, si la fiche est tenue ailleurs (Orelus, 14 déc. : saisie unique).
 */
public interface FicheTenueAilleurs {

    /** Référence de la fiche qui tient ce compte (par exemple le matricule de son dossier), ou vide. */
    Optional<String> referenceDe(Long utilisateurId);

    /** Comptes dont la fiche est tenue ici. */
    Set<Long> comptesTenus();

    /** Vrai dès qu'une fiche existe ou que quelqu'un peut en créer ; faux seulement à la mise en service. */
    boolean enService();

    /**
     * L'administrateur de la plateforme change la fonction (poste) d'un compte dont la fiche est tenue ici :
     * le module l'écrit dans sa fiche, pour que les deux restent d'accord (Orelus, 15 déc.).
     * Ne fait rien si ce module ne tient pas la fiche de ce compte.
     */
    default void changerFonction(Long utilisateurId, String fonction) {
    }
}
