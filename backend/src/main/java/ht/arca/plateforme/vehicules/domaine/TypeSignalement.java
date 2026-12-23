package ht.arca.plateforme.vehicules.domaine;

/** Ce que le chauffeur a remarqué. */
public enum TypeSignalement {
    BRUIT("Bruit anormal"), VOYANT("Voyant allumé"), FUITE("Fuite"), FREINS("Freins"), AUTRE("Problème");

    private final String libelle;

    TypeSignalement(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() { return libelle; }
}
