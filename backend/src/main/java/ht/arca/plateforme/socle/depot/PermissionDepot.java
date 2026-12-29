package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Permission;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Accès aux permissions, créées par les migrations de chaque module. */
public interface PermissionDepot extends JpaRepository<Permission, Long> {

    /** Affaires courantes que le DG peut faire signer au DGA. */
    List<Permission> findBySignatureDelegueeNotNullOrderBySignatureDeleguee();

    /** Les mêmes, parmi ces codes, verrouillés : deux délégations simultanées ne se chevauchent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Permission p where p.code in ?1 and p.signatureDeleguee is not null order by p.id")
    List<Permission> verrouillerDelegables(Collection<String> codes);
}
