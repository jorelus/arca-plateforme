package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.DistributionDotationDepot;
import ht.arca.plateforme.stock.depot.DotationDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.DistributionDotation;
import ht.arca.plateforme.stock.domaine.Dotation;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.Periodicite;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dotations régulières (D-50) : l'eau, par exemple, est remise à chaque service selon une quantité
 * fixée par semaine ou par mois, sans demande ni validation. Le gestionnaire du magasin distribue
 * la dotation de la période en cours ; une période ne se distribue qu'une fois, et jamais au-delà
 * du stock (RG-14). Les besoins en plus passent par une demande de fournitures ordinaire.
 */
@Service
public class DotationService {

    private final DotationDepot dotations;
    private final DistributionDotationDepot distributions;
    private final ArticleDepot articles;
    private final DirectionDepot directions;
    private final MagasinService magasins;
    private final MouvementsStock stock;
    private final DroitsService droits;
    private final JournalAudit audit;

    public DotationService(DotationDepot dotations, DistributionDotationDepot distributions, ArticleDepot articles,
                           DirectionDepot directions, MagasinService magasins, MouvementsStock stock,
                           DroitsService droits, JournalAudit audit) {
        this.dotations = dotations;
        this.distributions = distributions;
        this.articles = articles;
        this.directions = directions;
        this.magasins = magasins;
        this.stock = stock;
        this.droits = droits;
        this.audit = audit;
    }

    public record Saisie(Long directionId, Long articleId, Integer quantite, Periodicite periodicite, Boolean actif) {
    }

    /** Une dotation et ce qui en a été remis pour la période en cours. */
    public record Situation(Dotation dotation, String direction, String periode, DistributionDotation distribution,
                            int enStock) {
    }

    public enum Resultat { DISTRIBUEE, DEJA_DISTRIBUEE, STOCK_INSUFFISANT }

    public record Bilan(Long dotationId, String direction, String article, Resultat resultat) {
    }

    @Transactional(readOnly = true)
    public List<Situation> lister(Long magasinId) {
        magasins.consulte(magasinId);
        LocalDate jour = droits.aujourdhui();
        return dotations.duMagasin(magasinId).stream().map(d -> situation(d, jour)).toList();
    }

