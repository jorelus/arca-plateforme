package ht.arca.plateforme.rh.depot;

import ht.arca.plateforme.rh.domaine.Interim;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux décisions d'intérim (une au plus par congé). */
public interface InterimDepot extends JpaRepository<Interim, Long> {

    Optional<Interim> findByDemandeCongeId(Long demandeCongeId);

    List<Interim> findByDemandeCongeIdIn(Collection<Long> demandes);

    /** Intérims du DG confiés à une personne extérieure, commencés au plus tard {@code jour} et finis après {@code depuis}. */
    @Query("""
            SELECT i FROM Interim i JOIN DemandeConge d ON d.id = i.demandeCongeId
            WHERE i.exterieurNom IS NOT NULL AND i.etat = ht.arca.plateforme.rh.domaine.EtatInterim.ACTIF
              AND d.dateDebut <= :jour AND d.dateReprise > :depuis
            ORDER BY d.dateDebut DESC""")
    List<Interim> exterieurs(LocalDate jour, LocalDate depuis);
}
