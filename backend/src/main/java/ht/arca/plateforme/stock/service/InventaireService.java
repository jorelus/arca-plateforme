package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.EtatStockRequetes;
import ht.arca.plateforme.stock.depot.InventaireDepot;
import ht.arca.plateforme.stock.depot.MouvementDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Inventaire;
import ht.arca.plateforme.stock.domaine.LigneInventaire;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.NatureInventaire;
import ht.arca.plateforme.stock.domaine.StatutInventaire;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inventaires (STK-05) et reprise de l'inventaire initial (STK-06).
 *
 * <p>À l'ouverture, la quantité théorique de chaque article actif est relevée. Tant que
 * l'inventaire est en cours, les entrées et les sorties du magasin sont suspendues (voir
 * {@link GardeInventaire}) : la quantité théorique reste juste. À la validation, chaque écart devient
 * un mouvement d'ajustement ; dans un inventaire périodique, tout écart doit être justifié.
 * La reprise ne s'ouvre que sur un magasin qui n'a encore aucun mouvement.
 */
@Service
public class InventaireService {

    private final InventaireDepot inventaires;
    private final ArticleDepot articles;
    private final MouvementDepot mouvements;
    private final EtatStockRequetes etat;
    private final MagasinService magasins;
    private final MouvementsStock stock;
    private final JournalAudit audit;
    private final Clock horloge;

