package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.DemandeDepot;
import ht.arca.plateforme.stock.depot.MagasinDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Demande;
import ht.arca.plateforme.stock.domaine.LigneDemande;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.NatureEtape;
import ht.arca.plateforme.stock.domaine.StatutDemande;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demandes de fournitures (STK-03, processus 4.5, séquence B.11).
 *
 * <p>Circuit (D-31, D-43, RG-15) : le chef du service demandeur valide, puis le directeur de la
 * direction demandeuse (le responsable de la direction ou de l'unité, D-44). Si le magasin relève d'une autre direction (la logistique de la DA, par
 * exemple), la validation finale revient au directeur de cette direction. Le gestionnaire du
 * magasin sert ensuite tout ou partie. Chaque étape notifie l'agent suivant et s'inscrit au journal
 * d'audit. Pour qu'aucune demande ne reste bloquée et que personne ne valide sa propre demande :
 * <ul>
 *   <li>une demande faite au niveau d'une direction (sans service) va directement au directeur ;</li>
 *   <li>l'étape dont le demandeur est lui-même le valideur est passée : la demande d'un chef de
 *       service va au directeur ; celle d'un directeur est validée d'office pour sa direction, puis
 *       va au directeur de la direction du magasin s'il s'agit d'une autre direction. L'historique
 *       le dit.</li>
 * </ul>
 */
@Service
public class DemandeService {

    private static final int RESULTATS_MAX = 100;

    private final DemandeDepot demandes;
    private final ArticleDepot articles;
    private final MagasinDepot magasinsDepot;
    private final MagasinService magasins;
    private final DirectionDepot directions;
    private final OrganigrammeService organigramme;
    private final MouvementsStock stock;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public DemandeService(DemandeDepot demandes, ArticleDepot articles, MagasinDepot magasinsDepot,
                          MagasinService magasins, DirectionDepot directions, OrganigrammeService organigramme,
                          MouvementsStock stock,
                          CloisonnementService cloisonnement, DroitsService droits, NotificationService notifications,
                          JournalAudit audit, Clock horloge) {
        this.demandes = demandes;
        this.articles = articles;
        this.magasinsDepot = magasinsDepot;
        this.magasins = magasins;
        this.directions = directions;
        this.organigramme = organigramme;
        this.stock = stock;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Ligne(Long articleId, Integer quantite) {
    }

    public record Saisie(Long directionId, Long magasinId, String objet, List<Ligne> lignes) {
    }

    public record LigneServie(Long ligneId, Integer quantite) {
    }

    /** Ce que l'agent connecté peut faire sur une demande (pour l'interface ; le serveur revérifie). */
    public record Actions(boolean valider, boolean refuser, boolean servir, boolean cloturer, boolean annuler) {
    }

    public enum Vue { MES_DEMANDES, A_VALIDER, A_SERVIR, TOUTES }

    // Création ----------------------------------------------------------------------------------

    /** Dépose une demande de fournitures pour un service, auprès du magasin choisi ou du magasin principal. */
    @Transactional
    public Demande soumettre(Saisie s) {
        UtilisateurConnecte moi = connecte();
        Long directionId = s.directionId() != null ? s.directionId() : moi.directionId();
        if (directionId == null || !cloisonnement.perimetre(PermissionsStock.DEMANDE_CREER).couvre(directionId)) {
            throw ErreurMetier.interdit("Vous ne pouvez pas faire de demande pour ce service.");
        }
        Direction service = directions.findById(directionId).filter(Direction::isActif)
                .orElseThrow(() -> new ErreurMetier("DIRECTION_INCONNUE", "Service demandeur inconnu ou retiré."));
        Magasin magasin = s.magasinId() == null ? magasins.principal()
                : magasinsDepot.findById(s.magasinId()).filter(Magasin::isActif)
                        .orElseThrow(() -> new ErreurMetier("MAGASIN_INCONNU", "Magasin inconnu ou fermé."));
        if (s.lignes() == null || s.lignes().isEmpty()) {
            throw new ErreurMetier("SANS_LIGNE", "Ajoutez au moins un article.");
        }

        Demande d = new Demande(directionId, moi.id(), magasin, Versions.nettoyer(s.objet()), horloge.instant());
        Set<Long> vus = new HashSet<>();
        for (Ligne l : s.lignes()) {
            if (l.quantite() == null || l.quantite() <= 0) {
                throw new ErreurMetier("QUANTITE_INVALIDE", "Chaque quantité demandée doit être supérieure à zéro.");
            }
            if (!vus.add(l.articleId())) {
                throw new ErreurMetier("ARTICLE_EN_DOUBLE", "Un même article apparaît deux fois : regroupez les quantités.");
            }
            Article a = articles.findById(l.articleId() == null ? -1L : l.articleId()).filter(Article::isActif)
                    .orElseThrow(() -> new ErreurMetier("ARTICLE_INCONNU", "Un des articles est inconnu ou n'est plus proposé."));
            d.ajouterLigne(a, l.quantite());
        }
        d.etape(NatureEtape.SOUMISSION, moi.id(), horloge.instant(), null);

        // Un service ou une section (D-44) ; une direction ou une unité commence chez son responsable.
        boolean niveauService = service.getType() == TypeDirection.SERVICE || service.getType() == TypeDirection.SECTION;
        if (niveauService && !aLaPermissionSur(moi, PermissionsStock.DEMANDE_VALIDER_SERVICE, directionId)) {
            d.setStatut(StatutDemande.SOUMISE);
        } else if (!aLaPermissionSur(moi, PermissionsStock.DEMANDE_VALIDER_DIRECTION, directionId)) {
            d.setStatut(StatutDemande.VALIDEE_CHEF);
            if (niveauService) {
                d.etape(NatureEtape.VALIDATION_CHEF, moi.id(), horloge.instant(),
                        "Demande du chef de service : étape passée.");
            }
        } else {
            d.etape(NatureEtape.VALIDATION_DIRECTEUR, moi.id(), horloge.instant(),
                    "Demande du directeur : validation de la direction acquise.");
            d.setStatut(apresLaDirection(d));
        }
        demandes.save(d);
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION,
                        "Demande de fournitures n° " + d.getId() + " (" + d.getLignes().size() + " article(s))")
                .entite("demande", d.getId()).apres(instantane(d)).construire());
        notifierSuivant(d, service);
        return charge(d);
    }

    // Validation --------------------------------------------------------------------------------

    /** Valide l'étape en cours, puis passe la demande à l'étape suivante. */
    @Transactional
    public Demande valider(Long id, String commentaire) {
        Demande d = demandes.verrouiller(id).orElseThrow(DemandeService::introuvable);
        UtilisateurConnecte moi = connecte();
        String permission = permissionDeValidation(d);
        exigerValideur(d, moi, permission);
        Direction service = directions.findById(d.getDirectionId()).orElseThrow();
        String par;
        switch (d.getStatut()) {
            case SOUMISE -> {
                d.setStatut(StatutDemande.VALIDEE_CHEF);
                d.etape(NatureEtape.VALIDATION_CHEF, moi.id(), horloge.instant(), Versions.nettoyer(commentaire));
                par = " par le chef de service";
            }
            case VALIDEE_CHEF -> {
                d.etape(NatureEtape.VALIDATION_DIRECTEUR, moi.id(), horloge.instant(), Versions.nettoyer(commentaire));
                d.setStatut(apresLaDirection(d));
                par = " par le directeur";
            }
            default -> {
                d.setStatut(StatutDemande.VALIDEE);
                d.etape(NatureEtape.VALIDATION_FINALE, moi.id(), horloge.instant(), Versions.nettoyer(commentaire));
                par = " par le directeur de la direction du magasin (validation finale)";
            }
        }
        tracer(d, ActionAudit.MODIFICATION, "Validation de la demande n° " + d.getId() + par);
        notifierSuivant(d, service);
        return charge(d);
    }

    /** Refuse la demande, avec un motif, et prévient le demandeur. */
    @Transactional
    public Demande refuser(Long id, String motif) {
        Demande d = demandes.verrouiller(id).orElseThrow(DemandeService::introuvable);
        UtilisateurConnecte moi = connecte();
        exigerValideur(d, moi, permissionDeValidation(d));
        String m = motifObligatoire(motif, "Le motif du refus est obligatoire.");
        d.setStatut(StatutDemande.REFUSEE);
        d.etape(NatureEtape.REFUS, moi.id(), horloge.instant(), m);
        tracer(d, ActionAudit.MODIFICATION, "Refus de la demande n° " + d.getId() + " : " + m);
        notifications.notifier(d.getDemandeurId(), Module.STOCK, "DEMANDE_REFUSEE",
                "Demande de fournitures n° " + d.getId() + " refusée", "Motif : " + m, lien(d));
        return charge(d);
    }

    /** Annule la demande : seulement par son auteur, et tant que rien n'a été servi. */
    @Transactional
    public Demande annuler(Long id, String motif) {
        Demande d = demandes.verrouiller(id).orElseThrow(DemandeService::introuvable);
        UtilisateurConnecte moi = connecte();
        if (!d.getDemandeurId().equals(moi.id())) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit("Seul le demandeur peut annuler sa demande.");
        }
        if (!d.getStatut().annulable()) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "Une demande déjà servie, close ou refusée ne s'annule plus.");
        }
        d.setStatut(StatutDemande.ANNULEE);
        d.etape(NatureEtape.ANNULATION, moi.id(), horloge.instant(), Versions.nettoyer(motif));
        tracer(d, ActionAudit.ANNULATION, "Annulation de la demande n° " + d.getId() + " par le demandeur");
        return charge(d);
    }

    // Service -----------------------------------------------------------------------------------

    /**
     * Sert tout ou partie d'une demande validée (STK-03, RG-15) : une sortie par article servi,
     * jamais au-delà du stock (RG-14) ni de la quantité demandée. Plusieurs services successifs
     * sont possibles jusqu'à ce que tout soit servi ou que la demande soit close.
     */
    @Transactional
    public Demande servir(Long id, List<LigneServie> lignes) {
        Demande d = demandes.verrouiller(id).orElseThrow(DemandeService::introuvable);
        UtilisateurConnecte moi = connecte();
        exigerGestionnaire(d);
        if (!d.getStatut().aServir()) {
            throw new ErreurMetier("NON_VALIDEE", d.getStatut().enValidation()
                    ? "La demande doit avoir reçu toutes ses validations avant d'être servie."
                    : "Cette demande n'est plus à servir.");
        }
        Map<Long, LigneDemande> parId = new HashMap<>();
        d.getLignes().forEach(l -> parId.put(l.getId(), l));
        Set<Long> vus = new HashSet<>();
        int total = 0;
        List<Map<String, Object>> trace = new ArrayList<>();
        List<String> remis = new ArrayList<>();
        for (LigneServie s : lignes == null ? List.<LigneServie>of() : lignes) {
            LigneDemande l = parId.get(s.ligneId());
            if (l == null || !vus.add(s.ligneId())) {
                throw new ErreurMetier("LIGNE_INCONNUE", "Une ligne servie n'appartient pas à cette demande.");
            }
            int q = s.quantite() == null ? 0 : s.quantite();
            if (q < 0 || q > l.getReste()) {
                throw new ErreurMetier("QUANTITE_INVALIDE", "Pour « " + l.getArticle().getLibelle()
                        + " », servez entre 0 et " + l.getReste() + " " + l.getArticle().getUnite() + ".");
            }
            if (q == 0) {
                continue;
            }
            stock.appliquer(d.getMagasin(), l.getArticle(), TypeMouvement.SORTIE, -q, m -> {
                m.setLigneDemandeId(l.getId());
                m.setDirectionBeneficiaireId(d.getDirectionId());
                m.setMotif("Demande n° " + d.getId());
            });
            l.servir(q);
            total += q;
            remis.add(l.getArticle().getLibelle() + " : " + q + " " + l.getArticle().getUnite());
            trace.add(Map.of("article", l.getArticle().getCode(), "quantite", q));
        }
        if (total == 0) {
            throw new ErreurMetier("RIEN_A_SERVIR", "Indiquez au moins une quantité à servir.");
        }
        d.setStatut(d.toutServi() ? StatutDemande.SERVIE : StatutDemande.PARTIELLEMENT_SERVIE);
        d.etapeDeService(moi.id(), horloge.instant(), String.join(", ", remis));
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION,
                        "Service de la demande n° " + d.getId() + (d.getStatut() == StatutDemande.SERVIE ? " (complet)" : " (partiel)"))
                .entite("demande", d.getId())
                .apres(Map.of("statut", d.getStatut().name(), "sorties", trace))
                .construire());
        notifications.notifier(d.getDemandeurId(), Module.STOCK, "DEMANDE_SERVIE",
                "Demande de fournitures n° " + d.getId() + (d.getStatut() == StatutDemande.SERVIE
                        ? " servie" : " servie en partie"),
                "Vos fournitures sont prêtes au magasin « " + d.getMagasin().getLibelle() + " ».", lien(d));
        return charge(d);
    }

    /** Clôt une demande validée qui ne sera pas (entièrement) servie, avec un motif. */
    @Transactional
    public Demande cloturer(Long id, String motif) {
        Demande d = demandes.verrouiller(id).orElseThrow(DemandeService::introuvable);
        UtilisateurConnecte moi = connecte();
        exigerGestionnaire(d);
        if (!d.getStatut().aServir()) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "Seule une demande validée, pas encore entièrement servie, se clôt.");
        }
        String m = motifObligatoire(motif, "Le motif de la clôture est obligatoire.");
        d.setStatut(StatutDemande.CLOTUREE);
        d.etape(NatureEtape.CLOTURE, moi.id(), horloge.instant(), m);
        tracer(d, ActionAudit.MODIFICATION, "Clôture de la demande n° " + d.getId() + " : " + m);
        notifications.notifier(d.getDemandeurId(), Module.STOCK, "DEMANDE_CLOTUREE",
                "Demande de fournitures n° " + d.getId() + " close", "Le reste ne sera pas servi. Motif : " + m, lien(d));
        return charge(d);
    }

    // Consultation ------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Demande consulter(Long id) {
        Demande d = demandes.findById(id).orElseThrow(DemandeService::introuvable);
        exigerVisible(d, connecte());
        return charge(d);
    }

    /** Demandes de la vue choisie, limitées à ce que l'agent connecté a le droit de voir. */
    @Transactional(readOnly = true)
    public Page<Demande> lister(Vue vue, Collection<StatutDemande> statuts, Long directionId, Pageable page) {
        UtilisateurConnecte moi = connecte();
        Collection<StatutDemande> filtre = statuts == null || statuts.isEmpty()
                ? Arrays.asList(StatutDemande.values()) : statuts;
        Pageable p = page.getPageSize() > RESULTATS_MAX ? Pageable.ofSize(RESULTATS_MAX) : page;
        Page<Demande> resultat = switch (vue == null ? Vue.TOUTES : vue) {
            case MES_DEMANDES -> demandes.duDemandeur(moi.id(), filtre, p);
            case A_VALIDER -> {
                Perimetre chef = cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_SERVICE);
                Perimetre directeur = cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_DIRECTION);
                yield demandes.aValider(chef.touteLArca(), nonVide(chef.directions()), directeur.touteLArca(),
                        nonVide(directeur.directions()), moi.id(), nonVide(magasinsCouverts(directeur)), p);
            }
            case A_SERVIR -> {
                Perimetre gerer = cloisonnement.perimetre(PermissionsStock.GERER);
                yield demandes.aServir(gerer.touteLArca(), nonVide(magasinsCouverts(gerer)), p);
            }
            case TOUTES -> {
                Perimetre parDirection = union(cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_SERVICE),
                        cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_DIRECTION),
                        cloisonnement.perimetre(PermissionsStock.CONSULTER));
                Perimetre parMagasin = union(cloisonnement.perimetre(PermissionsStock.GERER),
                        cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_DIRECTION));
                yield demandes.visibles(parDirection.touteLArca(), moi.id(), nonVide(parDirection.directions()),
                        nonVide(magasinsCouverts(parMagasin)), filtre, directionId, p);
            }
        };
        resultat.forEach(d -> d.getLignes().size());
        return resultat;
    }

    /** Ce que l'agent connecté peut faire sur cette demande : l'interface n'affiche que ces boutons. */
    @Transactional(readOnly = true)
    public Actions actions(Demande d) {
        UtilisateurConnecte moi = connecte();
        boolean valideur = false;
        if (d.getStatut().enValidation()) {
            valideur = !d.getDemandeurId().equals(moi.id())
                    && cloisonnement.perimetre(permissionDeValidation(d)).couvre(directionValidee(d));
        }
        boolean gestionnaire = d.getStatut().aServir()
                && cloisonnement.perimetre(PermissionsStock.GERER).couvre(d.getMagasin().getDirectionId());
        boolean annulable = d.getDemandeurId().equals(moi.id()) && d.getStatut().annulable();
        return new Actions(valideur, valideur, gestionnaire, gestionnaire, annulable);
    }

    // Outils ------------------------------------------------------------------------------------

    /** Charge ce que l'interface affiche, avant la fin de la transaction. */
    private static Demande charge(Demande d) {
        d.getLignes().forEach(l -> l.getArticle().getLibelle());
        d.getEtapes().size();
        d.getMagasin().getLibelle();
        return d;
    }

    /** Permission exigée par l'étape de validation en cours. */
    private static String permissionDeValidation(Demande d) {
        return switch (d.getStatut()) {
            case SOUMISE -> PermissionsStock.DEMANDE_VALIDER_SERVICE;
            case VALIDEE_CHEF, VALIDEE_DIRECTION -> PermissionsStock.DEMANDE_VALIDER_DIRECTION;
            default -> throw new ErreurMetier("ETAT_INCOMPATIBLE", "Cette demande n'est plus en attente de validation.");
        };
    }

    /** La direction sur laquelle porte l'étape en cours : la demandeuse, ou celle du magasin à la fin. */
    private static Long directionValidee(Demande d) {
        return d.getStatut() == StatutDemande.VALIDEE_DIRECTION ? d.getMagasin().getDirectionId() : d.getDirectionId();
    }

    /**
     * Après la validation de la direction demandeuse : la demande est acquise si le magasin relève
     * de la même direction, sinon elle attend le directeur de la direction du magasin (D-43).
     */
    private StatutDemande apresLaDirection(Demande d) {
        Long demandeuse = directionDe(d.getDirectionId());
        Long duMagasin = directionDe(d.getMagasin().getDirectionId());
        return demandeuse != null && demandeuse.equals(duMagasin)
                ? StatutDemande.VALIDEE : StatutDemande.VALIDEE_DIRECTION;
    }

    /** Direction ou unité dont relève l'entité (D-44) ; l'entité elle-même pour la Direction générale. */
    private Long directionDe(Long entiteId) {
        return organigramme.entiteDeRangDirection(entiteId).map(Direction::getId).orElse(entiteId);
    }

    /** Refuse si l'agent connecté n'est pas le valideur attendu, ou si c'est sa propre demande. */
    private void exigerValideur(Demande d, UtilisateurConnecte moi, String permission) {
        if (!cloisonnement.perimetre(permission).couvre(directionValidee(d))) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit(switch (d.getStatut()) {
                case SOUMISE -> "Cette demande attend la validation du chef du service demandeur.";
                case VALIDEE_CHEF -> "Cette demande attend la validation du directeur.";
                default -> "Cette demande attend la validation finale du directeur de la direction du magasin.";
            });
        }
        if (d.getDemandeurId().equals(moi.id())) {
            throw ErreurMetier.interdit("Vous ne pouvez pas valider votre propre demande.");
        }
    }

    /** Refuse si l'agent connecté ne gère pas le magasin de la demande. */
    private void exigerGestionnaire(Demande d) {
        if (!cloisonnement.perimetre(PermissionsStock.GERER).couvre(d.getMagasin().getDirectionId())) {
            exigerVisible(d, connecte());
            throw ErreurMetier.interdit("Seul le gestionnaire du magasin sert ou clôt une demande.");
        }
    }

    /** Une demande hors de vue est « introuvable » (RG-05) : on ne révèle pas son existence. */
    private void exigerVisible(Demande d, UtilisateurConnecte moi) {
        boolean visible = d.getDemandeurId().equals(moi.id())
                || cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_SERVICE).couvre(d.getDirectionId())
                || cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_DIRECTION).couvre(d.getDirectionId())
                || cloisonnement.perimetre(PermissionsStock.CONSULTER).couvre(d.getDirectionId())
                || cloisonnement.perimetre(PermissionsStock.GERER).couvre(d.getMagasin().getDirectionId())
                || cloisonnement.perimetre(PermissionsStock.DEMANDE_VALIDER_DIRECTION).couvre(d.getMagasin().getDirectionId());
        if (!visible) {
            throw introuvable();
        }
    }

    private boolean aLaPermissionSur(UtilisateurConnecte u, String permission, Long directionId) {
        Perimetre p = cloisonnement.perimetre(u, permission);
        return !p.touteLArca() && p.couvre(directionId);
    }

    /** Prévient les personnes qui doivent agir ensuite. */
    private void notifierSuivant(Demande d, Direction service) {
        String quoi = "Demande n° " + d.getId() + " du service « " + service.getLibelle() + " », "
                + d.getLignes().size() + " article(s).";
        switch (d.getStatut()) {
            case SOUMISE -> notifications.notifierTous(sansDemandeur(d,
                            droits.titulaires(PermissionsStock.DEMANDE_VALIDER_SERVICE, d.getDirectionId())),
                    Module.STOCK, "DEMANDE_A_VALIDER", "Demande de fournitures à valider", quoi, lien(d));
            case VALIDEE_CHEF -> notifications.notifierTous(sansDemandeur(d,
                            droits.titulaires(PermissionsStock.DEMANDE_VALIDER_DIRECTION, d.getDirectionId())),
                    Module.STOCK, "DEMANDE_A_VALIDER", "Demande de fournitures à valider (directeur)", quoi, lien(d));
            case VALIDEE_DIRECTION -> notifications.notifierTous(sansDemandeur(d,
                            droits.titulaires(PermissionsStock.DEMANDE_VALIDER_DIRECTION, d.getMagasin().getDirectionId())),
                    Module.STOCK, "DEMANDE_A_VALIDER", "Demande de fournitures à valider (validation finale)", quoi, lien(d));
            case VALIDEE -> {
                notifications.notifierTous(droits.titulaires(PermissionsStock.GERER, d.getMagasin().getDirectionId()),
                        Module.STOCK, "DEMANDE_A_SERVIR", "Demande de fournitures à servir", quoi, lien(d));
                notifications.notifier(d.getDemandeurId(), Module.STOCK, "DEMANDE_VALIDEE",
                        "Demande de fournitures n° " + d.getId() + " validée",
                        "Le magasin va la préparer.", lien(d));
            }
            default -> {
            }
        }
    }

    private static List<Long> sansDemandeur(Demande d, List<Long> ids) {
        return ids.stream().filter(i -> !i.equals(d.getDemandeurId())).toList();
    }

    private Set<Long> magasinsCouverts(Perimetre gerer) {
        Set<Long> ids = new HashSet<>();
        magasinsDepot.findAll().stream().filter(m -> gerer.couvre(m.getDirectionId())).forEach(m -> ids.add(m.getId()));
        return ids;
    }

    /** Réunit plusieurs périmètres. */
    private static Perimetre union(Perimetre... perimetres) {
        Set<Long> directions = new HashSet<>();
        for (Perimetre p : perimetres) {
            if (p.touteLArca()) {
                return Perimetre.TOUTE_L_ARCA;
            }
            directions.addAll(p.directions());
        }
        return new Perimetre(false, directions);
    }

    /** Une liste vide dans « in (...) » est remplacée par un identifiant impossible. */
    private static Collection<Long> nonVide(Collection<Long> ids) {
        return ids.isEmpty() ? List.of(-1L) : ids;
    }

    /** Trace l'action dans le journal d'audit. */
    private void tracer(Demande d, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.STOCK, action, resume)
                .entite("demande", d.getId())
                .apres(Map.of("statut", d.getStatut().name()))
                .construire());
    }

    /** État de la demande gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Demande d) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("direction_id", d.getDirectionId());
        v.put("magasin", d.getMagasin().getCode());
        v.put("statut", d.getStatut().name());
        v.put("lignes", d.getLignes().stream()
                .map(l -> Map.of("article", l.getArticle().getCode(), "quantite", l.getQuantiteDemandee())).toList());
        return v;
    }

    /** Motif nettoyé, ou l'erreur donnée s'il est vide. */
    private static String motifObligatoire(String motif, String message) {
        if (motif == null || motif.isBlank()) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", message);
        }
        return motif.trim();
    }

    private static String lien(Demande d) {
        return "/stock/demandes/" + d.getId();
    }

    /** L'agent connecté, ou un refus. */
    private static UtilisateurConnecte connecte() {
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        if (u == null) {
            throw ErreurMetier.interdit("Connexion requise.");
        }
        return u;
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Demande introuvable.");
    }
}
