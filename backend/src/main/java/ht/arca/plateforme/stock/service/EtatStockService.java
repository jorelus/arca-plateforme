package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.stock.depot.EtatStockRequetes;
import ht.arca.plateforme.stock.depot.MouvementDepot;
import ht.arca.plateforme.stock.domaine.Mouvement;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultation : quantités en stock, articles sous le seuil, historique des mouvements. */
@Service
public class EtatStockService {

    private final EtatStockRequetes requetes;
    private final MouvementDepot mouvements;
    private final MagasinService magasins;

    public EtatStockService(EtatStockRequetes requetes, MouvementDepot mouvements, MagasinService magasins) {
        this.requetes = requetes;
        this.mouvements = mouvements;
        this.magasins = magasins;
    }

    @Transactional(readOnly = true)
    public List<EtatStockRequetes.Ligne> etat(Long magasinId, String q, Long categorieId, boolean sousSeuil) {
        magasins.consulte(magasinId);
        String motif = q == null || q.isBlank() ? null : "%" + q.trim().toUpperCase(Locale.ROOT) + "%";
        return requetes.etat(magasinId, motif, categorieId, sousSeuil);
    }

    @Transactional(readOnly = true)
    public Page<Mouvement> mouvements(Long magasinId, Long articleId, TypeMouvement type, Instant du, Instant au,
                                      Pageable page) {
        magasins.consulte(magasinId);
        return mouvements.rechercher(magasinId, articleId, type, du, au, page);
    }
}