    public InventaireService(InventaireDepot inventaires, ArticleDepot articles, MouvementDepot mouvements,
                             EtatStockRequetes etat, MagasinService magasins, MouvementsStock stock,
                             JournalAudit audit, Clock horloge) {
        this.inventaires = inventaires;
        this.articles = articles;
        this.mouvements = mouvements;
        this.etat = etat;
        this.magasins = magasins;
        this.stock = stock;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Comptage(Long articleId, String codeArticle, Integer quantiteComptee, String justification) {
    }

    /** Ouvre un inventaire. La reprise initiale n'est possible qu'avant tout mouvement du magasin. */
    @Transactional
    public Inventaire ouvrir(Long magasinId, NatureInventaire nature, String observations) {
        Magasin m = magasins.gere(magasinId);
        if (inventaires.enCours(magasinId).isPresent()) {
            throw new ErreurMetier("INVENTAIRE_EN_COURS", "Un inventaire est déjà en cours dans ce magasin.");
        }
        if (nature == NatureInventaire.REPRISE && mouvements.existsByMagasinId(magasinId)) {
            throw new ErreurMetier("REPRISE_IMPOSSIBLE", "La reprise de l'inventaire initial se fait avant tout "
                    + "mouvement du magasin. Faites un inventaire périodique.");
        }
        Inventaire inv = new Inventaire(m, nature == null ? NatureInventaire.PERIODIQUE : nature, horloge.instant(),
                connecte().id(), Versions.nettoyer(observations));
        // Les articles du magasin, même à zéro ; un article compté en plus s'ajoute à la saisie.
        etat.articlesDuMagasin(magasinId).forEach(q ->
                inv.ajouterLigne(articles.getReferenceById(q.articleId()), q.quantite()));
        inventaires.save(inv);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION,
                        (inv.getNature() == NatureInventaire.REPRISE ? "Ouverture de la reprise de l'inventaire initial"
                                : "Ouverture d'un inventaire") + " du magasin « " + m.getLibelle() + " »")
                .entite("inventaire", inv.getId())
                .apres(Map.of("magasin", m.getCode(), "nature", inv.getNature().name(), "articles", inv.getLignes().size()))
                .construire());
        return charge(inv);
    }

    /** Enregistre des comptages (saisie à l'écran). Une quantité vide efface le comptage. */
    @Transactional
    public Inventaire compter(Long id, List<Comptage> comptages) {
        Inventaire inv = enCours(id);
        List<String> erreurs = new ArrayList<>();
        int n = 0;
        for (Comptage c : comptages == null ? List.<Comptage>of() : comptages) {
            n++;
            appliquer(inv, c, "Ligne " + n, erreurs);
        }
        if (!erreurs.isEmpty()) {
            throw new ErreurMetier("COMPTAGE_INVALIDE", String.join(" ", erreurs));
        }
        return charge(inv);
    }

    /**
     * Importe des comptages depuis un fichier CSV « code ; quantité ; justification » (STK-06 :
     * reprise sans ressaisie). Tout ou rien : la moindre erreur annule l'import.
     */
    @Transactional
    public Inventaire importer(Long id, byte[] fichier) {
        Inventaire inv = enCours(id);
        List<String> erreurs = new ArrayList<>();
        for (LecteurCsv.Ligne l : LecteurCsv.lire(fichier, "code")) {
            Integer q = null;
            String brute = l.valeur(1);
            if (!brute.isBlank()) {
                try {
                    q = Integer.valueOf(brute.replace(" ", "").replace(" ", ""));
                } catch (NumberFormatException e) {
                    erreurs.add("Ligne " + l.numero() + " : quantité « " + brute + " » invalide.");
                    continue;
                }
            }
            appliquer(inv, new Comptage(null, l.valeur(0), q, l.valeur(2)), "Ligne " + l.numero(), erreurs);
        }
        if (!erreurs.isEmpty()) {
            throw LecteurCsv.erreurs(erreurs);
        }
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION,
                        "Import de comptages dans l'inventaire n° " + inv.getId())
                .entite("inventaire", inv.getId()).construire());
        return charge(inv);
    }

    /** Reporte un comptage sur l'inventaire ; une ligne en erreur est signalée sans arrêter les autres. */
    private void appliquer(Inventaire inv, Comptage c, String ou, List<String> erreurs) {
        Article a = c.articleId() != null ? articles.findById(c.articleId()).orElse(null)
                : c.codeArticle() == null || c.codeArticle().isBlank() ? null
                : articles.trouverParCode(c.codeArticle().trim()).orElse(null);
        if (a == null) {
            erreurs.add(ou + " : article « " + (c.codeArticle() != null ? c.codeArticle() : c.articleId())
                    + " » inconnu.");
            return;
        }
        if (c.quantiteComptee() != null && c.quantiteComptee() < 0) {
            erreurs.add(ou + " : la quantité comptée de « " + a.getCode() + " » ne peut pas être négative.");
            return;
        }
        // Un article créé après l'ouverture s'ajoute avec sa quantité actuelle (entrées suspendues : 0).
        LigneInventaire ligne = inv.ligne(a.getId())
                .orElseGet(() -> inv.ajouterLigne(a, stock.quantite(inv.getMagasin().getId(), a.getId())));
        ligne.setQuantiteComptee(c.quantiteComptee());
        ligne.setJustification(Versions.nettoyer(c.justification()));
    }

    /**
     * Valide l'inventaire : chaque écart devient un mouvement (AJUSTEMENT, ou REPRISE pour
     * l'inventaire initial). Dans un inventaire périodique, chaque article doit être compté et
     * chaque écart justifié (STK-05). Dans une reprise, un article non compté reste à zéro.
     */
    @Transactional
    public Inventaire valider(Long id) {
        Inventaire inv = enCours(id);
        boolean reprise = inv.getNature() == NatureInventaire.REPRISE;
        List<String> erreurs = new ArrayList<>();
        for (LigneInventaire l : inv.getLignes()) {
            if (!reprise && l.getQuantiteComptee() == null) {
                erreurs.add("« " + l.getArticle().getLibelle() + " » n'est pas compté.");
            } else if (!reprise && l.getEcart() != 0 && l.getJustification() == null) {
                erreurs.add("Justifiez l'écart de " + l.getEcart() + " sur « " + l.getArticle().getLibelle() + " ».");
            }
        }
        if (!erreurs.isEmpty()) {
            throw new ErreurMetier("INVENTAIRE_INCOMPLET", String.join(" ", erreurs.subList(0, Math.min(erreurs.size(), 20)))
                    + (erreurs.size() > 20 ? " … et " + (erreurs.size() - 20) + " autre(s)." : ""));
        }
        List<Map<String, Object>> ecarts = new ArrayList<>();
        for (LigneInventaire l : inv.getLignes()) {
            int actuelle = stock.quantite(inv.getMagasin().getId(), l.getArticle().getId());
            if (l.getQuantiteComptee() == null || l.getQuantiteComptee() == actuelle) {
                continue;
            }
            int variation = l.getQuantiteComptee() - actuelle;
            stock.appliquer(inv.getMagasin(), l.getArticle(), reprise ? TypeMouvement.REPRISE : TypeMouvement.AJUSTEMENT,
                    variation, m -> {
                        m.setInventaireId(inv.getId());
                        m.setMotif(reprise ? "Reprise de l'inventaire initial" : l.getJustification());
                    });
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("article", l.getArticle().getCode());
            e.put("theorique", actuelle);
            e.put("compte", l.getQuantiteComptee());
            if (l.getJustification() != null) {
                e.put("justification", l.getJustification());
            }
            ecarts.add(e);
        }
        inv.clore(StatutInventaire.VALIDE, horloge.instant(), connecte().id(), null);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION,
                        "Validation de l'inventaire n° " + inv.getId() + " : " + ecarts.size() + " écart(s)")
                .entite("inventaire", inv.getId())
                .apres(Map.of("statut", inv.getStatut().name(), "ecarts", ecarts))
                .construire());
        return charge(inv);
    }

    /** Abandonne l'inventaire, avec un motif : les quantités du stock ne changent pas. */
    @Transactional
    public Inventaire abandonner(Long id, String motif) {
        Inventaire inv = enCours(id);
        if (motif == null || motif.isBlank()) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Le motif de l'abandon est obligatoire.");
        }
        inv.clore(StatutInventaire.ABANDONNE, horloge.instant(), connecte().id(), motif.trim());
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.ANNULATION,
                        "Abandon de l'inventaire n° " + inv.getId() + " : " + motif.trim())
                .entite("inventaire", inv.getId()).construire());
        return charge(inv);
    }

    @Transactional(readOnly = true)
    public Inventaire consulter(Long id) {
        Inventaire inv = inventaires.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Inventaire introuvable."));
        magasins.consulte(inv.getMagasin().getId());
        return charge(inv);
    }

    @Transactional(readOnly = true)
    public List<Inventaire> lister(Long magasinId) {
        magasins.consulte(magasinId);
        return inventaires.duMagasin(magasinId);
    }

    /** L'inventaire, verrouillé, s'il est encore en cours et que l'agent connecté gère le magasin. */
    private Inventaire enCours(Long id) {
        Inventaire inv = inventaires.verrouiller(id).orElseThrow(() -> ErreurMetier.introuvable("Inventaire introuvable."));
        magasins.gere(inv.getMagasin().getId());
        if (inv.getStatut() != StatutInventaire.EN_COURS) {
            throw new ErreurMetier("INVENTAIRE_CLOS", "Cet inventaire est clos.");
        }
        return inv;
    }

    private static Inventaire charge(Inventaire inv) {
        inv.getLignes().forEach(l -> l.getArticle().getLibelle());
        inv.getMagasin().getLibelle();
        return inv;
    }

    /** L'agent connecté, ou un refus. */
    private static UtilisateurConnecte connecte() {
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        if (u == null) {
            throw ErreurMetier.interdit("Connexion requise.");
        }
        return u;
    }
}
