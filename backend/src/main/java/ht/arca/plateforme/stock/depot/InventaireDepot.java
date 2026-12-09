package ht.arca.plateforme.stock.depot;

import ht.arca.plateforme.stock.domaine.Inventaire;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface InventaireDepot extends JpaRepository<Inventaire, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inventaire i where i.id = ?1")
    Optional<Inventaire> verrouiller(Long id);

    @Query("select i from Inventaire i where i.magasin.id = ?1 and i.statut = ht.arca.plateforme.stock.domaine.StatutInventaire.EN_COURS")
    Optional<Inventaire> enCours(Long magasinId);

    @Query("select i from Inventaire i where i.magasin.id = ?1 order by i.ouvertLe desc, i.id desc")
    List<Inventaire> duMagasin(Long magasinId);
}
