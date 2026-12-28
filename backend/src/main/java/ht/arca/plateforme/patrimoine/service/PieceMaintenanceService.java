package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.Destinataires;
import ht.arca.plateforme.patrimoine.depot.MaintenanceDepot;
import ht.arca.plateforme.patrimoine.depot.PieceMaintenanceDepot;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Maintenance;
import ht.arca.plateforme.patrimoine.domaine.PieceMaintenance;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import ht.arca.plateforme.stock.service.MagasinService;
import ht.arca.plateforme.stock.service.MouvementsStock;
import ht.arca.plateforme.stock.service.PermissionsStock;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pièces de rechange des maintenances (INF-06). Décision d'Orelus (10 déc.) : le gestionnaire du bien
 * demande les pièces depuis la maintenance ; le gestionnaire de stock du magasin les sert, sans
 * validation du chef ni du directeur. Le service passe par {@link MouvementsStock} : stock jamais
 * négatif (RG-14), mouvement inscrit, seuil d'alerte surveillé.
 */
@Service
public class PieceMaintenanceService {

    private final PieceMaintenanceDepot pieces;
    private final MaintenanceDepot maintenances;
    private final BienService biens;
    private final ArticleDepot articles;
    private final MagasinService magasins;
    private final MouvementsStock stock;
    private final DroitsService droits;
    private final Destinataires destinataires;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public PieceMaintenanceService(PieceMaintenanceDepot pieces, MaintenanceDepot maintenances, BienService biens,
                                   ArticleDepot articles, MagasinService magasins, MouvementsStock stock,
                                   DroitsService droits, Destinataires destinataires,
                                   NotificationService notifications, JournalAudit audit, Clock horloge) {
        this.pieces = pieces;
        this.maintenances = maintenances;
        this.biens = biens;
        this.articles = articles;
        this.magasins = magasins;
        this.stock = stock;
        this.droits = droits;
        this.destinataires = destinataires;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** Une pièce et ce qu'il faut pour l'afficher. */
    public record Ligne(PieceMaintenance piece, Article article, Maintenance maintenance, Bien bien) {
    }

    /** Demande une pièce au magasin pour une maintenance encore en cours. */
    @Transactional
    public PieceMaintenance demander(Long maintenanceId, Long articleId, Integer quantite) {
        Maintenance m = maintenances.findById(maintenanceId)
                .orElseThrow(() -> ErreurMetier.introuvable("Maintenance introuvable."));
        Bien b;
        try {
            b = biens.gere(m.getBienId());
        } catch (ErreurMetier e) {
            throw ErreurMetier.introuvable("Maintenance introuvable.");
        }
        if (m.getDateFin() != null) {
            throw new ErreurMetier("MAINTENANCE_TERMINEE", "Cette maintenance est terminée.");
        }
        if (quantite == null || quantite < 1) {
            throw new ErreurMetier("QUANTITE_INVALIDE", "Demandez au moins une unité.");
        }
        Article a = articles.findById(articleId == null ? -1L : articleId)
                .orElseThrow(() -> new ErreurMetier("ARTICLE_INCONNU", "Article inconnu au catalogue du Stock."));
        Magasin magasin = magasins.principal();
        PieceMaintenance p = pieces.save(new PieceMaintenance(m.getId(), a.getId(), quantite));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Demande de " + quantite + " " + a.getUnite() + " « " + a.getLibelle() + " » pour le bien " + b.getNumeroInventaire())
                .entite("piece_maintenance", p.getId()).construire());
        Set<Long> magasiniers = new LinkedHashSet<>(droits.titulaires(PermissionsStock.GERER, magasin.getDirectionId()));
        magasiniers.addAll(destinataires.pourTouteLArca(PermissionsStock.GERER, LocalDate.now(horloge)));
        notifications.notifierTous(magasiniers, Module.STOCK, "PIECE_A_SERVIR",
                "Pièce pour une maintenance : " + a.getLibelle(),
                quantite + " " + a.getUnite() + " pour " + b.getNumeroInventaire() + " · " + b.getLibelle() + ".",
                "/stock/pieces-maintenance");
        return p;
    }

    /** Pièces demandées que le gestionnaire de stock du magasin doit servir. */
    @Transactional(readOnly = true)
    public List<Ligne> aServir() {
        magasins.gere(magasins.principal().getId());
        return pieces.findByStatutOrderById(PieceMaintenance.DEMANDEE).stream().map(this::ligne).toList();
    }

