package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.CategorieArticleDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.CategorieArticle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catalogue des articles et de leurs catégories (STK-01), commun à toute l'ARCA.
 * Un article ou une catégorie se désactive, il ne se supprime pas (RG-06).
 */
@Service
public class CatalogueService {

    private final ArticleDepot articles;
    private final CategorieArticleDepot categories;
    private final JournalAudit audit;

    public CatalogueService(ArticleDepot articles, CategorieArticleDepot categories, JournalAudit audit) {
        this.articles = articles;
        this.categories = categories;
        this.audit = audit;
    }

    public record SaisieCategorie(String code, String libelle, Boolean actif) {
    }

    public record SaisieArticle(String code, String libelle, String description, Long categorieId, String unite,
                                Integer seuilAlerte, Boolean actif, Boolean consigne,
                                java.math.BigDecimal montantConsigne) {
        public SaisieArticle(String code, String libelle, String description, Long categorieId, String unite,
                             Integer seuilAlerte, Boolean actif) {
            this(code, libelle, description, categorieId, unite, seuilAlerte, actif, null, null);
        }
    }

    // Catégories ------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CategorieArticle> categories() {
        return categories.findAllByOrderByLibelle();
    }

    /** Crée une catégorie d'articles ; son code est unique. */
    @Transactional
    public CategorieArticle creerCategorie(SaisieCategorie s) {
        String code = code(s.code(), 20);
        categories.trouverParCode(code).ifPresent(c -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        CategorieArticle c = categories.save(new CategorieArticle(code, obligatoire(s.libelle(), "Le libellé")));
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION, "Création de la catégorie « " + c.getLibelle() + " »")
                .entite("categorie_article", c.getId()).apres(instantane(c)).construire());
        return c;
    }

    /** Modifie une catégorie d'articles. */
    @Transactional
    public CategorieArticle modifierCategorie(Long id, SaisieCategorie s, Integer version) {
        CategorieArticle c = categories.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Catégorie introuvable."));
        Versions.verifier(CategorieArticle.class, c.getVersion(), version);
        Map<String, Object> avant = instantane(c);
        String code = code(s.code(), 20);
        categories.trouverParCode(code).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        c.setCode(code);
        c.setLibelle(obligatoire(s.libelle(), "Le libellé"));
        if (s.actif() != null) {
            c.setActif(s.actif());
        }
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION, "Modification de la catégorie « " + c.getLibelle() + " »")
                .entite("categorie_article", c.getId()).avant(avant).apres(instantane(c)).construire());
        return c;
    }

    // Articles --------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<Article> rechercher(String q, Long categorieId, Boolean actif, Pageable page) {
        String motif = q == null || q.isBlank() ? null : "%" + q.trim().toUpperCase(Locale.ROOT) + "%";
        return articles.rechercher(motif, categorieId, actif, page);
    }

    @Transactional(readOnly = true)
    public Article consulter(Long id) {
        return articles.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Article introuvable."));
    }

    /** Crée un article ; son code est unique. */
    @Transactional
    public Article creerArticle(SaisieArticle s) {
        String code = code(s.code(), 30);
        articles.trouverParCode(code).ifPresent(a -> {
            throw new ErreurMetier("CODE_PRIS", "Le code article « " + code + " » est déjà utilisé.");
        });
        Article a = new Article(code, obligatoire(s.libelle(), "Le libellé"), categorie(s.categorieId()),
                obligatoire(s.unite(), "L'unité"), seuil(s.seuilAlerte()));
        a.setDescription(Versions.nettoyer(s.description()));
        consigne(a, s);
        articles.save(a);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION, "Création de l'article « " + a.getLibelle() + " »")
                .entite("article", a.getId()).apres(instantane(a)).construire());
        return a;
    }

    /** Modifie un article. */
    @Transactional
    public Article modifierArticle(Long id, SaisieArticle s, Integer version) {
        Article a = consulter(id);
        Versions.verifier(Article.class, a.getVersion(), version);
        Map<String, Object> avant = instantane(a);
        String code = code(s.code(), 30);
        articles.trouverParCode(code).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("CODE_PRIS", "Le code article « " + code + " » est déjà utilisé.");
        });
        a.setCode(code);
        a.setLibelle(obligatoire(s.libelle(), "Le libellé"));
        a.setDescription(Versions.nettoyer(s.description()));
        if (!a.getCategorie().getId().equals(s.categorieId())) {
            a.setCategorie(categorie(s.categorieId()));
        }
        a.setUnite(obligatoire(s.unite(), "L'unité"));
        a.setSeuilAlerte(seuil(s.seuilAlerte()));
        if (s.actif() != null) {
            a.setActif(s.actif());
        }
        consigne(a, s);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION, "Modification de l'article « " + a.getLibelle() + " »")
                .entite("article", a.getId()).avant(avant).apres(instantane(a)).construire());
        return a;
    }

    /**
     * Reprise du catalogue (STK-06) depuis un fichier CSV « code ; libellé ; catégorie ; unité ;
     * seuil ; description » (catégorie = son code). Tout ou rien : la moindre erreur annule l'import.
     *
     * @return le nombre d'articles créés
     */
    @Transactional
    public int importerArticles(byte[] fichier) {
        List<LecteurCsv.Ligne> lignes = LecteurCsv.lire(fichier, "code");
        List<String> erreurs = new java.util.ArrayList<>();
        java.util.Set<String> codes = new java.util.HashSet<>();
        List<Article> nouveaux = new java.util.ArrayList<>();
        for (LecteurCsv.Ligne l : lignes) {
            String ou = "Ligne " + l.numero() + " : ";
            try {
                String code = code(l.valeur(0), 30);
                if (!codes.add(code) || articles.trouverParCode(code).isPresent()) {
                    erreurs.add(ou + "le code « " + code + " » existe déjà.");
                    continue;
                }
                CategorieArticle c = categories.trouverParCode(l.valeur(2)).filter(CategorieArticle::isActif).orElse(null);
                if (c == null) {
                    erreurs.add(ou + "catégorie « " + l.valeur(2) + " » inconnue.");
                    continue;
                }
                int seuil = l.valeur(4).isBlank() ? 0 : Integer.parseInt(l.valeur(4));
                Article a = new Article(code, obligatoire(l.valeur(1), "Le libellé"), c, obligatoire(l.valeur(3), "L'unité"),
                        seuil(seuil));
                a.setDescription(Versions.nettoyer(l.valeur(5)));
                nouveaux.add(a);
            } catch (NumberFormatException e) {
                erreurs.add(ou + "seuil « " + l.valeur(4) + " » invalide.");
            } catch (ErreurMetier e) {
                erreurs.add(ou + e.getMessage());
            }
        }
        if (!erreurs.isEmpty()) {
            throw LecteurCsv.erreurs(erreurs);
        }
        articles.saveAll(nouveaux);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION,
                        "Import du catalogue : " + nouveaux.size() + " article(s) créé(s)")
                .entite("article", null)
                .apres(Map.of("codes", nouveaux.stream().map(Article::getCode).toList()))
                .construire());
        return nouveaux.size();
    }

    /** Contenant consigné (D-47) : la consigne n'a de sens que pour un article consigné. */
    private static void consigne(Article a, SaisieArticle s) {
        if (s.montantConsigne() != null && s.montantConsigne().signum() < 0) {
            throw new ErreurMetier("CONSIGNE_INVALIDE", "Le montant de la consigne ne peut pas être négatif.");
        }
        if (s.consigne() != null) {
            a.setConsigne(s.consigne());
        }
        a.setMontantConsigne(a.isConsigne() ? s.montantConsigne() : null);
    }

    private CategorieArticle categorie(Long id) {
        return categories.findById(id == null ? -1L : id).filter(CategorieArticle::isActif)
                .orElseThrow(() -> new ErreurMetier("CATEGORIE_INCONNUE", "Choisissez une catégorie active."));
    }

    /** Seuil d'alerte, jamais négatif ; 0 par défaut. */
    private static int seuil(Integer seuil) {
        if (seuil != null && seuil < 0) {
            throw new ErreurMetier("SEUIL_INVALIDE", "Le seuil d'alerte ne peut pas être négatif.");
        }
        return seuil == null ? 0 : seuil;
    }

    /** Code nettoyé et mis en majuscules, ou une erreur s'il est mal formé. */
    private static String code(String code, int max) {
        String c = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!c.matches("[A-Z0-9][A-Z0-9_.-]{0," + (max - 1) + "}")) {
            throw new ErreurMetier("CODE_INVALIDE", "Le code s'écrit en majuscules, chiffres, point, - et _ ("
                    + max + " caractères au plus).");
        }
        return c;
    }

    /** Texte nettoyé d'un champ obligatoire, ou une erreur qui nomme le champ. */
    private static String obligatoire(String valeur, String champ) {
        if (valeur == null || valeur.isBlank()) {
            throw new ErreurMetier("CHAMP_VIDE", champ + " est obligatoire.");
        }
        return valeur.trim();
    }

    /** État de la catégorie gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(CategorieArticle c) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("code", c.getCode());
        v.put("libelle", c.getLibelle());
        v.put("actif", c.isActif());
        return v;
    }

    /** État de l'article gardé dans le journal d'audit. */
    static Map<String, Object> instantane(Article a) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("code", a.getCode());
        v.put("libelle", a.getLibelle());
        v.put("categorie", a.getCategorie().getCode());
        v.put("unite", a.getUnite());
        v.put("seuil_alerte", a.getSeuilAlerte());
        v.put("actif", a.isActif());
        v.put("consigne", a.isConsigne());
        if (a.getMontantConsigne() != null) {
            v.put("montant_consigne", a.getMontantConsigne());
        }
        return v;
    }
}
