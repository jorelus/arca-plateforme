package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.AffectationDepot;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.depot.Destinataires;
import ht.arca.plateforme.patrimoine.depot.InterventionDepot;
import ht.arca.plateforme.patrimoine.domaine.Affectation;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.Intervention;
import ht.arca.plateforme.patrimoine.domaine.StatutIntervention;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demandes d'intervention (INF-05), sous la forme simple retenue (D-22) : tout agent signale un
 * problème, sur un bien qui lui est confié ou à son service, ou sans bien précis ; le gestionnaire du
 * domaine (D-25) la prend en charge puis la résout, et le demandeur est prévenu.
 */
@Service
public class InterventionService {

    private final InterventionDepot interventions;
    private final BienDepot biens;
    private final AffectationDepot affectations;
    private final AgentDepot agents;
    private final BienService service;
    private final Destinataires destinataires;
    private final DroitsService droits;
    private final CloisonnementService cloisonnement;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public InterventionService(InterventionDepot interventions, BienDepot biens, AffectationDepot affectations,
                               AgentDepot agents, BienService service, Destinataires destinataires,
                               DroitsService droits, CloisonnementService cloisonnement,
                               NotificationService notifications, JournalAudit audit, Clock horloge) {
        this.interventions = interventions;
        this.biens = biens;
        this.affectations = affectations;
        this.agents = agents;
        this.service = service;
        this.destinataires = destinataires;
        this.droits = droits;
        this.cloisonnement = cloisonnement;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(Long bienId, Domaine domaine, String objet, String description, Boolean urgente) {
    }

    /** Enregistre une demande d'intervention, sur un bien précis ou sur un domaine. */
    @Transactional
    public Intervention creer(Saisie s) {
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        Domaine domaine = s.domaine();
        Bien b = null;
        if (s.bienId() != null) {
            b = biens.findById(s.bienId()).orElseThrow(BienService::introuvable);
            if (!concerne(b, moi) && !service.peutGerer(b)) {
                throw BienService.introuvable();
            }
            domaine = b.getCategorie().getDomaine();
        }
        if (domaine == null) {
            throw new ErreurMetier("DOMAINE_OBLIGATOIRE",
                    "Dites si la demande concerne l'informatique ou la logistique (mobilier, équipements).");
        }
        Intervention i = interventions.save(new Intervention(b == null ? null : b.getId(), domaine, moi.id(),
                moi.directionId(), Saisies.obligatoire(s.objet(), 150, "Objet"),
                Saisies.texte(s.description(), 2000, "Description"), Boolean.TRUE.equals(s.urgente())));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Demande d'intervention n° " + i.getId() + (b == null ? "" : " sur le bien " + b.getNumeroInventaire()))
                .entite("intervention", i.getId()).construire());
        Set<Long> aPrevenir = new LinkedHashSet<>(gestionnaires(i, b));
        aPrevenir.remove(moi.id());
        notifications.notifierTous(aPrevenir, Module.PATRIMOINE, "INTERVENTION_DEMANDEE",
                (i.isUrgente() ? "Intervention urgente" : "Demande d'intervention") + " n° " + i.getId(),
                moi.nomComplet() + " : " + i.getObjet(), lien(i));
        return i;
    }

    @Transactional(readOnly = true)
    public List<Intervention> mesDemandes() {
        return interventions.findByDemandeurIdOrderByIdDesc(CloisonnementService.utilisateurCourant().id());
    }

    /** Demandes des domaines que gère l'agent ; par défaut celles qui restent à traiter. */
    @Transactional(readOnly = true)
    public List<Intervention> file(Collection<StatutIntervention> statuts) {
        List<Domaine> domaines = new ArrayList<>();
        for (Domaine d : Domaine.values()) {
            if (!cloisonnement.perimetre(PermissionsPatrimoine.gerer(d)).estVide()) {
                domaines.add(d);
            }
        }
        if (domaines.isEmpty()) {
            throw ErreurMetier.interdit("Réservé aux gestionnaires du patrimoine.");
        }
        Collection<StatutIntervention> filtre = statuts == null || statuts.isEmpty()
                ? List.of(StatutIntervention.OUVERTE, StatutIntervention.EN_COURS) : statuts;
        return interventions.file(domaines, filtre).stream().filter(this::gere).toList();
    }

    /** La demande, pour son auteur ou pour qui la gère ; introuvable pour les autres. */
    @Transactional(readOnly = true)
    public Intervention consulter(Long id) {
        Intervention i = interventions.findById(id).orElseThrow(InterventionService::introuvable);
        if (!i.getDemandeurId().equals(CloisonnementService.utilisateurCourant().id()) && !gere(i)) {
            throw introuvable();
        }
        return i;
    }

