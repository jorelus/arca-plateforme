package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.depot.MagasinDepot;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Magasins (D-30). En V1, un seul magasin actif ; le paramètre {@code arca.stock.plusieurs-magasins}
 * lèvera cette limite le jour où l'ARCA en ouvrira d'autres, sans changer le modèle.
 * Le magasin appartient au service qui le gère : c'est lui qui borne les droits du gestionnaire.
 */
@Service
public class MagasinService {

    private final MagasinDepot magasins;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final boolean plusieursMagasins;

    public MagasinService(MagasinDepot magasins, DirectionDepot directions, CloisonnementService cloisonnement,
                          JournalAudit audit, @Value("${arca.stock.plusieurs-magasins:false}") boolean plusieursMagasins) {
        this.magasins = magasins;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.plusieursMagasins = plusieursMagasins;
    }

    public record Saisie(String code, String libelle, Long directionId, Boolean actif) {
    }

    /** Magasins que l'agent gère ou consulte. */
    @Transactional(readOnly = true)
    public List<Magasin> lister() {
        var gerer = cloisonnement.perimetre(PermissionsStock.GERER);
        var consulter = cloisonnement.perimetre(PermissionsStock.CONSULTER);
        var parametrer = cloisonnement.perimetre(PermissionsStock.MAGASIN_GERER);
        return magasins.findAllByOrderByLibelle().stream()
                .filter(m -> gerer.couvre(m.getDirectionId()) || consulter.couvre(m.getDirectionId())
                        || parametrer.couvre(m.getDirectionId()))
                .toList();
    }

    /** Magasin dont l'agent gère le stock (entrées, sorties, inventaires) ; « introuvable » sinon. */
    @Transactional(readOnly = true)
    public Magasin gere(Long id) {
        Magasin m = magasins.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Magasin introuvable."));
        cloisonnement.exigerAcces(PermissionsStock.GERER, m.getDirectionId());
        return m;
    }

    /** Magasin dont l'agent peut consulter les quantités et les mouvements. */
    @Transactional(readOnly = true)
    public Magasin consulte(Long id) {
        Magasin m = magasins.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Magasin introuvable."));
        if (!cloisonnement.perimetre(PermissionsStock.GERER).couvre(m.getDirectionId())) {
            cloisonnement.exigerAcces(PermissionsStock.CONSULTER, m.getDirectionId());
        }
        return m;
    }

    /** Le magasin qui reçoit les demandes de fournitures (le seul actif en V1). */
    @Transactional(readOnly = true)
    public Magasin principal() {
        return magasins.findFirstByActifTrueOrderById().orElseThrow(() -> new ErreurMetier("AUCUN_MAGASIN",
                "Aucun magasin n'est encore ouvert. Le gestionnaire de stock doit d'abord le créer."));
    }

    /** Ouvre un magasin ; un seul est permis tant que l'option de plusieurs magasins n'est pas activée (D-30). */
    @Transactional
    public Magasin creer(Saisie s) {
        if (!plusieursMagasins && magasins.countByActifTrue() > 0) {
            throw new ErreurMetier("UN_SEUL_MAGASIN", "La plateforme gère un seul magasin pour l'instant (D-30).");
        }
        String code = code(s.code());
        magasins.trouverParCode(code).ifPresent(m -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        verifierDirection(s.directionId());
        Magasin m = magasins.save(new Magasin(code, libelle(s.libelle()), s.directionId()));
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.CREATION, "Création du magasin « " + m.getLibelle() + " »")
                .entite("magasin", m.getId()).apres(instantane(m)).construire());
        return m;
    }

    /** Modifie un magasin. */
    @Transactional
    public Magasin modifier(Long id, Saisie s, Integer version) {
        Magasin m = magasins.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Magasin introuvable."));
        cloisonnement.exigerAcces(PermissionsStock.MAGASIN_GERER, m.getDirectionId());
        Versions.verifier(Magasin.class, m.getVersion(), version);
        Map<String, Object> avant = instantane(m);
        String code = code(s.code());
        magasins.trouverParCode(code).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("CODE_PRIS", "Le code « " + code + " » est déjà utilisé.");
        });
        if (!java.util.Objects.equals(s.directionId(), m.getDirectionId())) {
            verifierDirection(s.directionId());
        }
        if (Boolean.TRUE.equals(s.actif()) && !m.isActif() && !plusieursMagasins && magasins.countByActifTrue() > 0) {
            throw new ErreurMetier("UN_SEUL_MAGASIN", "La plateforme gère un seul magasin pour l'instant (D-30).");
        }
        m.setCode(code);
        m.setLibelle(libelle(s.libelle()));
        m.setDirectionId(s.directionId());
        if (s.actif() != null) {
            m.setActif(s.actif());
        }
        audit.enregistrer(EvenementAudit.de(Module.STOCK, ActionAudit.MODIFICATION, "Modification du magasin « " + m.getLibelle() + " »")
                .entite("magasin", m.getId()).avant(avant).apres(instantane(m)).construire());
        return m;
    }

    /** Vérifie que le service existe et que l'agent connecté peut y rattacher un magasin. */
    private void verifierDirection(Long directionId) {
        if (directionId == null || directions.findById(directionId).filter(d -> d.isActif()).isEmpty()) {
            throw new ErreurMetier("DIRECTION_INCONNUE", "Choisissez le service qui gère le magasin.");
        }
        if (!cloisonnement.perimetre(PermissionsStock.MAGASIN_GERER).couvre(directionId)) {
            throw ErreurMetier.interdit("Vous ne pouvez pas rattacher un magasin à ce service.");
        }
    }

    /** Code nettoyé et mis en majuscules, ou une erreur s'il est mal formé. */
    private static String code(String code) {
        String c = code == null ? "" : code.trim().toUpperCase();
        if (!c.matches("[A-Z0-9][A-Z0-9_-]{0,19}")) {
            throw new ErreurMetier("CODE_INVALIDE", "Le code s'écrit en majuscules, chiffres, - et _ (20 caractères au plus).");
        }
        return c;
    }

    /** Libellé nettoyé, obligatoire. */
    private static String libelle(String libelle) {
        if (libelle == null || libelle.isBlank()) {
            throw new ErreurMetier("LIBELLE_VIDE", "Le libellé est obligatoire.");
        }
        return libelle.trim();
    }

    /** État du magasin gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Magasin m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("code", m.getCode());
        v.put("libelle", m.getLibelle());
        v.put("direction_id", m.getDirectionId());
        v.put("actif", m.isActif());
        return v;
    }
}
