package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.AttributionLicenceDepot;
import ht.arca.plateforme.patrimoine.depot.LicenceDepot;
import ht.arca.plateforme.patrimoine.depot.LogicielDepot;
import ht.arca.plateforme.patrimoine.domaine.AttributionLicence;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.Licence;
import ht.arca.plateforme.patrimoine.domaine.Logiciel;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import ht.arca.plateforme.patrimoine.domaine.TypeLicence;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.Perimetre;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Logiciels et licences (INF-03, RG-23), gérés par le service informatique (D-25). Un poste se prend
 * sur un bien informatique ou au nom d'un agent ; les postes utilisés ne dépassent jamais les postes
 * achetés. La clé d'activation n'est pas gardée, seulement une référence.
 */
@Service
public class LicenceService {

    private final LogicielDepot logiciels;
    private final LicenceDepot licences;
    private final AttributionLicenceDepot attributions;
    private final BienService biens;
    private final AgentDepot agents;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final Clock horloge;

    public LicenceService(LogicielDepot logiciels, LicenceDepot licences, AttributionLicenceDepot attributions,
                          BienService biens, AgentDepot agents, DirectionDepot directions,
                          CloisonnementService cloisonnement, JournalAudit audit, Clock horloge) {
        this.logiciels = logiciels;
        this.licences = licences;
        this.attributions = attributions;
        this.biens = biens;
        this.agents = agents;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record SaisieLogiciel(String nom, String editeur, String description, Boolean actif) {
    }

    public record SaisieLicence(Long logicielId, String reference, TypeLicence type, Integer postes,
                                LocalDate dateAchat, LocalDate dateExpiration, String fournisseur, BigDecimal cout,
                                Long directionId, String observations, Boolean active) {
    }

    /** Une licence et le nombre de postes pris. */
    public record EtatLicence(Licence licence, long postesUtilises) {
    }

    // Logiciels ---------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Logiciel> logiciels() {
        exigerLecture();
        return logiciels.findAllByOrderByNom();
    }

