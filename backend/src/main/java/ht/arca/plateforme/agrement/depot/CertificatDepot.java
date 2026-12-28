package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.Certificat;
import ht.arca.plateforme.agrement.domaine.StatutCertificat;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux certificats d'agrément. */
public interface CertificatDepot extends JpaRepository<Certificat, Long> {

    /** Certificats d'une compagnie, du plus récent au plus ancien. */
    @Query("select c from Certificat c where c.compagnie.id = ?1 order by c.annee desc, c.rang desc")
    List<Certificat> deLaCompagnie(Long compagnieId);

    @Query("""
            select c from Certificat c where c.decisionId = ?1
              and c.statut <> ht.arca.plateforme.agrement.domaine.StatutCertificat.ANNULE""")
    List<Certificat> enCoursPourDecision(Long decisionId);

    /** Registre (CER-09) ; {@code directions} ignoré si {@code touteLArca}. */
    @Query("""
            select c from Certificat c join c.compagnie co
            where (:touteLArca = true or c.directionId in :directions)
              and (:texte is null or co.nomNormalise like concat('%', cast(:texte as string), '%')
                   or upper(c.numero) like concat('%', cast(:texte as string), '%'))
              and (:compagnieId is null or co.id = :compagnieId)
              and (:typeId is null or c.type.id = :typeId)
              and (:statut is null or c.statut = :statut)
              and (cast(:du as date) is null or c.dateEmission >= :du)
              and (cast(:au as date) is null or c.dateEmission <= :au)""")
    Page<Certificat> rechercher(boolean touteLArca, Collection<Long> directions, String texte, Long compagnieId,
                                Long typeId, StatutCertificat statut, LocalDate du, LocalDate au, Pageable page);
}
