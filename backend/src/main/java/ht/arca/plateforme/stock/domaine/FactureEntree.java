package ht.arca.plateforme.stock.domaine;

import ht.arca.plateforme.socle.domaine.FichierFacture;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Facture d'une livraison reçue au magasin. */
@Entity
@Table(name = "facture_entree", schema = "stock")
public class FactureEntree extends FichierFacture {

    @Column(name = "entree_id", nullable = false, updatable = false)
    private Long entreeId;

    protected FactureEntree() {
    }

    public FactureEntree(Long entreeId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.entreeId = entreeId;
    }

    public Long getEntreeId() { return entreeId; }
}
