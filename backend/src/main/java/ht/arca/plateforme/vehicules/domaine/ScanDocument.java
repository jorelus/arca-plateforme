package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Page scannée ou photographiée d'un papier du véhicule. */
@Entity
@Table(name = "scan_document", schema = "vehicules")
public class ScanDocument extends FichierJoint {

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    protected ScanDocument() {
    }

    public ScanDocument(Long documentId, String nom, String typeMime, long taille, String empreinte, String chemin) {
        super(nom, typeMime, taille, empreinte, chemin);
        this.documentId = documentId;
    }

    public Long getDocumentId() { return documentId; }
}
