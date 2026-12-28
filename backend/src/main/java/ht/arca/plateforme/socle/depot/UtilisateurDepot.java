package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

/** Accès aux comptes de la plateforme. */
public interface UtilisateurDepot extends JpaRepository<Utilisateur, Long>, JpaSpecificationExecutor<Utilisateur> {

    /** Recherche par identifiant, sans tenir compte des majuscules. */
    @Query("select u from Utilisateur u where lower(u.identifiant) = lower(?1)")
    Optional<Utilisateur> trouverParIdentifiant(String identifiant);

    @Query("select count(u) from Utilisateur u where u.direction.id = ?1 and u.statut <> ht.arca.plateforme.socle.domaine.StatutUtilisateur.DESACTIVE")
    long compterRattachesNonDesactives(Long directionId);

    @Query("select count(u) > 0 from Utilisateur u where lower(u.courriel) = lower(?1) and (?2 is null or u.id <> ?2)")
    boolean courrielPris(String courriel, Long saufId);
}
