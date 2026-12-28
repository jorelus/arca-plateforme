package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.CategorieDepot;
import ht.arca.plateforme.patrimoine.depot.LieuDepot;
import ht.arca.plateforme.patrimoine.domaine.Categorie;
import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.Lieu;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catégories de biens (INF-11) et lieux. Une catégorie se gère par le gestionnaire de son domaine
 * (D-25) ; son code, préfixe des numéros générés, et son domaine ne changent plus une fois créée.
 * Les lieux sont communs aux deux gestionnaires.
 */
@Service
public class ParametresPatrimoineService {

    private final CategorieDepot categories;
    private final LieuDepot lieux;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;

    public ParametresPatrimoineService(CategorieDepot categories, LieuDepot lieux, DirectionDepot directions,
                                       CloisonnementService cloisonnement, JournalAudit audit) {
        this.categories = categories;
        this.lieux = lieux;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
    }

    public record SaisieCategorie(String code, String libelle, Domaine domaine, Boolean champsInformatiques,
                                  Boolean actif) {
    }

    public record SaisieLieu(String libelle, String batiment, String etage, Long directionId, Boolean actif) {
    }

    // Catégories --------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Categorie> categories() {
        exigerUnDroit();
        return categories.findAllByOrderByLibelle();
    }

    /** Crée une catégorie ; son code sert à former les numéros d'inventaire. */
    @Transactional
    public Categorie creerCategorie(SaisieCategorie s) {
        if (s.domaine() == null) {
            throw new ErreurMetier("DOMAINE_OBLIGATOIRE", "Dites qui gère les biens de cette catégorie.");
        }
        exigerGestion(s.domaine());
        String code = s.code() == null ? "" : s.code().trim().toUpperCase();
        if (!code.matches("[A-Z0-9]{2,10}")) {
            throw new ErreurMetier("CODE_INVALIDE", "Le code s'écrit en 2 à 10 lettres majuscules ou chiffres (ex. INF).");
        }
        categories.findByCode(code).ifPresent(c -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        Categorie c = categories.save(new Categorie(code, Saisies.obligatoire(s.libelle(), 100, "Libellé"),
                s.domaine(), Boolean.TRUE.equals(s.champsInformatiques())));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Création de la catégorie de biens « " + c.getLibelle() + " »")
                .entite("categorie", c.getId()).apres(instantane(c)).construire());
        return c;
    }

    /** Modifie une catégorie ; son code et son domaine ne changent pas. */
    @Transactional
    public Categorie modifierCategorie(Long id, SaisieCategorie s, Integer version) {
        Categorie c = categories.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Catégorie introuvable."));
        exigerGestion(c.getDomaine());
        Saisies.verifierVersion(Categorie.class, c.getVersion(), version);
        if (s.code() != null && !s.code().trim().equalsIgnoreCase(c.getCode())) {
            throw new ErreurMetier("CODE_FIGE", "Le code d'une catégorie ne change pas : il figure dans les numéros d'inventaire.");
        }
        if (s.domaine() != null && s.domaine() != c.getDomaine()) {
            throw new ErreurMetier("DOMAINE_FIGE", "Le domaine d'une catégorie ne change pas : créez-en une autre.");
        }
        Map<String, Object> avant = instantane(c);
        c.setLibelle(Saisies.obligatoire(s.libelle(), 100, "Libellé"));
        if (s.champsInformatiques() != null) {
            c.setChampsInformatiques(s.champsInformatiques());
        }
        if (s.actif() != null) {
            c.setActif(s.actif());
        }
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION,
                        "Modification de la catégorie de biens « " + c.getLibelle() + " »")
                .entite("categorie", c.getId()).avant(avant).apres(instantane(c)).construire());
        return c;
    }

    // Lieux -------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Lieu> lieux() {
        exigerUnDroit();
        return lieux.findAllByOrderByLibelle();
    }

    /** Crée un lieu ; son libellé est unique. */
    @Transactional
    public Lieu creerLieu(SaisieLieu s) {
        exigerUneGestion();
        String libelle = Saisies.obligatoire(s.libelle(), 150, "Libellé");
        lieux.findByLibelleIgnoreCase(libelle).ifPresent(l -> {
            throw new ErreurMetier("LIEU_EXISTANT", "Le lieu « " + libelle + " » existe déjà.");
        });
        Lieu l = new Lieu(libelle);
        appliquer(l, s);
        lieux.save(l);
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION, "Création du lieu « " + l.getLibelle() + " »")
                .entite("lieu", l.getId()).apres(instantane(l)).construire());
        return l;
    }

    /** Modifie un lieu. */
    @Transactional
    public Lieu modifierLieu(Long id, SaisieLieu s, Integer version) {
        exigerUneGestion();
        Lieu l = lieux.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Lieu introuvable."));
        Saisies.verifierVersion(Lieu.class, l.getVersion(), version);
        String libelle = Saisies.obligatoire(s.libelle(), 150, "Libellé");
        lieux.findByLibelleIgnoreCase(libelle).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("LIEU_EXISTANT", "Le lieu « " + libelle + " » existe déjà.");
        });
        Map<String, Object> avant = instantane(l);
        l.setLibelle(libelle);
        appliquer(l, s);
        if (s.actif() != null) {
            l.setActif(s.actif());
        }
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION, "Modification du lieu « " + l.getLibelle() + " »")
                .entite("lieu", l.getId()).avant(avant).apres(instantane(l)).construire());
        return l;
    }

    /** Reporte la saisie sur le lieu. */
    private void appliquer(Lieu l, SaisieLieu s) {
        l.setBatiment(Saisies.texte(s.batiment(), 100, "Bâtiment"));
        l.setEtage(Saisies.texte(s.etage(), 30, "Étage"));
        if (s.directionId() != null && directions.findById(s.directionId()).isEmpty()) {
            throw new ErreurMetier("DIRECTION_INCONNUE", "Entité inconnue.");
        }
        l.setDirectionId(s.directionId());
    }

    // Droits ------------------------------------------------------------------------------------

    /** Refuse si l'agent connecté ne gère pas ce domaine. */
    private void exigerGestion(Domaine d) {
        if (cloisonnement.perimetre(PermissionsPatrimoine.gerer(d)).estVide()) {
            throw ErreurMetier.interdit(d == Domaine.INFORMATIQUE
                    ? "Les catégories informatiques relèvent du service informatique."
                    : "Ces catégories relèvent de la logistique.");
        }
    }

    /** Réservé à qui gère au moins un domaine du patrimoine. */
    private void exigerUneGestion() {
        if (cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER).estVide()
                && cloisonnement.perimetre(PermissionsPatrimoine.LOGISTIQUE_GERER).estVide()) {
            throw ErreurMetier.interdit("Réservé aux gestionnaires du patrimoine.");
        }
    }

    private void exigerUnDroit() {
        if (cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER).estVide()) {
            exigerUneGestion();
        }
    }

    /** État de la catégorie gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Categorie c) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("code", c.getCode());
        v.put("libelle", c.getLibelle());
        v.put("domaine", c.getDomaine().name());
        v.put("champs_informatiques", c.isChampsInformatiques());
        v.put("actif", c.isActif());
        return v;
    }

    /** État du lieu gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Lieu l) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("libelle", l.getLibelle());
        v.put("batiment", l.getBatiment());
        v.put("etage", l.getEtage());
        v.put("direction_id", l.getDirectionId());
        v.put("actif", l.isActif());
        return v;
    }
}
