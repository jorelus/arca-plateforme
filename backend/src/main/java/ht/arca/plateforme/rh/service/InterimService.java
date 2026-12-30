package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.InterimDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.EtatInterim;
import ht.arca.plateforme.rh.domaine.Interim;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.CompteService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.HierarchieService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import ht.arca.plateforme.socle.service.Permissions;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Intérim d'un responsable en congé (Orelus, 29 déc. 2026). Le décret du 17 mai 2005 portant organisation de
 * l'administration centrale de l'État (art. 172) laisse le chef de l'administration désigner un remplaçant de même
 * rang, avec les mêmes pouvoirs, jusqu'au retour du titulaire. D'où trois temps :
 * <ol>
 *   <li>le responsable propose son remplaçant avec sa demande de congé, parmi ceux de même rang présents à ces
 *       dates ;</li>
 *   <li>le DG voit ce nom avec la demande : son accord sur le congé vaut
 *       désignation. Il confirme sur la page Intérims si le DGA a signé le congé par délégation ou si aucun nom n'était
 *       proposé, et peut y choisir quelqu'un d'autre ; pour son propre congé, il choisit aussi hors de l'ARCA ;</li>
 *   <li>l'administrateur, seul à donner des rôles (D-14), ouvre ceux du responsable au remplaçant. Ils s'arrêtent
 *       d'eux-mêmes la veille de la reprise (D-13).</li>
 * </ol>
 * Si le congé est annulé ou refusé après coup, les rôles de l'intérim tombent avec lui. L'organigramme ne change pas :
 * le responsable reste le titulaire. Personne ne lit ici le type du congé (RG-20).
 */
@Service
public class InterimService {

    /** Rôles qui font de leur titulaire un responsable, même s'il ne figure pas à la tête d'une entité. */
    private static final Set<String> ROLES_DE_RESPONSABLE = Set.of(Permissions.ROLE_DIRECTION_GENERALE,
            Permissions.ROLE_DGA, "DIRECTEUR", "CHEF_SERVICE", "DIRECTEUR_RH", "CHEF_SERVICE_RH");

    /** Un intérim pas encore réglé est rappelé une fois, à partir de trois jours avant le départ. */
    private static final int JOURS_RAPPEL = 3;

    private static final String LIEN = "/rh/interims";

    private final InterimDepot interims;
    private final DemandeCongeDepot demandes;
    private final AgentDepot agents;
    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;
    private final AttributionRoleDepot attributions;
    private final CompteService comptes;
    private final DroitsService droits;
    private final DecisionDirectionGenerale directionGenerale;
    private final HierarchieService hierarchie;
    private final CloisonnementService cloisonnement;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final CalendrierConges calendrier;
    private final JdbcClient jdbc;
    private final Clock horloge;

