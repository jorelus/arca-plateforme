package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.AffectationDepot;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.depot.LieuDepot;
import ht.arca.plateforme.patrimoine.domaine.Affectation;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import ht.arca.plateforme.patrimoine.domaine.TypeBeneficiaire;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Affectations des biens (INF-02, INF-08, RG-22, RG-24, RG-25). Un bien est confié à un agent, à une
 * entité de l'organigramme ou à un lieu ; une seule affectation est en cours à la fois. La
 * restitution clôt l'affectation, qui reste dans l'historique du bien. Chaque agent voit les biens
 * qui lui sont confiés.
 */
@Service
public class AffectationService {

    private final AffectationDepot affectations;
    private final BienDepot biens;
    private final BienService service;
    private final AgentDepot agents;
    private final DirectionDepot directions;
    private final LieuDepot lieux;
    private final CloisonnementService cloisonnement;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public AffectationService(AffectationDepot affectations, BienDepot biens, BienService service, AgentDepot agents,
                              DirectionDepot directions, LieuDepot lieux, CloisonnementService cloisonnement,
                              NotificationService notifications, JournalAudit audit, Clock horloge) {
        this.affectations = affectations;
        this.biens = biens;
        this.service = service;
        this.agents = agents;
        this.directions = directions;
        this.lieux = lieux;
        this.cloisonnement = cloisonnement;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(TypeBeneficiaire type, Long beneficiaireId, LocalDate dateDebut, String observations) {
    }

    /** Un bien confié à l'agent connecté. */
    public record BienConfie(Bien bien, Affectation affectation) {
    }

    /**
     * Affecte un bien à un agent, à une entité ou à un lieu ; un bien réformé ou déjà affecté est refusé (RG-22,
     * RG-24).
     */
    @Transactional
    public Affectation affecter(Long bienId, Saisie s) {
        Bien b = service.gere(bienId);
        if (b.getStatut() == StatutBien.REFORME) {
            throw new ErreurMetier("BIEN_REFORME", "Un bien réformé ne peut plus être affecté (RG-24).");
        }
        if (affectations.findByBienIdAndDateFinIsNull(b.getId()).isPresent()) {
            throw new ErreurMetier("DEJA_AFFECTE",
                    "Ce bien est déjà affecté : enregistrez d'abord sa restitution (RG-22).");
        }
        if (s.type() == null || s.beneficiaireId() == null) {
            throw new ErreurMetier("BENEFICIAIRE_OBLIGATOIRE", "Choisissez à qui le bien est affecté.");
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        LocalDate debut = s.dateDebut() == null ? aujourdhui : s.dateDebut();
        if (debut.isAfter(aujourdhui)) {
            throw new ErreurMetier("DATE_FUTURE", "L'affectation commence au plus tard aujourd'hui.");
        }
        List<Affectation> historique = affectations.findByBienIdOrderByDateDebutDescIdDesc(b.getId());
        if (!historique.isEmpty() && historique.get(0).getDateFin() != null && debut.isBefore(historique.get(0).getDateFin())) {
            throw new ErreurMetier("CHEVAUCHEMENT", "L'affectation ne peut pas commencer avant la fin de la précédente.");
        }
        Long utilisateurANotifier = verifierBeneficiaire(s.type(), s.beneficiaireId());
        Affectation a = affectations.save(new Affectation(b.getId(), s.type(), s.beneficiaireId(), debut,
                Saisies.texte(s.observations(), 500, "Observations")));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Affectation du bien " + b.getNumeroInventaire())
                .entite("affectation", a.getId()).apres(instantane(b, a)).construire());
        if (utilisateurANotifier != null) {
            notifications.notifier(utilisateurANotifier, Module.PATRIMOINE, "BIEN_AFFECTE",
                    "Bien affecté : " + b.getNumeroInventaire(),
                    b.getLibelle() + " vous est confié depuis le " + debut + ".", "/patrimoine/mes-biens");
        }
        return a;
    }

    /** Restitution : clôt l'affectation en cours ; elle reste dans l'historique. */
    @Transactional
    public Affectation restituer(Long affectationId, LocalDate dateFin, String observations) {
        Affectation a = affectations.findById(affectationId)
                .orElseThrow(() -> ErreurMetier.introuvable("Affectation introuvable."));
        Bien b;
        try {
            b = service.gere(a.getBienId());
        } catch (ErreurMetier e) {
            throw ErreurMetier.introuvable("Affectation introuvable.");
        }
        if (!a.estEnCours()) {
            throw new ErreurMetier("DEJA_RESTITUE", "Ce bien a déjà été restitué.");
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        LocalDate fin = dateFin == null ? aujourdhui : dateFin;
        if (fin.isAfter(aujourdhui)) {
            throw new ErreurMetier("DATE_FUTURE", "La restitution se date au plus tard d'aujourd'hui.");
        }
        if (fin.isBefore(a.getDateDebut())) {
            throw new ErreurMetier("DATE_INVALIDE", "La restitution ne peut pas précéder le début de l'affectation.");
        }
        a.clore(fin, Saisies.texte(observations, 500, "Observations"));
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION,
                        "Restitution du bien " + b.getNumeroInventaire())
                .entite("affectation", a.getId()).apres(instantane(b, a)).construire());
        return a;
    }

