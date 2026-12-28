package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.Impression;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux impressions des certificats (original et duplicatas). */
public interface ImpressionDepot extends JpaRepository<Impression, Long> {

    List<Impression> findByCertificatIdOrderByImprimeLeAscIdAsc(Long certificatId);
}
