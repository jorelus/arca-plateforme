package ht.arca.plateforme.vehicules.depot;

import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.MouvementReserve;
import ht.arca.plateforme.vehicules.domaine.TypeMouvementReserve;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MouvementReserveDepot extends JpaRepository<MouvementReserve, Long> {

    List<MouvementReserve> findByDateBetweenOrderByDateDescIdDesc(LocalDate du, LocalDate au);

    List<MouvementReserve> findByType(TypeMouvementReserve type);

    /** Achats et écarts des contrôles, depuis le début. */
    @Query("""
            select new ht.arca.plateforme.vehicules.depot.TotalReserve(sum(m.gallons), sum(m.montant))
            from MouvementReserve m where m.carburant = ?1
            """)
    TotalReserve entrees(Carburant carburant);

    /** Somme des écarts des contrôles de la période ; vide (null) sans contrôle. */
    @Query("""
            select sum(m.gallons) from MouvementReserve m
            where m.type = 'CONTROLE' and m.carburant = ?1 and m.date between ?2 and ?3
            """)
    BigDecimal ecarts(Carburant carburant, LocalDate du, LocalDate au);
}