    @Transactional(readOnly = true)
    public List<Affectation> historique(Long bienId) {
        Bien b = service.visible(bienId);
        return affectations.findByBienIdOrderByDateDebutDescIdDesc(b.getId());
    }

    /** Biens confiés à l'agent connecté (RG-25), sans permission particulière. */
    @Transactional(readOnly = true)
    public List<BienConfie> mesBiens() {
        return agents.findByUtilisateurId(CloisonnementService.utilisateurCourant().id())
                .map(ag -> affectations.findByAgentIdAndDateFinIsNullOrderByDateDebut(ag.getId()).stream()
                        .map(a -> new BienConfie(biens.findById(a.getBienId()).orElseThrow(), a))
                        .toList())
                .orElse(List.of());
    }

    /** Biens encore confiés à un agent (INF-08, RG-26). */
    @Transactional(readOnly = true)
    public List<BienConfie> confiesA(Long agentId) {
        return affectations.findByAgentIdAndDateFinIsNullOrderByDateDebut(agentId).stream()
                .map(a -> new BienConfie(biens.findById(a.getBienId()).orElseThrow(), a))
                .toList();
    }

    /** Agents à qui confier un bien : recherche réservée aux gestionnaires (nom, prénom, matricule). */
    @Transactional(readOnly = true)
    public List<Agent> agents(String texte) {
        if (cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER).estVide()
                && cloisonnement.perimetre(PermissionsPatrimoine.LOGISTIQUE_GERER).estVide()) {
            throw ErreurMetier.interdit("Réservé aux gestionnaires du patrimoine.");
        }
        String motif = texte == null || texte.isBlank() ? null : "%" + texte.trim().toLowerCase() + "%";
        return agents.rechercher(true, List.of(-1L), List.of(StatutAgent.ACTIF), null, motif, PageRequest.of(0, 20))
                .getContent();
    }

    /** Vérifie le bénéficiaire ; renvoie le compte à prévenir s'il s'agit d'un agent qui en a un. */
    private Long verifierBeneficiaire(TypeBeneficiaire type, Long id) {
        switch (type) {
            case AGENT -> {
                Agent ag = agents.findById(id)
                        .orElseThrow(() -> new ErreurMetier("AGENT_INCONNU", "Agent inconnu."));
                if (ag.getStatut() != StatutAgent.ACTIF) {
                    throw new ErreurMetier("AGENT_EN_DEPART", "Cet agent quitte l'ARCA ou l'a quittée : aucun bien ne lui est plus confié.");
                }
                return ag.getUtilisateurId();
            }
            case DIRECTION -> {
                if (directions.findById(id).filter(d -> d.isActif()).isEmpty()) {
                    throw new ErreurMetier("DIRECTION_INCONNUE", "Entité inconnue ou fermée.");
                }
                return null;
            }
            case LIEU -> {
                if (lieux.findById(id).filter(l -> l.isActif()).isEmpty()) {
                    throw new ErreurMetier("LIEU_INCONNU", "Lieu inconnu ou fermé.");
                }
                return null;
            }
            default -> throw new IllegalStateException();
        }
    }

    /** État de l'affectation gardé dans le journal d'audit. */
    private static Map<String, Object> instantane(Bien b, Affectation a) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("bien", b.getNumeroInventaire());
        v.put("type_beneficiaire", a.getTypeBeneficiaire().name());
        v.put("agent_id", a.getAgentId());
        v.put("direction_id", a.getDirectionId());
        v.put("lieu_id", a.getLieuId());
        v.put("date_debut", a.getDateDebut().toString());
        v.put("date_fin", a.getDateFin() == null ? null : a.getDateFin().toString());
        return v;
    }
}
