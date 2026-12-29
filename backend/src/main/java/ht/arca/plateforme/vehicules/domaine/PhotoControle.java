package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Photo prise pendant un contrôle au départ ou au retour. */
@Entity
@Table(name = "photo_controle", schema = "vehicules")
public class PhotoControle extends FichierJoint {

    @Column(name = "controle_id", nullable = false)
    private Long controleId;

    protected PhotoControle() {
    }

    public PhotoControle(Long controleId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.controleId = controleId;
    }

    public Long getControleId() { return controleId; }
}
