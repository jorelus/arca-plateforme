package ht.arca.plateforme.socle.depot;

import ht.arca.plateforme.socle.domaine.Direction;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux entités de l'organigramme (directions, unités, cellules, services, sections). */
public interface DirectionDepot extends JpaRepository<Direction, Long> {

    Optional<Direction> findByCode(String code);

    /** Recherche par code, sans tenir compte des majuscules. */
    @Query("select d from Direction d where upper(d.code) = upper(?1)")
    Optional<Direction> trouverParCode(String code);

    @Query("select d from Direction d left join fetch d.parent order by d.libelle")
    List<Direction> toutes();

    /** Entités actives dont l'utilisateur est le responsable (directeur, coordonnateur, chef…). */
    List<Direction> findByResponsableIdAndActifTrue(Long responsableId);

    @Query("select count(d) from Direction d where d.parent.id = ?1 and d.actif = true")
    long compterEnfantsActifs(Long id);
}
