package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Licence;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Accès aux licences. */
public interface LicenceDepot extends JpaRepository<Licence, Long> {

    /** Toutes les licences, par logiciel puis par date d'expiration. */
    @Query("select l from Licence l order by lower(l.logiciel.nom), l.dateExpiration, l.id")
    List<Licence> toutes();

    /** Verrouille la licence le temps de compter ses postes (RG-23). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Licence l where l.id = ?1")
    Optional<Licence> verrouiller(Long id);

    /** Licences qui expirent au plus tard à la date donnée. */
    @Query("select l from Licence l where l.active = true and l.dateExpiration is not null and l.dateExpiration <= ?1 order by l.dateExpiration")
    List<Licence> expirantAvant(LocalDate limite);
}