    /** Prend en charge une demande ouverte et prévient le demandeur. */
    @Transactional
    public Intervention prendreEnCharge(Long id) {
        Intervention i = gereeOuIntrouvable(id);
        if (i.getStatut() != StatutIntervention.OUVERTE) {
            throw new ErreurMetier("STATUT_INVALIDE", "Seule une demande ouverte se prend en charge.");
        }
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        i.prendreEnCharge(moi.id());
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION,
                "Prise en charge de la demande d'intervention n° " + i.getId()).entite("intervention", i.getId()).construire());
        prevenirDemandeur(i, "INTERVENTION_PRISE_EN_CHARGE", "Votre demande n° " + i.getId() + " est prise en charge",
                moi.nomComplet() + " s'en occupe.");
        return i;
    }

    /** Clôt la demande avec ce qui a été fait et prévient le demandeur. */
    @Transactional
    public Intervention resoudre(Long id, String resolution) {
        Intervention i = gereeOuIntrouvable(id);
        if (i.estClose()) {
            throw new ErreurMetier("STATUT_INVALIDE", "Cette demande est déjà close.");
        }
        String texte = Saisies.obligatoire(resolution, 2000, "Ce qui a été fait");
        if (i.getPrisEnChargePar() == null) {
            i.prendreEnCharge(CloisonnementService.utilisateurCourant().id());
        }
        i.clore(StatutIntervention.RESOLUE, texte, horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION,
                "Résolution de la demande d'intervention n° " + i.getId()).entite("intervention", i.getId()).construire());
        prevenirDemandeur(i, "INTERVENTION_RESOLUE", "Votre demande n° " + i.getId() + " est résolue", texte);
        return i;
    }

    /** Le demandeur retire sa demande tant qu'elle est ouverte ; le gestionnaire peut l'annuler, motif à l'appui. */
    @Transactional
    public Intervention annuler(Long id, String motif) {
        Intervention i = interventions.findById(id).orElseThrow(InterventionService::introuvable);
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant();
        boolean demandeur = i.getDemandeurId().equals(moi.id());
        boolean gestionnaire = gere(i);
        if (!demandeur && !gestionnaire) {
            throw introuvable();
        }
        if (i.estClose()) {
            throw new ErreurMetier("STATUT_INVALIDE", "Cette demande est déjà close.");
        }
        if (!gestionnaire && i.getStatut() != StatutIntervention.OUVERTE) {
            throw new ErreurMetier("DEJA_PRISE_EN_CHARGE", "La demande est déjà prise en charge : voyez avec le gestionnaire.");
        }
        String m = gestionnaire && !demandeur ? Saisies.obligatoire(motif, 2000, "Motif") : Saisies.texte(motif, 2000, "Motif");
        i.clore(StatutIntervention.ANNULEE, m, horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.ANNULATION,
                "Annulation de la demande d'intervention n° " + i.getId()).entite("intervention", i.getId()).construire());
        if (!demandeur) {
            prevenirDemandeur(i, "INTERVENTION_ANNULEE", "Votre demande n° " + i.getId() + " est annulée", "Motif : " + m);
        }
        return i;
    }

    @Transactional(readOnly = true)
    public List<Intervention> duBien(Long bienId) {
        Bien b = service.visible(bienId);
        return interventions.findByBienIdOrderByIdDesc(b.getId());
    }

    /** Vrai si l'agent connecté gère le domaine de la demande et, s'il y en a un, l'entité du bien. */
    public boolean gere(Intervention i) {
        var p = cloisonnement.perimetre(PermissionsPatrimoine.gerer(i.getDomaine()));
        if (i.getBienId() == null) {
            return !p.estVide();
        }
        return biens.findById(i.getBienId()).map(b -> p.couvre(b.getDirectionId())).orElse(false);
    }

    // Outils ------------------------------------------------------------------------------------

    /** La demande, si l'agent connecté la gère ; sinon elle est dite introuvable. */
    private Intervention gereeOuIntrouvable(Long id) {
        Intervention i = interventions.findById(id).orElseThrow(InterventionService::introuvable);
        if (!gere(i)) {
            throw introuvable();
        }
        return i;
    }

    /** Le bien est-il confié à l'agent, ou à son entité ? */
    private boolean concerne(Bien b, UtilisateurConnecte moi) {
        Affectation a = affectations.findByBienIdAndDateFinIsNull(b.getId()).orElse(null);
        if (a == null) {
            return false;
        }
        return switch (a.getTypeBeneficiaire()) {
            case AGENT -> agents.findByUtilisateurId(moi.id()).map(ag -> ag.getId().equals(a.getAgentId())).orElse(false);
            case DIRECTION -> Objects.equals(a.getDirectionId(), moi.directionId());
            case LIEU -> false;
        };
    }

    /** Comptes à prévenir d'une nouvelle demande ; pour un bien précis, ceux qui gèrent son entité. */
    private List<Long> gestionnaires(Intervention i, Bien b) {
        String permission = PermissionsPatrimoine.gerer(i.getDomaine());
        LocalDate jour = LocalDate.now(horloge);
        if (b == null) {
            return destinataires.tous(permission, jour);
        }
        Set<Long> ids = new LinkedHashSet<>(droits.titulaires(permission, b.getDirectionId()));
        ids.addAll(destinataires.pourTouteLArca(permission, jour));
        return List.copyOf(ids);
    }

    private void prevenirDemandeur(Intervention i, String type, String titre, String message) {
        if (!i.getDemandeurId().equals(CloisonnementService.utilisateurCourant().id())) {
            notifications.notifier(i.getDemandeurId(), Module.PATRIMOINE, type, titre, message, lien(i));
        }
    }

    private static String lien(Intervention i) {
        return "/patrimoine/interventions/" + i.getId();
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Demande d'intervention introuvable.");
    }
}
