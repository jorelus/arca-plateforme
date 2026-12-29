package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.AutorisationDga;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux pouvoirs que le DG a donnés au DGA. */
public interface AutorisationDgaDepot extends JpaRepository<AutorisationDga, Long> {

    /** Permissions que le DGA peut exercer ce jour ; même règle que la fonction SQL {@code socle.role_exerce}. */
    @Query("""
            select a.permission.id from AutorisationDga a
            where a.retireeLe is null and a.dateDebut <= ?1 and (a.dateFin is null or a.dateFin >= ?1)
            """)
    Set<Long> permissionsAutorisees(LocalDate jour);

    /** Vrai si le DG a autorisé ce pouvoir pour ce jour. */
    @Query("""
            select count(a) > 0 from AutorisationDga a
            where a.permission.code = ?1
              and a.retireeLe is null and a.dateDebut <= ?2 and (a.dateFin is null or a.dateFin >= ?2)
            """)
    boolean autorise(String permission, LocalDate jour);

    /** Toutes les autorisations, la plus récente d'abord. */
    @Query("select a from AutorisationDga a join fetch a.permission order by a.accordeeLe desc, a.id desc")
    List<AutorisationDga> historique();
}
