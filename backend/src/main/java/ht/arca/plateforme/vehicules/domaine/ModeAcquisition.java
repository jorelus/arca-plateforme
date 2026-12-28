package ht.arca.plateforme.vehicules.domaine;

/** Comment le véhicule est arrivé à l'ARCA. {@code DEJA_AU_PARC} : avant SIGA, sa réception peut rester inconnue. */
public enum ModeAcquisition {
    ACHAT, DON, TRANSFERT, DEJA_AU_PARC
}
