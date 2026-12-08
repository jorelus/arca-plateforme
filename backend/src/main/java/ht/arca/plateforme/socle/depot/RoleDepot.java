package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Role;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleDepot extends JpaRepository<Role, Long> {

    Optional<Role> findByCode(String code);
}