    public InterimService(InterimDepot interims, DemandeCongeDepot demandes, AgentDepot agents, DirectionDepot directions,
                          UtilisateurDepot utilisateurs, AttributionRoleDepot attributions, CompteService comptes,
                          DroitsService droits, DecisionDirectionGenerale directionGenerale, HierarchieService hierarchie,
                          CloisonnementService cloisonnement, NotificationService notifications, JournalAudit audit,
                          CalendrierConges calendrier, JdbcClient jdbc, Clock horloge) {
        this.interims = interims;
        this.demandes = demandes;
        this.agents = agents;
        this.directions = directions;
        this.utilisateurs = utilisateurs;
        this.attributions = attributions;
        this.comptes = comptes;
        this.droits = droits;
        this.directionGenerale = directionGenerale;
        this.hierarchie = hierarchie;
        this.cloisonnement = cloisonnement;
        this.notifications = notifications;
        this.audit = audit;
        this.calendrier = calendrier;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    /** Un rôle du responsable à ouvrir au remplaçant ; {@code dejaDetenu} : il l'a déjà pour toute la période. */
    public record RoleATransmettre(Long attributionId, String libelle, String portee, boolean dejaDetenu) {
    }

    /**
     * Intérim d'un congé. {@code etat} vide : à désigner. {@code au} : veille de la reprise. Les trois derniers champs
     * disent ce que la personne connectée peut faire.
     */
    public record Vue(Long demandeId, String absent, String fonction, List<String> entites, LocalDate du, LocalDate au,
                      LocalDate reprise, String propose, EtatInterim etat, String remplacant, String motif, String decidePar,
                      Instant decideLe, List<RoleATransmettre> roles, String acte, boolean congeDuDg, boolean peutDesigner, boolean peutActiver,
                      boolean peutTerminer) {
    }

    /** Pour le formulaire de congé d'un responsable ; {@code dg} : il informe de son congé et choisit seul son intérimaire. */
    public record Remplacants(boolean responsable, boolean dg, List<Candidat> candidats) {
    }

    /**
     * Remplaçant proposé sur une demande ; {@code modifiable} : la personne connectée peut encore le choisir ;
     * {@code accordDesigne} : si elle accorde le congé, le remplaçant est désigné du même coup.
     */
    public record Proposition(Long remplacantId, String remplacant, boolean modifiable, boolean accordDesigne) {
    }

    /**
     * {@code empechement} : pourquoi cette personne ne peut pas être choisie ; {@code propose} : choisie par le
     * responsable absent.
     */
    public record Candidat(Long utilisateurId, String nom, String detail, boolean memeRang, boolean propose,
                           String empechement) {
    }

    // Consultation ------------------------------------------------------------------------------

    /** Congés en cours ou à venir des responsables, pour ceux qui désignent (DG) et ceux qui activent. */
    @Transactional(readOnly = true)
    public List<Vue> lister() {
        UtilisateurConnecte moi = DossierService.connecte();
        boolean decideur = directionGenerale.titre(moi, PermissionsRh.INTERIM_DESIGNER).isPresent();
        Perimetre admin = cloisonnement.perimetre(Permissions.ROLE_ATTRIBUER);
        if (!decideur && admin.estVide()) {
            throw ErreurMetier.interdit("Intérims réservés à la Direction générale et aux administrateurs.");
        }
        List<DemandeConge> conges = demandes.findByStatutAndDateRepriseAfterOrderByDateDebutAscIdAsc(
                StatutConge.ACCORDEE, droits.aujourdhui());
        Map<Long, Agent> parId = agents.findAllById(conges.stream().map(DemandeConge::getAgentId).toList()).stream()
                .collect(Collectors.toMap(Agent::getId, Function.identity()));
        Map<Long, Interim> decisions = interims.findByDemandeCongeIdIn(conges.stream().map(DemandeConge::getId).toList())
                .stream().collect(Collectors.toMap(Interim::getDemandeCongeId, Function.identity()));
        return conges.stream()
                .filter(d -> decideur || admin.couvre(parId.get(d.getAgentId()).getDirectionId()))
                .filter(d -> decisions.containsKey(d.getId()) || estResponsable(parId.get(d.getAgentId()), d))
                .map(d -> vue(d, parId.get(d.getAgentId()), decisions.get(d.getId()), moi))
                .toList();
    }

    /**
     * Agents actifs qui ont un compte : la personne que le responsable propose d'abord, puis ceux de même rang, en
     * commençant par la même direction. Qui est en congé à ces dates ne peut être choisi.
     */
    @Transactional(readOnly = true)
    public List<Candidat> candidats(Long demandeId) {
        DemandeConge d = demandes.findById(demandeId).orElseThrow(InterimService::introuvable);
        Agent absent = agents.findById(d.getAgentId()).orElseThrow();
        UtilisateurConnecte moi = DossierService.connecte();
        exigerDesignation(d, absent, moi);
        return candidats(absent, d.getDateDebut(), veilleReprise(d), d.getRemplacantProposeId()).stream()
                .filter(c -> !c.utilisateurId().equals(moi.id())).toList();
    }

    private List<Candidat> candidats(Agent absent, LocalDate du, LocalDate au, Long proposeId) {
        List<Agent> possibles = agents.enActivite(true, List.of(-1L)).stream()
                .filter(a -> a.getStatut() == StatutAgent.ACTIF && a.getUtilisateurId() != null
                        && !a.getId().equals(absent.getId()))
                .toList();
        Map<Long, Utilisateur> ouverts = utilisateurs.findAllById(possibles.stream().map(Agent::getUtilisateurId).toList())
                .stream().filter(u -> u.getStatut() == StatutUtilisateur.ACTIF)
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        Map<Long, DemandeConge> conges = possibles.isEmpty() ? Map.of()
                : demandes.accordeesSur(possibles.stream().map(Agent::getId).toList(), du, au)
                        .stream().collect(Collectors.toMap(DemandeConge::getAgentId, Function.identity(), (x, y) -> x));
        Organigramme o = organigramme();
        Direction siege = o.principale(absent);
        List<Classe> classes = possibles.stream().filter(a -> ouverts.containsKey(a.getUtilisateurId()))
                .map(a -> new Classe(a, o.priorite(siege, a), o.memeRang(siege, a), a.getUtilisateurId().equals(proposeId)))
                .toList();
        return classes.stream()
                .sorted(Comparator.comparing((Classe c) -> !c.propose()).thenComparingInt(Classe::priorite)
                        .thenComparing(c -> c.agent().getNomComplet(), String.CASE_INSENSITIVE_ORDER))
                .map(c -> {
                    DemandeConge conge = conges.get(c.agent().getId());
                    Direction dirigee = o.dirigees(c.agent().getUtilisateurId()).stream().findFirst().orElse(null);
                    String entite = dirigee != null ? dirigee.getLibelle() : o.libelle(c.agent().getDirectionId());
                    return new Candidat(c.agent().getUtilisateurId(), c.agent().getNomComplet(),
                            c.agent().getPoste() == null ? entite : c.agent().getPoste() + ", " + entite,
                            c.memeRang(), c.propose(),
                            conge == null ? null : "en congé du " + Textes.dateFr(conge.getDateDebut()) + " au "
                                    + Textes.dateFr(conge.getDateFin()));
                })
                .toList();
    }

    private record Classe(Agent agent, int priorite, boolean memeRang, boolean propose) {
    }

    // Proposition du responsable ----------------------------------------------------------------

    /**
     * Qui l'agent connecté peut proposer pendant son absence : les responsables de même rang (art. 172). Les congés des
     * autres ne sont pas détaillés, seulement le fait qu'ils sont absents. {@code responsable} faux : rien à proposer.
     */
    @Transactional(readOnly = true)
    public Remplacants remplacantsPossibles(LocalDate du, LocalDate au) {
        Agent a = agents.findByUtilisateurId(DossierService.connecte().id()).orElse(null);
        if (a == null || au.isBefore(du) || !estResponsable(a, du)) {
            return new Remplacants(false, false, List.of());
        }
        return new Remplacants(true, estCongeDuDg(a), candidats(a, du, calendrier.dateReprise(au).minusDays(1), null).stream()
                .filter(Candidat::memeRang)
                .map(c -> new Candidat(c.utilisateurId(), c.nom(), c.detail(), true, false,
                        c.empechement() == null ? null : "en congé à ces dates"))
                .toList());
    }

    /**
     * Remplaçant proposé avec la demande de congé, ou retiré ({@code remplacantId} vide). L'appelant a vérifié que la
     * demande est encore modifiable.
     */
    @Transactional
    public void enregistrerProposition(DemandeConge d, Agent absent, Long remplacantId) {
        String nom = null;
        if (remplacantId != null) {
            if (!estResponsable(absent, d)) {
                throw new ErreurMetier("PAS_RESPONSABLE", "Seul un responsable propose un remplaçant pendant son congé.");
            }
            Candidat c = candidats(absent, d.getDateDebut(), veilleReprise(d), null).stream()
                    .filter(x -> x.memeRang() && x.utilisateurId().equals(remplacantId)).findFirst()
                    .orElseThrow(() -> new ErreurMetier("REMPLACANT_INCONNU",
                            "Proposez un responsable de même rang que vous, en activité et qui a un compte ouvert."));
            if (c.empechement() != null) {
                throw new ErreurMetier("REMPLACANT_ABSENT", c.nom() + " est en congé à ces dates.");
            }
            nom = c.nom();
        }
        d.setRemplacantProposeId(remplacantId);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION, nom == null
                        ? "Remplaçant proposé retiré de la demande de congé n° " + d.getId()
                        : nom + " proposé pour l'intérim de " + absent.getNomComplet() + ", " + periode(d))
                .entite("demande_conge", d.getId()).construire());
    }

    /** Le responsable propose, ou change sa proposition, tant que la Direction générale n'a désigné personne. */
    @Transactional
    public void proposer(Long demandeId, Long remplacantId) {
        DemandeConge d = demandes.verrouiller(demandeId).orElseThrow(InterimService::introuvable);
        Agent absent = agents.findById(d.getAgentId()).orElseThrow();
        if (!DossierService.estLuiMeme(absent, DossierService.connecte())) {
            throw ErreurMetier.interdit("Seul le responsable qui part en congé propose son remplaçant.");
        }
        if (!peutProposer(d, absent)) {
            throw new ErreurMetier("INTERIM_FERME", "Cette demande n'attend pas de remplaçant : le congé est clos, ou la "
                    + "Direction générale a déjà décidé.");
        }
        enregistrerProposition(d, absent, remplacantId);
        if (d.getStatut() == StatutConge.ACCORDEE) {
            notifications.notifierTous(designateurs(absent).stream().filter(x -> !x.equals(absent.getUtilisateurId())).toList(),
                    Module.RH, "INTERIM_PROPOSE", "Remplaçant proposé par " + absent.getNomComplet(),
                    absent.getNomComplet() + " propose " + nom(remplacantId) + " pour son intérim, " + periode(d)
                            + ". Désignez qui l'assure.", LIEN);
        }
    }

    /** Ce que la fiche d'une demande dit de la proposition ; vide si l'agent n'est pas un responsable. */
    @Transactional(readOnly = true)
    public Proposition proposition(DemandeConge d, Agent absent) {
        if (d.getRemplacantProposeId() == null && !estResponsable(absent, d)) {
            return null;
        }
        UtilisateurConnecte moi = DossierService.connecte();
        return new Proposition(d.getRemplacantProposeId(), nom(d.getRemplacantProposeId()),
                DossierService.estLuiMeme(absent, moi) && peutProposer(d, absent),
                designe(moi, absent) || estCongeDuDg(absent));
    }

    private boolean peutProposer(DemandeConge d, Agent absent) {
        return (d.getStatut() == StatutConge.EN_COURS || ouvert(d)) && estResponsable(absent, d)
                && interims.findByDemandeCongeId(d.getId()).filter(i -> i.getEtat() != EtatInterim.ANNULE).isEmpty();
    }

    // Décision du DG ----------------------------------------------------------------------------

    /** Désigne le remplaçant ; {@code motif} obligatoire s'il n'est ni de même rang ni l'adjoint du DG (art. 172). */
    @Transactional
    public Vue designer(Long demandeId, Long remplacantId, String motif) {
        DemandeConge d = demandes.verrouiller(demandeId).orElseThrow(InterimService::introuvable);
        Agent absent = agents.findById(d.getAgentId()).orElseThrow();
        UtilisateurConnecte moi = DossierService.connecte();
        exigerDesignation(d, absent, moi);
        String m = Textes.nettoyer(motif);
        Candidat choisi = candidats(demandeId).stream().filter(c -> c.utilisateurId().equals(remplacantId)).findFirst()
                .orElseThrow(() -> new ErreurMetier("REMPLACANT_INCONNU", "Choisissez un agent en activité qui a un "
                        + "compte ouvert, autre que vous et que le responsable absent."));
        if (choisi.empechement() != null) {
            throw new ErreurMetier("REMPLACANT_ABSENT", choisi.nom() + " est " + choisi.empechement() + ".");
        }
        if (m == null && !choisi.memeRang()) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", choisi.nom() + " n'est pas de même rang que "
                    + absent.getNomComplet() + " : indiquez pourquoi ce choix.");
        }
        return vue(d, absent, retenir(d, absent, choisi, m, moi.id()), moi);
    }

    /** Enregistre la désignation, prévient les intéressés et demande à l'administrateur d'ouvrir les accès. */
    private Interim retenir(DemandeConge d, Agent absent, Candidat choisi, String m, Long par) {
        Long remplacantId = choisi.utilisateurId();
        Interim i = interims.findByDemandeCongeId(d.getId()).orElseGet(() -> new Interim(d.getId()));
        Long ancien = i.getEtat() == EtatInterim.DESIGNE ? i.getRemplacantId() : null;
        i.decider(remplacantId, m, par, horloge.instant());
        interims.save(i);
        String periode = periode(d);
        tracer(i, ActionAudit.MODIFICATION, choisi.nom() + " désigné pour l'intérim de " + absent.getNomComplet() + ", "
                + periode + (m == null ? "" : ". Motif : " + m));
        if (ancien != null && !ancien.equals(remplacantId)) {
            notifications.notifier(ancien, Module.RH, "INTERIM_RETIRE", "Intérim confié à une autre personne",
                    "Vous n'assurez plus l'intérim de " + absent.getNomComplet() + ", " + periode + ".", null);
        }
        notifications.notifier(remplacantId, Module.RH, "INTERIM_DESIGNE", "Intérim de " + absent.getNomComplet(),
                "Vous assurez l'intérim de " + absent.getNomComplet() + ", " + periode
                        + ". Vos accès seront ouverts pour cette période.", null);
        notifications.notifier(absent.getUtilisateurId(), Module.RH, "INTERIM_DESIGNE", "Votre intérim pendant votre congé",
                choisi.nom() + " assure votre intérim, " + periode + ".", "/rh/conges/" + d.getId());
        if (rolesATransmettre(absent, d, remplacantId).stream().allMatch(RoleATransmettre::dejaDetenu)) {
            // Aucun accès à ouvrir : rien à demander à l'administrateur.
            i.activer(List.of(), par, horloge.instant());
        } else {
            notifications.notifierTous(administrateurs(remplacantId), Module.RH, "INTERIM_A_ACTIVER",
                    "Intérim à activer : " + absent.getNomComplet(),
                    choisi.nom() + " assure l'intérim de " + absent.getNomComplet() + ", " + periode
                            + ". Ouvrez ses accès pour cette période.", LIEN);
        }
        return i;
    }

    /**
     * Le DG se fait remplacer par quelqu'un d'une autre institution, d'habitude un homologue du MEF (Orelus, 29 déc. 2026).
     * SIGA garde son nom, sa fonction et la référence de l'écrit ; il n'a pas de compte, donc aucun accès.
     */
    @Transactional
    public Vue confierAUnExterieur(Long demandeId, String nom, String fonction, String acte) {
        DemandeConge d = demandes.verrouiller(demandeId).orElseThrow(InterimService::introuvable);
        Agent absent = agents.findById(d.getAgentId()).orElseThrow();
        UtilisateurConnecte moi = DossierService.connecte();
        exigerDesignation(d, absent, moi);
        if (!estCongeDuDg(absent)) {
            throw new ErreurMetier("EXTERIEUR_DG_SEULEMENT", "Seul le DG peut être remplacé par une personne extérieure à l'ARCA.");
        }
        String n = Textes.nettoyer(nom);
        String f = Textes.nettoyer(fonction);
        if (n == null || f == null) {
            throw new ErreurMetier("EXTERIEUR_INCOMPLET", "Indiquez le nom de l'intérimaire, sa fonction et son institution.");
        }
        Interim i = interims.findByDemandeCongeId(demandeId).orElseGet(() -> new Interim(demandeId));
        prevenirAncien(i, d, absent);
        i.confierA(n, f, Textes.nettoyer(acte), moi.id(), horloge.instant());
        interims.save(i);
        tracer(i, ActionAudit.MODIFICATION, n + " (" + f + ") assure l'intérim de " + absent.getNomComplet() + ", " + periode(d)
                + (i.getExterieurActe() == null ? "" : ". Acte : " + i.getExterieurActe()));
        return vue(d, absent, i, moi);
    }

    /** Dit à la personne désignée auparavant qu'elle n'assure plus cet intérim. */
    private void prevenirAncien(Interim i, DemandeConge d, Agent absent) {
        if (i.getEtat() == EtatInterim.DESIGNE && i.getRemplacantId() != null) {
            notifications.notifier(i.getRemplacantId(), Module.RH, "INTERIM_RETIRE", "Intérim retiré",
                    "Vous n'assurez plus l'intérim de " + absent.getNomComplet() + ", " + periode(d) + ".", null);
        }
    }

    /** Aucun remplaçant pour ce congé (absence courte, par exemple). */
    @Transactional
    public Vue sansInterim(Long demandeId, String motif) {
        DemandeConge d = demandes.verrouiller(demandeId).orElseThrow(InterimService::introuvable);
        Agent absent = agents.findById(d.getAgentId()).orElseThrow();
        UtilisateurConnecte moi = DossierService.connecte();
        exigerDesignation(d, absent, moi);
        Interim i = interims.findByDemandeCongeId(demandeId).orElseGet(() -> new Interim(demandeId));
        prevenirAncien(i, d, absent);
        i.decider(null, Textes.nettoyer(motif), moi.id(), horloge.instant());
        interims.save(i);
        tracer(i, ActionAudit.MODIFICATION, "Pas d'intérim pour " + absent.getNomComplet() + ", " + periode(d));
        return vue(d, absent, i, moi);
    }

    // Accès, par l'administrateur (D-14) ----------------------------------------------------------

    /**
     * Donne au remplaçant les rôles choisis du responsable, avec la même portée, jusqu'à la veille de la reprise. Les
     * contrôles habituels de l'attribution s'appliquent (dossier RH, pas son propre compte, alerte à la DG).
     */
    @Transactional
    public Vue activer(Long demandeId, Collection<Long> attributionIds) {
        DemandeConge d = demandes.verrouiller(demandeId).orElseThrow(InterimService::introuvable);
        Agent absent = agents.findById(d.getAgentId()).orElseThrow();
        UtilisateurConnecte moi = DossierService.connecte();
        cloisonnement.exigerAcces(Permissions.ROLE_ATTRIBUER, absent.getDirectionId());
        Interim i = interims.findByDemandeCongeId(demandeId).filter(x -> x.getEtat() == EtatInterim.DESIGNE && ouvert(d))
                .orElseThrow(() -> new ErreurMetier("INTERIM_FERME", "Aucun intérim à activer pour ce congé."));
        Map<Long, RoleATransmettre> possibles = rolesATransmettre(absent, d, i.getRemplacantId()).stream()
                .filter(r -> !r.dejaDetenu()).collect(Collectors.toMap(RoleATransmettre::attributionId, Function.identity()));
        if (attributionIds == null || attributionIds.isEmpty() || !possibles.keySet().containsAll(attributionIds)) {
            throw new ErreurMetier("ROLES_INVALIDES", "Choisissez au moins un rôle à ouvrir, parmi ceux du responsable.");
        }
        List<Long> creees = new ArrayList<>();
        for (AttributionRole a : attributions.findAllById(Set.copyOf(attributionIds))) {
            LocalDate debut = debut(d);
            LocalDate fin = a.getDateFin() != null && a.getDateFin().isBefore(veilleReprise(d))
                    ? a.getDateFin() : veilleReprise(d);
            creees.add(comptes.attribuer(i.getRemplacantId(), new CompteService.SaisieAttribution(a.getRole().getId(),
                    a.getDirection() == null ? null : a.getDirection().getId(), a.isInclutSousDirections(), debut, fin,
                    "Intérim de " + absent.getNomComplet())).getId());
        }
        i.activer(creees, moi.id(), horloge.instant());
        tracer(i, ActionAudit.MODIFICATION, "Accès ouverts pour l'intérim de " + absent.getNomComplet() + ", " + periode(d));
        return vue(d, absent, i, moi);
    }

    /** Arrête l'intérim avant le retour prévu : ses rôles sont retirés, le DG peut désigner quelqu'un d'autre. */
    @Transactional
    public Vue terminer(Long demandeId, String motif) {
        DemandeConge d = demandes.verrouiller(demandeId).orElseThrow(InterimService::introuvable);
        Agent absent = agents.findById(d.getAgentId()).orElseThrow();
        UtilisateurConnecte moi = DossierService.connecte();
        cloisonnement.exigerAcces(Permissions.ROLE_ATTRIBUER, absent.getDirectionId());
        Interim i = interims.findByDemandeCongeId(demandeId).filter(x -> x.getEtat() == EtatInterim.ACTIF)
                .orElseThrow(() -> new ErreurMetier("INTERIM_FERME", "Aucun intérim en cours pour ce congé."));
        if (moi.id().equals(i.getRemplacantId())) {
            throw ErreurMetier.interdit("Un autre administrateur doit arrêter votre propre intérim.");
        }
        String m = Textes.nettoyer(motif);
        if (m == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez pourquoi l'intérim s'arrête.");
        }
        fermer(i, d, absent, EtatInterim.TERMINE, "Motif : " + m);
        notifications.notifierTous(designateurs(absent).stream().filter(x -> !x.equals(moi.id())).toList(), Module.RH,
                "INTERIM_TERMINE", "Intérim arrêté : " + absent.getNomComplet(), "Motif : " + m
                        + " Vous pouvez désigner une autre personne.", LIEN);
        return vue(d, absent, i, moi);
    }

    // Suites d'une décision sur le congé ----------------------------------------------------------

    /**
     * Un congé vient d'être accordé. L'accord du DG vaut désignation du remplaçant proposé dans la demande (art. 172) ; pour
     * le congé du DG, qui l'informe seulement, c'est sa propre proposition qui désigne. Accord signé par le DGA, aucun nom, ou
     * personne plus disponible : le DG est invité à désigner.
     */
    @Transactional
    public void congeAccorde(DemandeConge d, Agent absent) {
        if (!ouvert(d) || !estResponsable(absent, d)) {
            return;
        }
        UtilisateurConnecte moi = CloisonnementService.utilisateurCourant(); // vide au rattrapage automatique
        boolean congeDuDg = estCongeDuDg(absent);
        Candidat propose = d.getRemplacantProposeId() == null ? null
                : candidats(absent, d.getDateDebut(), veilleReprise(d), d.getRemplacantProposeId()).stream()
                        .filter(c -> c.propose() && c.memeRang() && c.empechement() == null).findFirst().orElse(null);
        if (propose != null && moi != null && (congeDuDg || designe(moi, absent))) {
            retenir(d, absent, propose, null, congeDuDg ? absent.getUtilisateurId() : moi.id());
            return;
        }
        if (congeDuDg) {
            notifications.notifier(absent.getUtilisateurId(), Module.RH, "INTERIM_A_DESIGNER", "Choisissez votre intérimaire",
                    "Votre congé est enregistré, " + periode(d) + ". Indiquez qui assure votre intérim, même une personne "
                            + "extérieure à l'ARCA.", LIEN);
            return;
        }
        notifications.notifierTous(designateurs(absent), Module.RH, "INTERIM_A_DESIGNER",
                "Intérim à prévoir : " + absent.getNomComplet(),
                absent.getNomComplet() + " sera en congé, " + periode(d) + ". "
                        + (d.getRemplacantProposeId() == null ? "Aucun remplaçant n'est encore proposé."
                                : "Remplaçant proposé : " + nom(d.getRemplacantProposeId())
                                        + (propose == null ? ", qui n'est plus disponible." : "."))
                        + " Désignez qui assure l'intérim.", LIEN);
        if (propose == null) {
            notifications.notifier(absent.getUtilisateurId(), Module.RH, "INTERIM_A_PROPOSER", "Proposez votre remplaçant",
                    "Votre congé est accordé, " + periode(d) + ". Proposez la personne qui vous remplacera.",
                    "/rh/conges/" + d.getId());
        }
    }

    /** Le congé n'aura pas lieu (annulé, ou refusé par le DG après la signature du DGA) : l'intérim tombe avec lui. */
    @Transactional
    public void congeRetire(DemandeConge d, Agent absent) {
        interims.findByDemandeCongeId(d.getId())
                .filter(i -> i.getEtat() != EtatInterim.ANNULE)
                .ifPresent(i -> fermer(i, d, absent, EtatInterim.ANNULE, "Le congé n'aura pas lieu."));
    }

    /** Chaque matin : intérims pas encore réglés alors que le départ approche. Un seul rappel par congé et par étape. */
    @Scheduled(cron = "${arca.rh.avis-planification:0 0 9 * * *}", zone = "America/Port-au-Prince")
    @Transactional
    public int rappeler() {
        LocalDate jour = droits.aujourdhui();
        int envoyes = 0;
        for (DemandeConge d : demandes.findByStatutAndDateRepriseAfterOrderByDateDebutAscIdAsc(StatutConge.ACCORDEE, jour)) {
            Agent absent = agents.findById(d.getAgentId()).orElseThrow();
            Interim i = interims.findByDemandeCongeId(d.getId()).orElse(null);
            boolean aDesigner = i == null || i.getEtat() == EtatInterim.ANNULE;
            boolean aActiver = i != null && i.getEtat() == EtatInterim.DESIGNE;
            if (d.getDateDebut().isAfter(jour.plusDays(JOURS_RAPPEL)) || !aDesigner && !aActiver
                    || aDesigner && !estResponsable(absent, d)
                    || !noter(aDesigner ? "INTERIM_A_DESIGNER" : "INTERIM_A_ACTIVER", d)) {
                continue;
            }
            notifications.notifierTous(aDesigner ? designateurs(absent) : administrateurs(i.getRemplacantId()), Module.RH,
                    aDesigner ? "INTERIM_A_DESIGNER" : "INTERIM_A_ACTIVER",
                    "Rappel, intérim à " + (aDesigner ? "prévoir : " : "activer : ") + absent.getNomComplet(),
                    "Congé de " + absent.getNomComplet() + ", " + periode(d) + ". "
                            + (aDesigner ? "Personne n'est encore désigné." : "Les accès du remplaçant ne sont pas ouverts."),
                    LIEN);
            envoyes++;
        }
        return envoyes;
    }

    // Règles --------------------------------------------------------------------------------------

    /**
     * Le DG désigne (art. 172), jamais le DGA. Pour son propre congé, le DG choisit lui-même et lui seul (Orelus, 29 déc.
     * 2026) : son intérimaire ne choisit pas à sa place.
     */
    private boolean peutDesigner(DemandeConge d, Agent absent, Interim i, UtilisateurConnecte moi) {
        return designe(moi, absent) && ouvert(d) && (i == null || i.getEtat() != EtatInterim.ACTIF || i.getExterieurNom() != null);
    }

    private boolean designe(UtilisateurConnecte moi, Agent absent) {
        return directionGenerale.titre(moi, PermissionsRh.INTERIM_DESIGNER).filter(t -> t == Titre.DG).isPresent()
                && (!estCongeDuDg(absent) || DossierService.estLuiMeme(absent, moi));
    }

    private void exigerDesignation(DemandeConge d, Agent absent, UtilisateurConnecte moi) {
        Interim i = interims.findByDemandeCongeId(d.getId()).orElse(null);
        if (!designe(moi, absent)) {
            throw ErreurMetier.interdit("Seul le DG désigne un intérimaire ; pour son congé, il choisit lui-même.");
        }
        if (!ouvert(d) || !estResponsable(absent, d)) {
            throw new ErreurMetier("INTERIM_FERME", "Ce congé n'appelle pas d'intérim.");
        }
        if (i != null && i.getEtat() == EtatInterim.ACTIF && i.getExterieurNom() == null) {
            throw new ErreurMetier("INTERIM_ACTIF",
                    "Les accès du remplaçant sont déjà ouverts : l'administrateur doit d'abord arrêter cet intérim.");
        }
    }

    /** Congé accordé dont le responsable n'est pas encore revenu. */
    private boolean ouvert(DemandeConge d) {
        return d.getStatut() == StatutConge.ACCORDEE && d.getDateReprise().isAfter(droits.aujourdhui());
    }

    /** À la tête d'une entité (ou adjoint du DG) dans l'organigramme, ou titulaire d'un rôle de responsable au départ. */
    private boolean estResponsable(Agent a, DemandeConge d) {
        return estResponsable(a, debut(d));
    }

    private boolean estResponsable(Agent a, LocalDate jour) {
        return a.getUtilisateurId() != null && (!organigramme().dirigees(a.getUtilisateurId()).isEmpty()
                || attributions.trouverActives(a.getUtilisateurId(), jour).stream()
                        .anyMatch(x -> ROLES_DE_RESPONSABLE.contains(x.getRole().getCode())));
    }

    /**
     * « Les mêmes pouvoirs » (art. 172) : tous les rôles du responsable au jour du départ, sauf celui
     * d'administrateur de la plateforme, qui tient à la personne et non à son poste.
     */
    private List<RoleATransmettre> rolesATransmettre(Agent absent, DemandeConge d, Long remplacantId) {
        List<AttributionRole> siens = remplacantId == null ? List.of() : attributions.historique(remplacantId);
        return attributions.trouverActives(absent.getUtilisateurId(), debut(d)).stream()
                .filter(a -> !Permissions.ROLE_ADMIN.equals(a.getRole().getCode()))
                .sorted(Comparator.comparing((AttributionRole a) -> a.getRole().getLibelle()).thenComparing(AttributionRole::getId))
                .map(a -> new RoleATransmettre(a.getId(), a.getRole().getLibelle(),
                        a.getDirection() == null ? "toute l'ARCA" : a.getDirection().getLibelle(),
                        siens.stream().anyMatch(s -> s.getRole().getId().equals(a.getRole().getId())
                                && Objects.equals(porteeDe(s), porteeDe(a))
                                && (s.isInclutSousDirections() || !a.isInclutSousDirections())
                                && s.estActiveLe(debut(d)) && s.estActiveLe(veilleReprise(d)))))
                .toList();
    }

    private static Long porteeDe(AttributionRole a) {
        return a.getDirection() == null ? null : a.getDirection().getId();
    }

    /** Premier jour de l'intérim : celui du congé, ou aujourd'hui s'il a déjà commencé. */
    private LocalDate debut(DemandeConge d) {
        return d.getDateDebut().isBefore(droits.aujourdhui()) ? droits.aujourdhui() : d.getDateDebut();
    }

    /** L'intérim couvre aussi le week-end ou le jour férié qui précède la reprise. */
    private static LocalDate veilleReprise(DemandeConge d) {
        return d.getDateReprise().minusDays(1);
    }

    private static String periode(DemandeConge d) {
        return "du " + Textes.dateFr(d.getDateDebut()) + " au " + Textes.dateFr(veilleReprise(d));
    }

    /** Retire les rôles ouverts pour l'intérim et prévient le remplaçant. */
    private void fermer(Interim i, DemandeConge d, Agent absent, EtatInterim fin, String raison) {
        comptes.retirerFinInterim(i.getAttributions(), "fin de l'intérim de " + absent.getNomComplet());
        boolean prevenir = i.getRemplacantId() != null
                && (i.getEtat() == EtatInterim.DESIGNE || i.getEtat() == EtatInterim.ACTIF);
        i.clore(fin);
        tracer(i, ActionAudit.ANNULATION, "Fin de l'intérim de " + absent.getNomComplet() + ", " + periode(d) + ". " + raison);
        if (prevenir) {
            notifications.notifier(i.getRemplacantId(), Module.RH, "INTERIM_RETIRE", "Fin de l'intérim de "
                    + absent.getNomComplet(), raison + " Les accès ouverts pour cet intérim sont retirés.", null);
        }
    }

    /** Le DG, ou qui a son rôle pour une période ; pour le congé du DG, lui seul. */
    private List<Long> designateurs(Agent absent) {
        return estCongeDuDg(absent) ? List.of(absent.getUtilisateurId())
                : directionGenerale.decideurs(PermissionsRh.INTERIM_DESIGNER, null);
    }

    private boolean estCongeDuDg(Agent absent) {
        return hierarchie.estLeDg(absent.getUtilisateurId());
    }

    /** Administrateurs, sauf le remplaçant : personne ne se donne un rôle. */
    private List<Long> administrateurs(Long remplacantId) {
        return attributions.titulairesActifs(Permissions.ROLE_ADMIN, droits.aujourdhui()).stream()
                .filter(id -> !id.equals(remplacantId)).toList();
    }

    private Vue vue(DemandeConge d, Agent absent, Interim i, UtilisateurConnecte moi) {
        EtatInterim etat = i == null || i.getEtat() == EtatInterim.ANNULE ? null : i.getEtat();
        boolean admin = cloisonnement.perimetre(Permissions.ROLE_ATTRIBUER).couvre(absent.getDirectionId());
        boolean pasMoi = i == null || !moi.id().equals(i.getRemplacantId());
        return new Vue(d.getId(), absent.getNomComplet(), absent.getPoste(),
                organigramme().dirigees(absent.getUtilisateurId()).stream().map(Direction::getLibelle).toList(),
                d.getDateDebut(), veilleReprise(d), d.getDateReprise(), nom(d.getRemplacantProposeId()), etat,
                etat == null ? null : remplacant(i), etat == null ? null : i.getMotif(),
                etat == null ? null : nom(i.getDecidePar()), etat == null ? null : i.getDecideLe(),
                rolesDeLaVue(d, absent, i, etat), etat == null ? null : i.getExterieurActe(), estCongeDuDg(absent),
                peutDesigner(d, absent, i, moi),
                admin && pasMoi && ouvert(d) && etat == EtatInterim.DESIGNE,
                admin && pasMoi && ouvert(d) && etat == EtatInterim.ACTIF && i.getExterieurNom() == null);
    }

    /** Avant l'activation, les rôles à ouvrir ; ensuite, ceux qui l'ont été. */
    private List<RoleATransmettre> rolesDeLaVue(DemandeConge d, Agent absent, Interim i, EtatInterim etat) {
        if (etat != EtatInterim.ACTIF) {
            return etat == EtatInterim.DESIGNE || etat == null
                    ? rolesATransmettre(absent, d, etat == null ? null : i.getRemplacantId()) : List.of();
        }
        return attributions.findAllById(i.getAttributions()).stream()
                .map(a -> new RoleATransmettre(a.getId(), a.getRole().getLibelle(),
                        a.getDirection() == null ? "toute l'ARCA" : a.getDirection().getLibelle(), false))
                .toList();
    }

    private String remplacant(Interim i) {
        return i.getExterieurNom() == null ? nom(i.getRemplacantId()) : i.getExterieurNom() + ", " + i.getExterieurFonction();
    }

    private String nom(Long utilisateurId) {
        return utilisateurId == null ? null
                : utilisateurs.findById(utilisateurId).map(Utilisateur::getNomComplet).orElse(null);
    }

    private void tracer(Interim i, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume).entite("interim", i.getId()).construire());
    }

    private boolean noter(String nature, DemandeConge d) {
        return jdbc.sql("INSERT INTO rh.avis_envoye (nature, objet_id, jour) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                .params(nature, d.getId(), d.getDateDebut()).update() == 1;
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Demande introuvable.");
    }

    private Organigramme organigramme() {
        return new Organigramme(directions.toutes().stream().filter(Direction::isActif).toList());
    }

    /** L'organigramme du jour, lu une fois, pour comparer les rangs. */
    private record Organigramme(List<Direction> actives) {

        /** Ordre des propositions. */
        static final int ADJOINT = 0;
        static final int MEME_RANG_PROCHE = 1;
        static final int MEME_RANG = 2;
        static final int AUTRE = 3;

        /** Entités que ce compte dirige, ou dont il est l'adjoint, la plus haute d'abord ; aucune pour un agent sans compte. */
        List<Direction> dirigees(Long utilisateurId) {
            if (utilisateurId == null) {
                return List.of();
            }
            return actives.stream()
                    .filter(x -> utilisateurId.equals(x.getResponsableId()) || utilisateurId.equals(x.getAdjointId()))
                    .sorted(Comparator.comparing(Direction::getType).thenComparing(Direction::getLibelle)).toList();
        }

        /** L'entité que l'absent dirige, sinon celle où il est affecté. */
        Direction principale(Agent a) {
            return dirigees(a.getUtilisateurId()).stream().findFirst()
                    .or(() -> trouver(a.getDirectionId())).orElse(null);
        }

        Optional<Direction> trouver(Long id) {
            return actives.stream().filter(x -> x.getId().equals(id)).findFirst();
        }

        String libelle(Long id) {
            return trouver(id).map(Direction::getLibelle).orElse("");
        }

        /** Dirige une entité du rang de {@code siege} ; à la Direction générale, le DG et son adjoint se suppléent. */
        boolean memeRang(Direction siege, Agent a) {
            return siege != null && dirigees(a.getUtilisateurId()).stream()
                    .anyMatch(x -> rang(x.getType()) == rang(siege.getType()));
        }

        int priorite(Direction siege, Agent a) {
            if (!memeRang(siege, a)) {
                return AUTRE;
            }
            if (siege.getType() == TypeDirection.DIRECTION_GENERALE) {
                return ADJOINT;
            }
            Long parent = siege.getParent() == null ? null : siege.getParent().getId();
            return dirigees(a.getUtilisateurId()).stream().anyMatch(x -> rang(x.getType()) == rang(siege.getType())
                    && x.getParent() != null && x.getParent().getId().equals(parent)) ? MEME_RANG_PROCHE : MEME_RANG;
        }

        /** Direction, unité et cellule ont le même rang (D-44). */
        private static int rang(TypeDirection t) {
            return t.estDeRangDirection() ? TypeDirection.DIRECTION.ordinal() : t.ordinal();
        }
    }
}