    /** Pièces demandées pour une maintenance. */
    @Transactional(readOnly = true)
    public List<Ligne> deLaMaintenance(Long maintenanceId) {
        Maintenance m = maintenances.findById(maintenanceId)
                .orElseThrow(() -> ErreurMetier.introuvable("Maintenance introuvable."));
        biens.visible(m.getBienId());
        return pieces.findByMaintenanceIdOrderById(maintenanceId).stream().map(this::ligne).toList();
    }

    /** Sert la pièce (en tout ou en partie) : une sortie de stock du magasin principal. */
    @Transactional
    public PieceMaintenance servir(Long id, Integer quantite) {
        PieceMaintenance p = pieces.verrouiller(id).orElseThrow(() -> ErreurMetier.introuvable("Pièce introuvable."));
        Magasin magasin = magasins.gere(magasins.principal().getId());
        if (!PieceMaintenance.DEMANDEE.equals(p.getStatut())) {
            throw new ErreurMetier("DEJA_TRAITEE", "Cette demande de pièce est déjà traitée.");
        }
        int q = quantite == null ? p.getQuantite() : quantite;
        if (q < 1 || q > p.getQuantite()) {
            throw new ErreurMetier("QUANTITE_INVALIDE", "Servez entre 1 et " + p.getQuantite() + ".");
        }
        Article a = articles.findById(p.getArticleId()).orElseThrow();
        Maintenance m = maintenances.findById(p.getMaintenanceId()).orElseThrow();
        Bien b = biens.trouver(m.getBienId());
        stock.appliquer(magasin, a, TypeMouvement.SORTIE, -q, mv -> {
            mv.setDirectionBeneficiaireId(b.getDirectionId());
            mv.setMotif("Maintenance n° " + m.getId() + " du bien " + b.getNumeroInventaire());
        });
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        p.servir(q, magasin.getId(), moi.id(), horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION,
                        "Service de " + q + " " + a.getUnite() + " « " + a.getLibelle() + " » pour la maintenance n° " + m.getId())
                .entite("piece_maintenance", p.getId()).apres(Map.of("quantite_servie", q)).construire());
        prevenir(p, "PIECE_SERVIE", a.getLibelle() + " : " + q + " " + a.getUnite() + " servie(s)",
                "Pour " + b.getNumeroInventaire() + " · " + b.getLibelle() + ".");
        return p;
    }

    /** Refuse une demande de pièce, avec un motif ; réservé au gestionnaire du magasin. */
    @Transactional
    public PieceMaintenance refuser(Long id, String motif) {
        PieceMaintenance p = pieces.verrouiller(id).orElseThrow(() -> ErreurMetier.introuvable("Pièce introuvable."));
        magasins.gere(magasins.principal().getId());
        if (!PieceMaintenance.DEMANDEE.equals(p.getStatut())) {
            throw new ErreurMetier("DEJA_TRAITEE", "Cette demande de pièce est déjà traitée.");
        }
        String m = Saisies.obligatoire(motif, 500, "Motif");
        p.refuser(m, CloisonnementService.utilisateurCourant().id(), horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION,
                "Refus d'une pièce pour une maintenance").entite("piece_maintenance", p.getId()).construire());
        Article a = articles.findById(p.getArticleId()).orElseThrow();
        prevenir(p, "PIECE_REFUSEE", "Pièce refusée : " + a.getLibelle(), "Motif : " + m);
        return p;
    }

    /** Prévient l'auteur de la demande, sauf si c'est lui qui vient d'agir. */
    private void prevenir(PieceMaintenance p, String type, String titre, String message) {
        if (p.getCreePar() != null && !p.getCreePar().equals(CloisonnementService.utilisateurCourant().id())) {
            Maintenance m = maintenances.findById(p.getMaintenanceId()).orElseThrow();
            notifications.notifier(p.getCreePar(), Module.PATRIMOINE, type, titre, message,
                    "/patrimoine/biens/" + m.getBienId());
        }
    }

    private Ligne ligne(PieceMaintenance p) {
        Maintenance m = maintenances.findById(p.getMaintenanceId()).orElseThrow();
        return new Ligne(p, articles.findById(p.getArticleId()).orElseThrow(), m, biens.trouver(m.getBienId()));
    }
}