    /** Crée une dotation régulière ; une seule par entité et par article dans un magasin. */
    @Transactional
    public Situation creer(Long magasinId, Saisie s) {
        Magasin magasin = magasins.gere(magasinId);
        Direction beneficiaire = directions.findById(s.directionId() == null ? -1L : s.directionId())
                .filter(Direction::isActif)
                .orElseThrow(() -> new ErreurMetier("DIRECTION_INCONNUE", "Choisissez un service ou une direction actif."));
        Article a = articles.findById(s.articleId() == null ? -1L : s.articleId()).filter(Article::isActif)
                .orElseThrow(() -> new ErreurMetier("ARTICLE_INCONNU", "Article inconnu ou désactivé."));
        dotations.trouver(magasinId, beneficiaire.getId(), a.getId()).ifPresent(d -> {
            throw new ErreurMetier("DOTATION_EXISTANTE", "« " + beneficiaire.getLibelle() + " » a déjà une dotation de « "
                    + a.getLibelle() + " » : modifiez-la.");
        });
        Dotation d = dotations.save(new Dotation(magasin, beneficiaire.getId(), a, quantite(s.quantite()),
                periodicite(s.periodicite())));
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION, "Dotation de « " + a.getLibelle()
                        + " » pour « " + beneficiaire.getLibelle() + " »")
                .entite("dotation", d.getId()).apres(instantane(d)).construire());
        return situation(d, droits.aujourdhui());
    }

    /** Modifie une dotation. */
    @Transactional
    public Situation modifier(Long id, Saisie s, Integer version) {
        Dotation d = dotations.findById(id).orElseThrow(DotationService::introuvable);
        magasins.gere(d.getMagasin().getId());
        Versions.verifier(Dotation.class, d.getVersion(), version);
        Map<String, Object> avant = instantane(d);
        d.setQuantite(quantite(s.quantite()));
        d.setPeriodicite(periodicite(s.periodicite()));
        if (s.actif() != null) {
            d.setActif(s.actif());
        }
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION, "Modification de la dotation de « "
                        + d.getArticle().getLibelle() + " » pour « " + nom(d.getDirectionId()) + " »")
                .entite("dotation", d.getId()).avant(avant).apres(instantane(d)).construire());
        return situation(d, droits.aujourdhui());
    }

    /**
     * Remet la dotation de la période en cours. La quantité peut être inférieure à la dotation
     * (stock juste, par exemple) ; elle n'est jamais supérieure.
     */
    @Transactional
    public Situation distribuer(Long id, Integer quantite, String observations) {
        Dotation d = dotations.findById(id).orElseThrow(DotationService::introuvable);
        magasins.gere(d.getMagasin().getId());
        if (!d.isActif()) {
            throw new ErreurMetier("DOTATION_SUSPENDUE", "Cette dotation est suspendue.");
        }
        int q = quantite == null ? d.getQuantite() : quantite;
        if (q <= 0 || q > d.getQuantite()) {
            throw new ErreurMetier("QUANTITE_INVALIDE", "Remettez entre 1 et " + d.getQuantite() + " "
                    + d.getArticle().getUnite() + ".");
        }
        remettre(d, q, observations, droits.aujourdhui());
        return situation(d, droits.aujourdhui());
    }

    /**
     * Distribue en une fois toutes les dotations actives de la période qui ne l'ont pas encore été.
     * Une dotation que le stock ne couvre pas entièrement est laissée de côté et signalée.
     */
    @Transactional
    public List<Bilan> distribuerTout(Long magasinId) {
        magasins.gere(magasinId);
        LocalDate jour = droits.aujourdhui();
        List<Bilan> bilan = new ArrayList<>();
        for (Dotation d : dotations.duMagasin(magasinId)) {
            if (!d.isActif()) {
                continue;
            }
            String nom = nom(d.getDirectionId());
            Resultat r;
            if (distributions.findByDotationIdAndPeriode(d.getId(), d.getPeriodicite().periode(jour)).isPresent()) {
                r = Resultat.DEJA_DISTRIBUEE;
            } else if (stock.quantite(magasinId, d.getArticle().getId()) < d.getQuantite()) {
                r = Resultat.STOCK_INSUFFISANT;
            } else {
                remettre(d, d.getQuantite(), null, jour);
                r = Resultat.DISTRIBUEE;
            }
            bilan.add(new Bilan(d.getId(), nom, d.getArticle().getLibelle(), r));
        }
        return bilan;
    }

    /** Remet la dotation de la période et la sort du stock ; une seule remise par période. */
    private void remettre(Dotation d, int q, String observations, LocalDate jour) {
        String periode = d.getPeriodicite().periode(jour);
        if (distributions.findByDotationIdAndPeriode(d.getId(), periode).isPresent()) {
            throw new ErreurMetier("DEJA_DISTRIBUEE", "La dotation de « " + d.getArticle().getLibelle() + " » pour « "
                    + nom(d.getDirectionId()) + " » est déjà remise pour la période " + periode + ".");
        }
        DistributionDotation dist = distributions.save(new DistributionDotation(d, periode, q,
                Versions.nettoyer(observations)));
        stock.appliquer(d.getMagasin(), d.getArticle(), TypeMouvement.SORTIE, -q, m -> {
            m.setDistributionDotationId(dist.getId());
            m.setDirectionBeneficiaireId(d.getDirectionId());
            m.setMotif("Dotation " + periode);
        });
        Map<String, Object> apres = new LinkedHashMap<>();
        apres.put("article", d.getArticle().getCode());
        apres.put("beneficiaire_id", d.getDirectionId());
        apres.put("periode", periode);
        apres.put("quantite", q);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION, "Remise de la dotation " + periode
                        + " : " + q + " " + d.getArticle().getUnite() + " de « " + d.getArticle().getLibelle()
                        + " » à « " + nom(d.getDirectionId()) + " »")
                .entite("dotation", d.getId()).apres(apres).construire());
    }

    /** La dotation, sa remise de la période en cours et le stock disponible. */
    private Situation situation(Dotation d, LocalDate jour) {
        String periode = d.getPeriodicite().periode(jour);
        return new Situation(d, nom(d.getDirectionId()), periode,
                distributions.findByDotationIdAndPeriode(d.getId(), periode).orElse(null),
                stock.quantite(d.getMagasin().getId(), d.getArticle().getId()));
    }

    private String nom(Long directionId) {
        return directions.findById(directionId).map(Direction::getLibelle).orElse("?");
    }

    /** Quantité, toujours supérieure à zéro. */
    private static int quantite(Integer q) {
        if (q == null || q <= 0) {
            throw new ErreurMetier("QUANTITE_INVALIDE", "La quantité de la dotation doit être supérieure à zéro.");
        }
        return q;
    }

    /** Périodicité, obligatoire. */
    private static Periodicite periodicite(Periodicite p) {
        if (p == null) {
            throw new ErreurMetier("PERIODICITE_VIDE", "Choisissez une périodicité : chaque semaine ou chaque mois.");
        }
        return p;
    }

    /** État de la dotation gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Dotation d) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("magasin", d.getMagasin().getCode());
        v.put("beneficiaire_id", d.getDirectionId());
        v.put("article", d.getArticle().getCode());
        v.put("quantite", d.getQuantite());
        v.put("periodicite", d.getPeriodicite().name());
        v.put("actif", d.isActif());
        return v;
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Dotation introuvable.");
    }
}
