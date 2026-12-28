package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.Destinataires;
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
import ht.arca.plateforme.vehicules.depot.PieceEntretienDepot;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.PieceEntretien;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pièces du Stock pour un entretien (VEH-04), comme pour les maintenances du Patrimoine (Orelus,
 * 10 déc.) : le gestionnaire du parc les demande ; le gestionnaire de stock du magasin les sert, sans
 * validation du chef ni du directeur. Le service passe par {@link MouvementsStock} : stock jamais
 * négatif (RG-14), mouvement inscrit, seuil d'alerte surveillé.
 */
@Service
public class PieceEntretienService {

    private final PieceEntretienDepot pieces;
    private final EntretienVehiculeService entretiens;
    private final VehiculeService vehicules;
    private final ParcService parc;
    private final ArticleDepot articles;
    private final MagasinService magasins;
    private final MouvementsStock stock;
    private final DroitsService droits;
    private final Destinataires destinataires;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public PieceEntretienService(PieceEntretienDepot pieces, EntretienVehiculeService entretiens,
                                 VehiculeService vehicules, ParcService parc,
                                 ArticleDepot articles, MagasinService magasins, MouvementsStock stock,
                                 DroitsService droits, Destinataires destinataires,
                                 NotificationService notifications, JournalAudit audit, Clock horloge) {
        this.pieces = pieces;
        this.entretiens = entretiens;
        this.vehicules = vehicules;
        this.parc = parc;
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
    public record Ligne(PieceEntretien piece, Article article, EntretienVehicule entretien, Vehicule vehicule) {
    }

    /** Demande une pièce au magasin principal pour un entretien non terminé. */
    @Transactional
    public PieceEntretien demander(Long entretienId, Long articleId, Integer quantite) {
        EntretienVehicule e = entretiens.gere(entretienId);
        Vehicule v = vehicules.trouver(e.getVehiculeId());
        if (e.getStatut() == StatutEntretien.TERMINE) {
            throw new ErreurMetier("ENTRETIEN_TERMINE", "Cet entretien est terminé.");
        }
        if (quantite == null || quantite < 1) {
            throw new ErreurMetier("QUANTITE_INVALIDE", "Demandez au moins une unité.");
        }
        Article a = articles.findById(articleId == null ? -1L : articleId)
                .orElseThrow(() -> new ErreurMetier("ARTICLE_INCONNU", "Article inconnu au catalogue du Stock."));
        Magasin magasin = magasins.principal();
        PieceEntretien p = pieces.save(new PieceEntretien(e.getId(), a.getId(), quantite));
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION,
                        "Demande de " + quantite + " " + a.getUnite() + " « " + a.getLibelle() + " » pour le véhicule " + v.getImmatriculation())
                .entite("piece_entretien", p.getId()).construire());
        Set<Long> magasiniers = new LinkedHashSet<>(droits.titulaires(PermissionsStock.GERER, magasin.getDirectionId()));
        magasiniers.addAll(destinataires.pourTouteLArca(PermissionsStock.GERER, droits.aujourdhui()));
        notifications.notifierTous(magasiniers, Module.STOCK, "PIECE_A_SERVIR",
                "Pièce pour un véhicule : " + a.getLibelle(),
                quantite + " " + a.getUnite() + " pour " + v.getLibelle() + ".",
                "/stock/pieces-maintenance");
        return p;
    }

    /** Pièces demandées que le gestionnaire de stock du magasin doit servir. */
    @Transactional(readOnly = true)
    public List<Ligne> aServir() {
        magasins.gere(magasins.principal().getId());
        return pieces.findByStatutOrderById(PieceEntretien.DEMANDEE).stream().map(this::ligne).toList();
    }

    @Transactional(readOnly = true)
    public List<Ligne> deLEntretien(Long entretienId) {
        parc.exigerConsultation();
        return pieces.findByEntretienIdOrderById(entretienId).stream().map(this::ligne).toList();
    }

    /** Sert la pièce (en tout ou en partie) : une sortie de stock du magasin principal. */
    @Transactional
    public PieceEntretien servir(Long id, Integer quantite) {
        PieceEntretien p = pieces.verrouiller(id).orElseThrow(() -> ErreurMetier.introuvable("Pièce introuvable."));
        Magasin magasin = magasins.gere(magasins.principal().getId());
        if (!PieceEntretien.DEMANDEE.equals(p.getStatut())) {
            throw new ErreurMetier("DEJA_TRAITEE", "Cette demande de pièce est déjà traitée.");
        }
        int q = quantite == null ? p.getQuantite() : quantite;
        if (q < 1 || q > p.getQuantite()) {
            throw new ErreurMetier("QUANTITE_INVALIDE", "Servez entre 1 et " + p.getQuantite() + ".");
        }
        Article a = articles.findById(p.getArticleId()).orElseThrow();
        EntretienVehicule e = entretiens.trouver(p.getEntretienId());
        Vehicule v = vehicules.trouver(e.getVehiculeId());
        stock.appliquer(magasin, a, TypeMouvement.SORTIE, -q, mv -> {
            mv.setDirectionBeneficiaireId(parc.parametres().getServiceGestionnaireId());
            mv.setMotif("Entretien n° " + e.getId() + " du véhicule " + v.getImmatriculation());
        });
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        p.servir(q, magasin.getId(), moi.id(), horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION,
                        "Service de " + q + " " + a.getUnite() + " « " + a.getLibelle() + " » pour l'entretien n° " + e.getId())
                .entite("piece_entretien", p.getId()).apres(Map.of("quantite_servie", q)).construire());
        prevenir(p, "PIECE_SERVIE", a.getLibelle() + " : " + q + " " + a.getUnite() + " servie(s)",
                "Pour " + v.getLibelle() + ".");
        return p;
    }

    /** Le magasin refuse la pièce ; le demandeur est prévenu du motif. */
    @Transactional
    public PieceEntretien refuser(Long id, String motif) {
        PieceEntretien p = pieces.verrouiller(id).orElseThrow(() -> ErreurMetier.introuvable("Pièce introuvable."));
        magasins.gere(magasins.principal().getId());
        if (!PieceEntretien.DEMANDEE.equals(p.getStatut())) {
            throw new ErreurMetier("DEJA_TRAITEE", "Cette demande de pièce est déjà traitée.");
        }
        String m = Saisies.obligatoire(motif, 500, "Motif");
        p.refuser(m, CloisonnementService.utilisateurCourant().id(), horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION,
                "Refus d'une pièce pour un véhicule").entite("piece_entretien", p.getId()).construire());
        Article a = articles.findById(p.getArticleId()).orElseThrow();
        prevenir(p, "PIECE_REFUSEE", "Pièce refusée : " + a.getLibelle(), "Motif : " + m);
        return p;
    }

    /** Prévient celui qui a demandé la pièce, sauf s'il agit lui-même. */
    private void prevenir(PieceEntretien p, String type, String titre, String message) {
        if (p.getCreePar() != null && !p.getCreePar().equals(CloisonnementService.utilisateurCourant().id())) {
            notifications.notifier(p.getCreePar(), Module.VEHICULES, type, titre, message,
                    "/vehicules/parc/" + entretiens.trouver(p.getEntretienId()).getVehiculeId());
        }
    }

    private Ligne ligne(PieceEntretien p) {
        EntretienVehicule e = entretiens.trouver(p.getEntretienId());
        return new Ligne(p, articles.findById(p.getArticleId()).orElseThrow(), e, vehicules.trouver(e.getVehiculeId()));
    }
}