    /** Ajoute un logiciel au catalogue ; son nom est unique. */
    @Transactional
    public Logiciel creerLogiciel(SaisieLogiciel s) {
        exigerGestionInformatique();
        String nom = Saisies.obligatoire(s.nom(), 150, "Nom");
        logiciels.findByNomIgnoreCase(nom).ifPresent(l -> {
            throw new ErreurMetier("LOGICIEL_EXISTANT", "Le logiciel « " + nom + " » existe déjà.");
        });
        Logiciel l = new Logiciel(nom);
        l.setEditeur(Saisies.texte(s.editeur(), 150, "Éditeur"));
        l.setDescription(Saisies.texte(s.description(), 500, "Description"));
        logiciels.save(l);
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION, "Création du logiciel « " + nom + " »")
                .entite("logiciel", l.getId()).construire());
        return l;
    }

    /** Modifie un logiciel du catalogue. */
    @Transactional
    public Logiciel modifierLogiciel(Long id, SaisieLogiciel s, Integer version) {
        exigerGestionInformatique();
        Logiciel l = logiciels.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Logiciel introuvable."));
        Saisies.verifierVersion(Logiciel.class, l.getVersion(), version);
        String nom = Saisies.obligatoire(s.nom(), 150, "Nom");
        logiciels.findByNomIgnoreCase(nom).filter(autre -> !autre.getId().equals(id)).ifPresent(autre -> {
            throw new ErreurMetier("LOGICIEL_EXISTANT", "Le logiciel « " + nom + " » existe déjà.");
        });
        l.setNom(nom);
        l.setEditeur(Saisies.texte(s.editeur(), 150, "Éditeur"));
        l.setDescription(Saisies.texte(s.description(), 500, "Description"));
        if (s.actif() != null) {
            l.setActif(s.actif());
        }
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION, "Modification du logiciel « " + nom + " »")
                .entite("logiciel", l.getId()).construire());
        return l;
    }

    // Licences ----------------------------------------------------------------------------------

    /** Licences que l'agent connecté peut voir, avec le nombre de postes utilisés. */
    @Transactional(readOnly = true)
    public List<EtatLicence> licences() {
        Perimetre gerer = cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER);
        Perimetre consulter = cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER);
        if (gerer.estVide() && consulter.estVide()) {
            throw ErreurMetier.interdit("Réservé au service informatique.");
        }
        return licences.toutes().stream()
                .filter(l -> gerer.couvre(l.getDirectionId()) || consulter.couvre(l.getDirectionId()))
                .map(this::etat)
                .toList();
    }

    /** Une licence, si elle est dans le périmètre de l'agent connecté ; sinon elle est dite introuvable. */
    @Transactional(readOnly = true)
    public EtatLicence consulter(Long id) {
        Licence l = licences.findById(id).orElseThrow(LicenceService::introuvable);
        if (!cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER).couvre(l.getDirectionId())
                && !cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER).couvre(l.getDirectionId())) {
            throw introuvable();
        }
        return etat(l);
    }

    @Transactional(readOnly = true)
    public List<AttributionLicence> postes(Long licenceId) {
        consulter(licenceId);
        return attributions.findByLicenceIdAndDateFinIsNullOrderByDateDebut(licenceId);
    }

    /** Crée une licence, rattachée au service qui la gère. */
    @Transactional
    public Licence creer(SaisieLicence s) {
        Long direction = s.directionId() != null ? s.directionId() : CloisonnementService.utilisateurCourant().directionId();
        exigerGestion(direction);
        if (direction == null || directions.findById(direction).isEmpty()) {
            throw new ErreurMetier("DIRECTION_INCONNUE", "Choisissez le service qui gère la licence.");
        }
        if (s.logicielId() == null) {
            throw new ErreurMetier("LOGICIEL_OBLIGATOIRE", "Choisissez le logiciel.");
        }
        Logiciel logiciel = logiciels.findById(s.logicielId())
                .orElseThrow(() -> new ErreurMetier("LOGICIEL_INCONNU", "Logiciel inconnu."));
        Licence l = new Licence(logiciel, type(s), postes(s), direction);
        appliquer(l, s);
        licences.save(l);
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Enregistrement d'une licence " + logiciel.getNom() + " (" + l.getPostes() + " postes)")
                .entite("licence", l.getId()).apres(instantane(l)).construire());
        return l;
    }

    /** Modifie une licence ; le nombre de postes ne descend pas sous le nombre de postes utilisés (RG-23). */
    @Transactional
    public Licence modifier(Long id, SaisieLicence s, Integer version) {
        Licence l = gere(id);
        Saisies.verifierVersion(Licence.class, l.getVersion(), version);
        Map<String, Object> avant = instantane(l);
        int postes = postes(s);
        long utilises = attributions.countByLicenceIdAndDateFinIsNull(l.getId());
        if (postes < utilises) {
            throw new ErreurMetier("POSTES_INSUFFISANTS",
                    utilises + " postes sont utilisés : libérez-en avant de réduire le nombre de postes (RG-23).");
        }
        l.setType(type(s));
        l.setPostes(postes);
        appliquer(l, s);
        if (s.active() != null) {
            if (!s.active() && utilises > 0) {
                throw new ErreurMetier("LICENCE_UTILISEE", "Libérez les postes avant de clore la licence.");
            }
            l.setActive(s.active());
        }
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION,
                        "Mise à jour d'une licence " + l.getLogiciel().getNom())
                .entite("licence", l.getId()).avant(avant).apres(instantane(l)).construire());
        return l;
    }

    /** Prend un poste de la licence pour un bien informatique ou pour un agent (RG-23). */
    @Transactional
    public AttributionLicence attribuer(Long licenceId, Long bienId, Long agentId) {
        Licence l = licences.verrouiller(licenceId).orElseThrow(LicenceService::introuvable);
        exigerGestionOuIntrouvable(l);
        if (!l.isActive()) {
            throw new ErreurMetier("LICENCE_CLOSE", "Cette licence n'est plus en usage.");
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        if (l.getDateExpiration() != null && l.getDateExpiration().isBefore(aujourdhui)) {
            throw new ErreurMetier("LICENCE_EXPIREE", "Cette licence a expiré le " + l.getDateExpiration() + ".");
        }
        if ((bienId == null) == (agentId == null)) {
            throw new ErreurMetier("TITULAIRE_OBLIGATOIRE", "Choisissez soit un poste (bien informatique), soit un agent.");
        }
        if (bienId != null) {
            Bien b = biens.visible(bienId);
            if (b.getCategorie().getDomaine() != Domaine.INFORMATIQUE) {
                throw new ErreurMetier("BIEN_NON_INFORMATIQUE", "Une licence s'installe sur du matériel informatique.");
            }
            if (b.getStatut() == StatutBien.REFORME) {
                throw new ErreurMetier("BIEN_REFORME", "Ce bien est réformé (RG-24).");
            }
            if (attributions.existsByLicenceIdAndBienIdAndDateFinIsNull(l.getId(), bienId)) {
                throw new ErreurMetier("DEJA_ATTRIBUEE", "Ce poste utilise déjà cette licence.");
            }
        } else {
            var agent = agents.findById(agentId).orElseThrow(() -> new ErreurMetier("AGENT_INCONNU", "Agent inconnu."));
            if (agent.getStatut() != StatutAgent.ACTIF) {
                throw new ErreurMetier("AGENT_EN_DEPART", "Cet agent quitte l'ARCA ou l'a quittée.");
            }
            if (attributions.existsByLicenceIdAndAgentIdAndDateFinIsNull(l.getId(), agentId)) {
                throw new ErreurMetier("DEJA_ATTRIBUEE", "Cet agent a déjà un poste de cette licence.");
            }
        }
        long utilises = attributions.countByLicenceIdAndDateFinIsNull(l.getId());
        if (utilises >= l.getPostes()) {
            throw new ErreurMetier("POSTES_EPUISES",
                    "Les " + l.getPostes() + " postes achetés sont tous utilisés (RG-23).");
        }
        AttributionLicence a = attributions.save(new AttributionLicence(l.getId(), bienId, agentId, aujourdhui));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.ATTRIBUTION_ROLE,
                        "Attribution d'un poste de la licence " + l.getLogiciel().getNom())
                .entite("attribution_licence", a.getId())
                .apres(mapAvecNulls("licence_id", l.getId(), "bien_id", bienId, "agent_id", agentId))
                .construire());
        return a;
    }

    /** Libère un poste, qui peut alors être attribué de nouveau. */
    @Transactional
    public AttributionLicence liberer(Long attributionId) {
        AttributionLicence a = attributions.findById(attributionId)
                .orElseThrow(() -> ErreurMetier.introuvable("Poste introuvable."));
        Licence l = licences.findById(a.getLicenceId()).orElseThrow();
        exigerGestionOuIntrouvable(l);
        if (a.getDateFin() != null) {
            throw new ErreurMetier("DEJA_LIBERE", "Ce poste est déjà libéré.");
        }
        a.liberer(LocalDate.now(horloge));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.RETRAIT_ROLE,
                        "Libération d'un poste de la licence " + l.getLogiciel().getNom())
                .entite("attribution_licence", a.getId()).construire());
        return a;
    }

    // Outils ------------------------------------------------------------------------------------

    private EtatLicence etat(Licence l) {
        return new EtatLicence(l, attributions.countByLicenceIdAndDateFinIsNull(l.getId()));
    }

    /** Licence que l'agent gère ; « introuvable » sinon. */
    Licence gere(Long id) {
        Licence l = licences.findById(id).orElseThrow(LicenceService::introuvable);
        exigerGestionOuIntrouvable(l);
        return l;
    }

    private void exigerGestionOuIntrouvable(Licence l) {
        if (!cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER).couvre(l.getDirectionId())) {
            throw introuvable();
        }
    }

    /** Contrôle puis reporte la saisie ; un abonnement a toujours une date d'expiration. */
    private void appliquer(Licence l, SaisieLicence s) {
        l.setReference(Saisies.texte(s.reference(), 100, "Référence"));
        l.setFournisseur(Saisies.texte(s.fournisseur(), 150, "Fournisseur"));
        l.setObservations(Saisies.texte(s.observations(), 500, "Observations"));
        if (l.getType() == TypeLicence.ABONNEMENT && s.dateExpiration() == null) {
            throw new ErreurMetier("EXPIRATION_OBLIGATOIRE", "Un abonnement a une date d'expiration.");
        }
        if (s.dateAchat() != null && s.dateExpiration() != null && s.dateExpiration().isBefore(s.dateAchat())) {
            throw new ErreurMetier("EXPIRATION_INVALIDE", "La licence ne peut pas expirer avant son achat.");
        }
        if (s.cout() != null && s.cout().signum() < 0) {
            throw new ErreurMetier("VALEUR_INVALIDE", "Le coût ne peut pas être négatif.");
        }
        l.setDateAchat(s.dateAchat());
        l.setDateExpiration(s.dateExpiration());
        l.setCout(s.cout());
    }

    /** Type de licence, obligatoire. */
    private static TypeLicence type(SaisieLicence s) {
        if (s.type() == null) {
            throw new ErreurMetier("TYPE_OBLIGATOIRE", "Dites s'il s'agit d'une licence perpétuelle ou d'un abonnement.");
        }
        return s.type();
    }

    /** Nombre de postes, au moins un. */
    private static int postes(SaisieLicence s) {
        if (s.postes() == null || s.postes() < 1) {
            throw new ErreurMetier("POSTES_INVALIDES", "Une licence compte au moins un poste.");
        }
        return s.postes();
    }

    /** Refuse si l'agent connecté ne gère pas les licences de cette entité. */
    private void exigerGestion(Long direction) {
        Perimetre p = cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Les licences sont gérées par le service informatique (D-25).");
        }
        if (!p.couvre(direction)) {
            throw ErreurMetier.interdit("Vous ne gérez pas les licences de ce service.");
        }
    }

    private void exigerGestionInformatique() {
        if (cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER).estVide()) {
            throw ErreurMetier.interdit("Les logiciels sont gérés par le service informatique (D-25).");
        }
    }

    /** Refuse si l'agent connecté ne peut ni gérer ni consulter les licences. */
    private void exigerLecture() {
        if (cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER).estVide()
                && cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER).estVide()) {
            throw ErreurMetier.interdit("Réservé au service informatique.");
        }
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Licence introuvable.");
    }

    /** Construit une table à partir de couples clé, valeur ; contrairement à Map.of, une valeur peut être nulle. */
    private static Map<String, Object> mapAvecNulls(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    /** État de la licence gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Licence l) {
        return mapAvecNulls("logiciel", l.getLogiciel().getNom(), "reference", l.getReference(),
                "type", l.getType().name(), "postes", l.getPostes(),
                "date_expiration", l.getDateExpiration() == null ? null : l.getDateExpiration().toString(),
                "direction_id", l.getDirectionId(), "active", l.isActive());
    }
}
