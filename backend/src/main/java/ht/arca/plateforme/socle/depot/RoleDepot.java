package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux rôles et à leurs permissions. */
public interface RoleDepot extends JpaRepository<Role, Long> {

    Optional<Role> findByCode(String code);

    /** Tous les rôles, permissions chargées dans la même requête, triés par module puis libellé. */
    @Query("select distinct r from Role r left join fetch r.permissions order by r.module, r.libelle")
    List<Role> tousAvecPermissions();
}
