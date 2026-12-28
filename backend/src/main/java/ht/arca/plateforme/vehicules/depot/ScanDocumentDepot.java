package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.ScanDocument;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Scans des papiers des véhicules. */
public interface ScanDocumentDepot extends JpaRepository<ScanDocument, Long> {

    List<ScanDocument> findByDocumentIdInOrderById(Collection<Long> documents);

    long countByDocumentId(Long documentId);
}
