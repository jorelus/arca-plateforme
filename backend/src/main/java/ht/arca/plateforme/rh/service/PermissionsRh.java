package ht.arca.plateforme.rh.service;

/** Codes des permissions du module RH (migrations V6_xx). */
public final class PermissionsRh {

    public static final String DOSSIER_LIRE = "RH_DOSSIER_LIRE";
    public static final String DOSSIER_GERER = "RH_DOSSIER_GERER";
    public static final String DOSSIER_MODIFIER = "RH_DOSSIER_MODIFIER";
    public static final String DOSSIER_SUPPRIMER = "RH_DOSSIER_SUPPRIMER";
    public static final String MODIFICATION_PROPOSER = "RH_MODIFICATION_PROPOSER";
    public static final String MODIFICATION_VALIDER = "RH_MODIFICATION_VALIDER";
    public static final String CONGE_SAISIR_POUR_AUTRUI = "RH_CONGE_SAISIR_POUR_AUTRUI";
    /** Avis du supérieur immédiat (chef de service) et avis du directeur, dans le circuit des congés. */
    public static final String CONGE_AVIS_SERVICE = "RH_CONGE_AVIS_SERVICE";
    public static final String CONGE_AVIS_DIRECTION = "RH_CONGE_AVIS_DIRECTION";
    public static final String CONGE_CONTROLER = "RH_CONGE_CONTROLER";
    public static final String CONGE_DECIDER = "RH_CONGE_DECIDER";
    public static final String INTERIM_DESIGNER = "RH_INTERIM_DESIGNER";
    public static final String CONGE_PARAMETRER = "RH_CONGE_PARAMETRER";
    public static final String PRET_VISER = "RH_PRET_VISER";
    public static final String PRET_DECIDER = "RH_PRET_DECIDER";
    public static final String PRESENCE_SAISIR = "RH_PRESENCE_SAISIR";
    public static final String PRESENCE_CONSULTER = "RH_PRESENCE_CONSULTER";
    /** Postes prévus et demandes de poste (V6_28). */
    public static final String POSTE_CONSULTER = "RH_POSTE_CONSULTER";
    public static final String POSTE_GERER = "RH_POSTE_GERER";
    public static final String POSTE_DEMANDER = "RH_POSTE_DEMANDER";
    public static final String POSTE_VERIFIER = "RH_POSTE_VERIFIER";
    public static final String POSTE_DECIDER = "RH_POSTE_DECIDER";
    /** Plan de formation (V6_30). */
    public static final String FORMATION_CONSULTER = "RH_FORMATION_CONSULTER";
    public static final String FORMATION_PROPOSER = "RH_FORMATION_PROPOSER";
    public static final String FORMATION_GERER = "RH_FORMATION_GERER";
    public static final String FORMATION_DECIDER = "RH_FORMATION_DECIDER";

    private PermissionsRh() {
    }
}
