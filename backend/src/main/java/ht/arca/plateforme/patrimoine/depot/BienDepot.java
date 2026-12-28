package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux biens. */
public interface BienDepot extends JpaRepository<Bien, Long> {

    /** Biens en usage dont la garantie finit au plus tard à la date donnée (INF-04). */
    @Query("""
            select b from Bien b
            where b.statut <> ht.arca.plateforme.patrimoine.domaine.StatutBien.REFORME
              and b.finGarantie is not null and b.finGarantie <= ?1
            order by b.finGarantie, b.numeroInventaire
            """)
    java.util.List<Bien> garantieFinissantAvant(java.time.LocalDate limite);

    /** Biens d'une catégorie, réformés compris (le module Véhicules y lit les génératrices). */
    java.util.List<Bien> findByCategorieCodeOrderByNumeroInventaire(String code);

    /** Vrai si ce numéro d'inventaire est déjà attribué. */
    @Query("select count(b) > 0 from Bien b where upper(b.numeroInventaire) = upper(?1)")
    boolean numeroPris(String numero);

    /**
     * Biens visibles : ceux du matériel informatique dans le périmètre {@code info}, ceux de la
     * logistique dans le périmètre {@code logi}, et tous ceux du périmètre de consultation. Un
     * périmètre est soit « toute l'ARCA » (booléen), soit une liste d'entités.
     */
    @Query("""
            select b from Bien b
            where ((b.categorie.domaine = ht.arca.plateforme.patrimoine.domaine.Domaine.INFORMATIQUE
                        and (?1 = true or b.directionId in ?2))
                   or (b.categorie.domaine = ht.arca.plateforme.patrimoine.domaine.Domaine.LOGISTIQUE
                        and (?3 = true or b.directionId in ?4))
                   or ?5 = true or b.directionId in ?6)
              and (?7 is null or b.categorie.id = ?7)
              and b.statut in ?8
              and (?9 is null
                   or lower(b.numeroInventaire) like ?9 or lower(b.designation) like ?9
                   or lower(coalesce(b.marque, '')) like ?9 or lower(coalesce(b.modele, '')) like ?9
                   or lower(coalesce(b.numeroSerie, '')) like ?9)
            order by b.numeroInventaire
            """)
    Page<Bien> rechercher(boolean infoToutes, Collection<Long> infoDirections,
                          boolean logiToutes, Collection<Long> logiDirections,
                          boolean consultToutes, Collection<Long> consultDirections,
                          Long categorieId, Collection<StatutBien> statuts, String texte, Pageable page);
}
