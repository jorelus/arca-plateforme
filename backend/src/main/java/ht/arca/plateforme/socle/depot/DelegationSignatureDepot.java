package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.DelegationSignature;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux délégations de signature du DG au DGA. */
public interface DelegationSignatureDepot extends JpaRepository<DelegationSignature, Long> {

    /** Permissions que ce DGA exerce ce jour par délégation ; même règle que la fonction SQL {@code socle.role_exerce}. */
    @Query("""
            select s.permission.id from DelegationSignature s
            where s.beneficiaireId = ?1 and s.retireeLe is null and s.dateDebut <= ?2 and s.dateFin >= ?2
            """)
    Set<Long> permissionsDeleguees(Long beneficiaireId, LocalDate jour);

    /** Qui signe ce jour à la place du DG pour cette permission. */
    @Query("""
            select distinct s.beneficiaireId from DelegationSignature s
            where s.permission.code = ?1 and s.retireeLe is null and s.dateDebut <= ?2 and s.dateFin >= ?2
            """)
    List<Long> delegataires(String permission, LocalDate jour);

    /** Toutes les délégations, la plus récente d'abord. */
    @Query("select s from DelegationSignature s join fetch s.permission order by s.accordeeLe desc, s.id desc")
    List<DelegationSignature> historique();
}
