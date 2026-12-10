package ht.arca.plateforme.agrement.service;

/** Où part la liste des noms chaque nuit (CER-10). */
public interface DestinationSite {

    /** Adresse affichée dans l'historique des envois. */
    String description();

    /** Faux tant que l'adresse du site n'est pas réglée : la liste est préparée mais pas envoyée. */
    boolean configuree();

    /** Envoie la liste ; lève une exception si le site la refuse ou ne répond pas. */
    void envoyer(byte[] contenu, String empreinteSha256);
}
