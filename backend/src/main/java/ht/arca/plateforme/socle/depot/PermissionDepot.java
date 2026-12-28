package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès aux permissions, créées par les migrations de chaque module. */
public interface PermissionDepot extends JpaRepository<Permission, Long> {
}
