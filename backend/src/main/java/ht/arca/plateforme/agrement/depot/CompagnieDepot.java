package ht.arca.plateforme.agrement.depot;

import ht.arca.plateforme.agrement.domaine.Compagnie;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux fiches des compagnies. */
public interface CompagnieDepot extends JpaRepository<Compagnie, Long> {

    /** Fiches qui portent ce nom normalisé et le bloquent encore (RG-08, D-26). */
    @Query("select c from Compagnie c where c.nomNormalise = ?1 and c.statut <> ht.arca.plateforme.agrement.domaine.StatutCompagnie.ANNULEE")
    List<Compagnie> bloquantLeNom(String nomNormalise);

    @Query("""
            select c from Compagnie c where upper(c.identifiantLegal) = upper(?1)
              and c.statut <> ht.arca.plateforme.agrement.domaine.StatutCompagnie.ANNULEE""")
    List<Compagnie> bloquantLIdentifiant(String identifiantLegal);

    Optional<Compagnie> findBySysadecId(String sysadecId);

    /** Recherche dans le registre ; {@code directions} vide = toute l'ARCA. */
    @Query("""
            select c from Compagnie c
            where (:touteLArca = true or c.directionId in :directions)
              and (:texte is null or c.nomNormalise like concat('%', cast(:texte as string), '%')
                   or upper(coalesce(c.sigle, '')) like concat('%', cast(:texte as string), '%'))
              and (:typeId is null or c.type.id = :typeId)
              and (:statut is null or c.statut = :statut)
              and (:aControler is null or c.ficheControlee <> :aControler)""")
    Page<Compagnie> rechercher(boolean touteLArca, Collection<Long> directions, String texte, Long typeId,
                               ht.arca.plateforme.agrement.domaine.StatutCompagnie statut, Boolean aControler,
                               Pageable page);
}
