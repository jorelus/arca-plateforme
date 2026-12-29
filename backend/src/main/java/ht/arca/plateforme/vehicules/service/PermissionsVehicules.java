package ht.arca.plateforme.vehicules.service;

/** Permissions du module Véhicules. */
public final class PermissionsVehicules {

    public static final String GERER = "VEHICULES_GERER";
    public static final String CONSULTER = "VEHICULES_CONSULTER";
    public static final String DEMANDE_CREER = "VEHICULES_DEMANDE_CREER";
    public static final String DEMANDE_OFFICE = "VEHICULES_DEMANDE_OFFICE";
    public static final String DEMANDE_VALIDER = "VEHICULES_DEMANDE_VALIDER";
    public static final String REPARATION_DECIDER = "VEHICULES_REPARATION_DECIDER";

    /** Secrétariat, chef et directeur : les bons reçus par leur entité et ceux donnés au chauffeur. */
    public static final String BONS_ENTITE = "VEHICULES_BONS_ENTITE";

    private PermissionsVehicules() {
    }
}
