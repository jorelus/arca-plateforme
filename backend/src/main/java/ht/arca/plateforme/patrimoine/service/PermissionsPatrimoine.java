package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.patrimoine.domaine.Domaine;

/** Codes des permissions du module Patrimoine et équipements (migrations V5_xx). */
public final class PermissionsPatrimoine {

    public static final String INFORMATIQUE_GERER = "PATRIMOINE_INFORMATIQUE_GERER";
    public static final String LOGISTIQUE_GERER = "PATRIMOINE_LOGISTIQUE_GERER";
    public static final String CONSULTER = "PATRIMOINE_CONSULTER";

    private PermissionsPatrimoine() {
    }

    /** Permission de gestion des biens d'un domaine (D-25). */
    public static String gerer(Domaine d) {
        return d == Domaine.INFORMATIQUE ? INFORMATIQUE_GERER : LOGISTIQUE_GERER;
    }
}
