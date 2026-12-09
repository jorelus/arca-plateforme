package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UtilisateurDepot extends JpaRepository<Utilisateur, Long> {

    @Query("select u from Utilisateur u where lower(u.identifiant) = lower(?1)")
    Optional<Utilisateur> trouverParIdentifiant(String identifiant);
}
