package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Photo du problème, devis ou facture d'une réparation. */
@Entity
@Table(name = "fichier_reparation", schema = "vehicules")
public class FichierReparation extends FichierJoint {

    @Column(name = "demande_id", nullable = false)
    private Long demandeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CategorieFichierReparation categorie;

    protected FichierReparation() {
    }

    public FichierReparation(Long demandeId, CategorieFichierReparation categorie, String nom, String typeMime, long taille,
                             String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.demandeId = demandeId;
        this.categorie = categorie;
    }

    public Long getDemandeId() { return demandeId; }
    public CategorieFichierReparation getCategorie() { return categorie; }
}
