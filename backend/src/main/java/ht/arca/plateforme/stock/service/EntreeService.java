package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.EntreeDepot;
import ht.arca.plateforme.stock.depot.MouvementDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Entree;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.Mouvement;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Entrées en stock (STK-02) : une livraison, son fournisseur, son bon de livraison et ses lignes. */
@Service
public class EntreeService {

    private final EntreeDepot entrees;
    private final ArticleDepot articles;
    private final MouvementDepot mouvements;
    private final MagasinService magasins;
    private final MouvementsStock stock;
    private final DroitsService droits;
    private final JournalAudit audit;

    public EntreeService(EntreeDepot entrees, ArticleDepot articles, MouvementDepot mouvements,
                         MagasinService magasins, MouvementsStock stock, DroitsService droits, JournalAudit audit) {
        this.entrees = entrees;
        this.articles = articles;
        this.mouvements = mouvements;
        this.magasins = magasins;
        this.stock = stock;
        this.droits = droits;
        this.audit = audit;
    }

    public record Ligne(Long articleId, Integer quantite, BigDecimal prixUnitaire) {
    }

    public record Saisie(String fournisseur, String numeroBonLivraison, LocalDate dateReception, String observations,
                         List<Ligne> lignes) {
    }

    public record EntreeDetaillee(Entree entree, List<Mouvement> lignes) {
    }

    /** Enregistre une livraison et ajoute les quantités au stock. */
    @Transactional
    public EntreeDetaillee enregistrer(Long magasinId, Saisie s) {
        Magasin magasin = magasins.gere(magasinId);
        if (s.fournisseur() == null || s.fournisseur().isBlank()) {
            throw new ErreurMetier("FOURNISSEUR_VIDE", "Le fournisseur est obligatoire.");
        }
        if (s.dateReception() == null || s.dateReception().isAfter(droits.aujourdhui())) {
            throw new ErreurMetier("DATE_INVALIDE", "La date de réception est obligatoire et ne peut pas être future.");
        }
        if (s.lignes() == null || s.lignes().isEmpty()) {
            throw new ErreurMetier("SANS_LIGNE", "Ajoutez au moins un article livré.");
        }
        Set<Long> vus = new HashSet<>();
        for (Ligne l : s.lignes()) {
            if (l.quantite() == null || l.quantite() <= 0) {
                throw new ErreurMetier("QUANTITE_INVALIDE", "Chaque quantité livrée doit être supérieure à zéro.");
            }
            if (l.prixUnitaire() != null && l.prixUnitaire().signum() < 0) {
                throw new ErreurMetier("PRIX_INVALIDE", "Le prix unitaire ne peut pas être négatif.");
            }
            if (!vus.add(l.articleId())) {
                throw new ErreurMetier("ARTICLE_EN_DOUBLE", "Un même article apparaît deux fois : regroupez les quantités.");
            }
        }

        Entree e = entrees.save(new Entree(magasin, s.fournisseur().trim(), Versions.nettoyer(s.numeroBonLivraison()),
                s.dateReception(), Versions.nettoyer(s.observations())));
        List<Mouvement> lignes = new ArrayList<>();
        List<Map<String, Object>> trace = new ArrayList<>();
        for (Ligne l : s.lignes()) {
            Article a = articles.findById(l.articleId() == null ? -1L : l.articleId()).filter(Article::isActif)
                    .orElseThrow(() -> new ErreurMetier("ARTICLE_INCONNU", "Un des articles est inconnu ou désactivé."));
            lignes.add(stock.appliquer(magasin, a, TypeMouvement.ENTREE, l.quantite(), m -> {
                m.setEntreeId(e.getId());
                m.setPrixUnitaire(l.prixUnitaire());
            }));
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("article", a.getCode());
            t.put("quantite", l.quantite());
            if (l.prixUnitaire() != null) {
                t.put("prix_unitaire", l.prixUnitaire());
            }
            trace.add(t);
        }
        Map<String, Object> apres = new LinkedHashMap<>();
        apres.put("magasin", magasin.getCode());
        apres.put("fournisseur", e.getFournisseur());
        apres.put("bon_livraison", e.getNumeroBonLivraison());
        apres.put("date_reception", e.getDateReception().toString());
        apres.put("lignes", trace);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION,
                        "Entrée en stock : " + lignes.size() + " article(s) livré(s) par " + e.getFournisseur())
                .entite("entree", e.getId()).apres(apres).construire());
        return new EntreeDetaillee(e, lignes);
    }

    @Transactional(readOnly = true)
    public Page<Entree> lister(Long magasinId, boolean sansFacture, Pageable page) {
        magasins.consulte(magasinId);
        return entrees.duMagasin(magasinId, sansFacture, page);
    }

    @Transactional(readOnly = true)
    public EntreeDetaillee consulter(Long entreeId) {
        Entree e = entrees.findById(entreeId).orElseThrow(() -> ErreurMetier.introuvable("Entrée introuvable."));
        magasins.consulte(e.getMagasin().getId());
        return new EntreeDetaillee(e, mouvements.deLEntree(entreeId));
    }
}
