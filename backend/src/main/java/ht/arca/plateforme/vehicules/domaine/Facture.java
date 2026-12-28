package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Facture d'un achat du parc, scannée ou photographiée. */
@Entity
@Table(name = "facture", schema = "vehicules")
public class Facture extends FichierJoint {

    /** Dit dans quelle table se trouve l'achat. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private NatureAchat nature;

    /** Numéro de l'achat dans cette table. */
    @Column(name = "objet_id", nullable = false)
    private Long objetId;

    protected Facture() {
    }

    public Facture(NatureAchat nature, Long objetId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.nature = nature;
        this.objetId = objetId;
    }

    public NatureAchat getNature() { return nature; }
    public Long getObjetId() { return objetId; }
}
