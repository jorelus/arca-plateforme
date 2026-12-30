package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.BanqueDepot;
import ht.arca.plateforme.rh.depot.PretDepot;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.Banque;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.EtatPret;
import ht.arca.plateforme.rh.domaine.Pret;
import ht.arca.plateforme.rh.domaine.TypePret;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.HierarchieService;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prêts de l'agent (Orelus, 22 déc.) : à une banque, en précisant laquelle, ou internes. Même confidentialité
 * que la rémunération. L'agent déclare lui-même son prêt à la banque et demande son prêt interne, que la DRH
 * puis le DG accorde ou refuse ; la mensualité d'un prêt interne accordé est retenue sur le salaire. Le journal note l'opération, jamais la banque ni le montant.
 */
@Service
public class PretService {

    private static final List<EtatPret> EN_ATTENTE = List.of(EtatPret.DEMANDE, EtatPret.VISE);

    private final PretDepot prets;
    private final BanqueDepot banques;
    private final DossierService dossiers;
    private final AgentDepot agents;
    private final CloisonnementService cloisonnement;
    private final TitulairesRequetes titulaires;
    private final DecisionDirectionGenerale directionGenerale;
    private final HierarchieService hierarchie;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;
    private final DecisionPapierService papiers;

    public PretService(PretDepot prets, BanqueDepot banques, DossierService dossiers, AgentDepot agents,
                       CloisonnementService cloisonnement, TitulairesRequetes titulaires,
                       DecisionDirectionGenerale directionGenerale, HierarchieService hierarchie, NotificationService notifications,
                       JournalAudit audit, Clock horloge,
                       DecisionPapierService papiers) {
        this.papiers = papiers;
        this.directionGenerale = directionGenerale;
        this.hierarchie = hierarchie;
        this.agents = agents;
        this.cloisonnement = cloisonnement;
        this.titulaires = titulaires;
        this.notifications = notifications;
        this.prets = prets;
        this.banques = banques;
        this.dossiers = dossiers;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(TypePret type, String banqueCode, BigDecimal montant, LocalDate datePret,
                         BigDecimal mensualite, LocalDate dateFin, BigDecimal soldeReleve, LocalDate soldeAu,
                         LocalDate rembourseLe) {
    }

    @Transactional(readOnly = true)
    public List<Pret> lister(Long agentId) {
        return prets.findByAgentIdOrderByIdDesc(dossiers.visible(agentId).getId());
    }

    /** Solde du jour et fin du remboursement. */
    public ReglesPret.Suivi suivi(Pret p) {
        return ReglesPret.au(LocalDate.now(horloge), p);
    }

    /** Ajoute un prêt au dossier, après contrôle de la retenue mensuelle. */
    @Transactional
    public Pret ajouter(Long agentId, Saisie s) {
        Agent a = dossiers.gerable(agentId);
        valider(s, null);
        Pret p = new Pret(a.getId());
        appliquer(p, s);
        verifierRetenue(a, p);
        prets.save(p);
        tracer(ActionAudit.CREATION, "Prêt ajouté au dossier ", a, p);
        return p;
    }

    /** Modifie un prêt. Ce que la Direction générale a décidé (type, montant, mensualité) ne change pas. */
    @Transactional
    public Pret modifier(Long agentId, Long pretId, Saisie s, Integer version) {
        Agent a = dossiers.gerable(agentId);
        Pret p = duDossier(a.getId(), pretId);
        Textes.verifierVersion(Pret.class, p.getVersion(), version);
        if (p.getDecideA() != null && (s.type() != p.getType()
                || !memeMontant(s.montant(), p.getMontant()) || !memeMontant(s.mensualite(), p.getMensualite()))) {
            // Le DRH ne change pas une décision de la Direction générale (Orelus, 23 déc. 2026) ; le suivi
            // (dates, solde relevé, remboursement) reste tenu par la RH.
            throw ErreurMetier.interdit("Type, montant et mensualité ont été décidés par la Direction générale : "
                    + "la RH ne les change pas.");
        }
        valider(s, p);
        appliquer(p, s);
        verifierRetenue(a, p);
        prets.flush();
        tracer(ActionAudit.MODIFICATION, "Prêt modifié dans le dossier ", a, p);
        return p;
    }

    /** Retire un prêt du dossier, sauf s'il a été décidé par la Direction générale. */
    @Transactional
    public void supprimer(Long agentId, Long pretId) {
        Agent a = dossiers.gerable(agentId);
        Pret p = duDossier(a.getId(), pretId);
        if (p.getDecideA() != null) {
            throw ErreurMetier.interdit("Ce prêt a été décidé par la Direction générale : la RH ne le retire pas.");
        }
        prets.delete(p);
        tracer(ActionAudit.ANNULATION, "Prêt retiré du dossier ", a, p);
    }

    // Côté agent ----------------------------------------------------------------------------------

    /** Ce que l'agent saisit pour lui-même ; les autres champs du prêt sont tenus par la RH. */
    public record Demande(TypePret type, String banqueCode, BigDecimal montant, BigDecimal mensualite,
                          LocalDate datePret, LocalDate dateFin) {
    }

    /** Un prêt à la banque est enregistré aussitôt ; un prêt interne attend la décision. */
    @Transactional
    public Pret demander(Long agentId, Demande d) {
        Agent a = sonDossier(agentId);
        boolean interne = d.type() == TypePret.INTERNE;
        Saisie s = new Saisie(d.type(), d.banqueCode(), d.montant(), interne ? null : d.datePret(), d.mensualite(),
                interne ? null : d.dateFin(), null, null, null);
        valider(s, null);
        if (d.mensualite() == null) {
            throw new ErreurMetier("MENSUALITE_INVALIDE", "Indiquez le montant remboursé chaque mois.");
        }
        if (interne && prets.existsByAgentIdAndEtatIn(a.getId(), EN_ATTENTE)) {
            throw new ErreurMetier("DEMANDE_EN_COURS", "Une demande de prêt interne attend déjà une décision.");
        }
        Pret p = new Pret(a.getId());
        appliquer(p, s);
        verifierRetenue(a, p);
        if (interne) {
            // Pas d'avis de la DRH sur sa propre demande, ni sur celle du DG ou du DGA, ses supérieurs.
            p.setEtat(peut(PermissionsRh.PRET_VISER, a) || hierarchie.estDgOuDga(a.getUtilisateurId())
                    ? EtatPret.VISE : EtatPret.DEMANDE);
        }
        prets.save(p);
        tracer(ActionAudit.CREATION, interne ? "Prêt interne demandé par l'agent " : "Prêt à la banque déclaré par l'agent ",
                a, p);
        if (interne) {
            prevenir(a, p);
        }
        return p;
    }

    /** L'agent retire sa demande tant que personne n'y a répondu. */
    @Transactional
    public void retirerDemande(Long agentId, Long pretId) {
        Agent a = sonDossier(agentId);
        Pret p = duDossier(a.getId(), pretId);
        if (!p.enAttente() || p.getVisePar() != null) {
            throw new ErreurMetier("DEJA_TRANCHEE", "La DRH ou la direction générale a déjà répondu à cette demande.");
        }
        prets.delete(p);
        tracer(ActionAudit.ANNULATION, "Demande de prêt interne retirée par l'agent ", a, p);
    }

    public boolean peutDemander(Long agentId) {
        return DossierService.estLuiMeme(dossiers.visible(agentId), DossierService.connecte());
    }

    // Décision ------------------------------------------------------------------------------------

    /** Ce que l'utilisateur connecté peut faire de la demande ; le DGA voit une demande réservée sans pouvoir décider. */
    public record Actions(boolean decider, boolean reserver, boolean leverReserve, DecisionPapierService.SignatairePapier papier) {
    }

    /** Ce que l'agent connecté peut faire sur ce prêt : l'interface n'affiche que ces boutons. */
    @Transactional(readOnly = true)
    public Actions actions(Pret p) {
        Agent a = agents.getReferenceById(p.getAgentId());
        UtilisateurConnecte moi = DossierService.connecte();
        Long demandeur = a.getUtilisateurId();
        boolean finale = p.getEtat() == EtatPret.VISE;
        return new Actions(peutDecider(a, p),
                finale && directionGenerale.peutReserver(moi, PermissionsRh.PRET_DECIDER, demandeur, p.getReservePar()),
                finale && directionGenerale.peutLeverReserve(moi, demandeur, p.getReservePar()), signataire(p, a).orElse(null));
    }

    /** Demandes de l'étape de l'utilisateur connecté ; jamais la sienne. */
    @Transactional(readOnly = true)
    public List<Pret> aDecider() {
        return prets.findByEtatInOrderById(EN_ATTENTE).stream()
                .filter(p -> {
                    Agent a = agents.getReferenceById(p.getAgentId());
                    return concerne(a, p) || signataire(p, a).isPresent();
                }).toList();
    }

    /**
     * Celui dont l'agent connecté (la DRH) peut enregistrer la décision signée sur papier : le ministre pour un prêt du DG,
     * l'intérimaire extérieur du DG pour les autres.
     */
    private Optional<DecisionPapierService.SignatairePapier> signataire(Pret p, Agent a) {
        if (p.getEtat() != EtatPret.VISE || !peut(PermissionsRh.PRET_VISER, a)) {
            return Optional.empty();
        }
        return ministreDecide(a) ? papiers.ministre(a.getUtilisateurId(), p.getCreeLe())
                : papiers.interimaire(PermissionsRh.PRET_DECIDER, a.getUtilisateurId(), p.getCreeLe());
    }

    /** Prêt interne du DG : seul le ministre peut le refuser (Orelus, 30 déc. 2026). */
    private boolean ministreDecide(Agent a) {
        return directionGenerale.sansDecideur(PermissionsRh.PRET_DECIDER, a.getUtilisateurId());
    }

    /** Le dossier est celui du DG, dont les prêts internes reviennent au ministre. */
    @Transactional(readOnly = true)
    public boolean ministreDecide(Long agentId) {
        return ministreDecide(dossiers.visible(agentId));
    }

    /** Enregistre la décision que l'intérimaire extérieur du DG ou le ministre a signée sur papier (Orelus, 29 et 30 déc. 2026). */
    @Transactional
    public void enregistrerDecisionPapier(Long pretId, boolean accorder, String motifRefus, DecisionPapierService.Document document) {
        Pret p = demande(pretId);
        Agent a = agents.getReferenceById(p.getAgentId());
        if (signataire(p, a).isEmpty()) {
            throw DecisionPapierService.impossible();
        }
        String refus = accorder ? null : motif(motifRefus, "Indiquez le motif du refus, en 500 caractères au plus.");
        LocalDate depuis = papiers.jour(p.getCreeLe());
        boolean ministre = ministreDecide(a);
        if (ministre) {
            papiers.enregistrerMinistre(Module.RH, DecisionPapier.Objet.PRET, pretId, depuis, document);
        } else {
            papiers.enregistrer(Module.RH, DecisionPapier.Objet.PRET, pretId, depuis, document);
        }
        trancher(a, p, accorder, refus, (ministre ? Titre.MINISTRE : Titre.INTERIM).name());
    }

    /** Le document signé, pour qui répond aux demandes et pour l'agent concerné. */
    @Transactional(readOnly = true)
    public DecisionPapierService.Fichier decisionPapier(Long pretId) {
        Pret p = prets.findById(pretId).orElseThrow(() -> ErreurMetier.introuvable("Demande introuvable."));
        if (!DossierService.estLuiMeme(agents.getReferenceById(p.getAgentId()), DossierService.connecte())) {
            demande(pretId);
        }
        return papiers.ouvrir(DecisionPapier.Objet.PRET, pretId, p.getDecideA());
    }

    private boolean concerne(Agent a, Pret p) {
        return !DossierService.estLuiMeme(a, DossierService.connecte()) && peut(permission(p), a)
                && !ministreDecide(a);
    }

    private boolean peutDecider(Agent a, Pret p) {
        return concerne(a, p) && (p.getEtat() == EtatPret.DEMANDE
                || directionGenerale.peutDecider(DossierService.connecte(), PermissionsRh.PRET_DECIDER, a.getUtilisateurId(), p.getReservePar()));
    }

    /** Le DG se réserve la demande, ou la rend à la file commune. */
    @Transactional
    public void reserver(Long pretId, boolean reserver) {
        Pret p = demande(pretId);
        if (!p.enAttente()) {
            throw new ErreurMetier("DEJA_TRANCHEE", "Cette demande de prêt a déjà reçu une décision.");
        }
        Actions actions = actions(p);
        if (!(reserver ? actions.reserver() : actions.leverReserve())) {
            throw ErreurMetier.interdit("Seul le DG se réserve une demande ou la rend, jamais la sienne.");
        }
        p.reserver(reserver ? DossierService.connecte().id() : null, horloge.instant());
        prets.flush();
        tracer(ActionAudit.MODIFICATION, reserver ? "Prêt interne réservé au DG : dossier "
                : "Prêt interne rendu à la file commune : dossier ", agents.getReferenceById(p.getAgentId()), p);
    }

    /** Décisions du DGA sur lesquelles le DG connecté peut revenir. */
    @Transactional(readOnly = true)
    public List<Pret> revisables() {
        return prets.findTop50ByDecideAOrderByDecideLeDesc(Titre.DGA.name()).stream().filter(this::revisable).toList();
    }

    private boolean revisable(Pret p) {
        Agent a = agents.getReferenceById(p.getAgentId());
        return p.getType() == TypePret.INTERNE && p.getRembourseLe() == null && Titre.DGA.name().equals(p.getDecideA())
                && directionGenerale.peutReviser(DossierService.connecte(), a.getUtilisateurId(), Titre.DGA);
    }

    /** Le DG inverse la décision du DGA, avec un motif écrit. */
    @Transactional
    public void reviser(Long pretId, String motif) {
        Pret p = demande(pretId);
        if (!revisable(p)) {
            throw ErreurMetier.interdit("Seul le DG revient sur une décision du DGA, pour un prêt en cours.");
        }
        String m = motif(motif, "Indiquez le motif, en 500 caractères au plus.");
        Agent a = agents.getReferenceById(p.getAgentId());
        p.reviser(DossierService.connecte().id(), horloge.instant(), m);
        if (p.getEtat() == EtatPret.ACCORDE) {
            p.setDatePret(LocalDate.now(horloge));
            verifierRetenue(a, p);
        }
        conclure(a, p, "Décision du DGA revue par le DG, prêt interne ");
    }

    /** La demande de prêt, pour qui peut la viser ou la décider ; introuvable pour les autres. */
    private Pret demande(Long pretId) {
        Pret p = prets.findById(pretId).orElseThrow(() -> ErreurMetier.introuvable("Demande introuvable."));
        Agent a = agents.getReferenceById(p.getAgentId());
        if (!peut(PermissionsRh.PRET_VISER, a) && !peut(PermissionsRh.PRET_DECIDER, a)) {
            throw ErreurMetier.introuvable("Demande introuvable.");
        }
        return p;
    }

    /** Vérifie qu'un motif est saisi (500 caractères au plus). */
    private static String motif(String saisi, String message) {
        String m = Textes.nettoyer(saisi);
        if (m == null || m.length() > 500) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", message);
        }
        return m;
    }

    private static String permission(Pret p) {
        return p.getEtat() == EtatPret.DEMANDE ? PermissionsRh.PRET_VISER : PermissionsRh.PRET_DECIDER;
    }

    private boolean peut(String permission, Agent a) {
        return cloisonnement.perimetre(permission).couvre(a.getDirectionId());
    }

    /**
     * Réponse de l'étape en cours. Le refus de la DRH arrête la demande ; l'accord du DG l'accorde à la date du jour,
     * et la première retenue tombe un mois plus tard.
     */
    @Transactional
    public void decider(Long pretId, boolean accorder, String motifRefus) {
        Pret p = demande(pretId);
        Agent a = agents.getReferenceById(p.getAgentId());
        if (!p.enAttente()) {
            throw new ErreurMetier("DEJA_TRANCHEE", "Cette demande de prêt a déjà reçu une décision.");
        }
        if (!peutDecider(a, p)) {
            throw ErreurMetier.interdit(p.getReservePar() != null ? "Le DG s'est réservé cette demande."
                    : "La DRH répond d'abord, puis le DG ; jamais le demandeur lui-même, ni un subalterne du DG pour sa demande.");
        }
        String refus = accorder ? null : motif(motifRefus, "Indiquez le motif du refus, en 500 caractères au plus.");
        UtilisateurConnecte moi = DossierService.connecte();
        boolean etapeDrh = p.getEtat() == EtatPret.DEMANDE;
        if (accorder && etapeDrh) {
            p.viser(moi.id(), horloge.instant());
            prets.flush();
            tracer(ActionAudit.MODIFICATION, "Prêt interne accordé par la DRH : dossier ", a, p);
            prevenir(a, p);
            return;
        }
        String titre = etapeDrh ? null : directionGenerale.titre(moi, PermissionsRh.PRET_DECIDER).orElseThrow().name();
        trancher(a, p, accorder, refus, titre);
    }

    /** Applique la décision ; {@code titre} vide : refus de la DRH. */
    private void trancher(Agent a, Pret p, boolean accorder, String refus, String titre) {
        p.decider(DossierService.connecte().id(), horloge.instant(), refus, titre);
        if (accorder) {
            p.setDatePret(LocalDate.now(horloge));
            verifierRetenue(a, p);
        }
        conclure(a, p, (titre == null ? "Décision de la DRH" : Titre.decisionPrise(titre)) + ", prêt interne ");
    }

    /** Trace la décision, l'annonce à l'agent et à l'autre décideur. */
    private void conclure(Agent a, Pret p, String resume) {
        prets.flush();
        boolean accorde = p.getEtat() == EtatPret.ACCORDE;
        String mot = accorde ? "accordé" : "refusé";
        tracer(ActionAudit.MODIFICATION, resume + mot + " : dossier ", a, p);
        if (a.getUtilisateurId() != null) {
            notifications.notifier(a.getUtilisateurId(), Module.RH, accorde ? "PRET_ACCORDE" : "PRET_REFUSE",
                    "Prêt interne " + mot,
                    accorde ? "La mensualité sera retenue sur votre salaire." : "Motif du refus : " + p.getMotifRefus(),
                    "/rh/mon-dossier");
        }
        if (p.getDecideA() != null) {
            notifications.notifierTous(directionGenerale.autresDecideurs(PermissionsRh.PRET_DECIDER, a.getUtilisateurId(), p.getDecidePar()),
                    Module.RH, "PRET_DECIDE", "Prêt interne " + mot + " : " + a.getNomComplet(),
                    Titre.decisionPrise(p.getDecideA()) + ".", "/rh/demandes-pret");
        }
    }

    /** Notifie ceux qui répondent à l'étape en cours. */
    private void prevenir(Agent a, Pret p) {
        if (p.getEtat() == EtatPret.VISE && ministreDecide(a)) {
            notifications.notifierTous(drh(a), Module.RH, "PRET_A_DECIDER", "Prêt interne demandé : " + a.getNomComplet(),
                    "Le ministre décide sur papier. Enregistrez sa décision avec sa lettre signée ou le procès-verbal du Conseil.", "/rh/demandes-pret");
            return;
        }
        List<Long> destinataires = p.getEtat() == EtatPret.VISE ? directionGenerale.decideurs(PermissionsRh.PRET_DECIDER, a.getUtilisateurId())
                : drh(a);
        notifications.notifierTous(destinataires, Module.RH, "PRET_A_DECIDER",
                "Prêt interne demandé : " + a.getNomComplet(),
                "Une demande de prêt interne attend votre décision.", "/rh/demandes-pret");
    }

    /** Ceux qui répondent pour la DRH, sauf l'agent lui-même. */
    private List<Long> drh(Agent a) {
        return titulaires.titulaires(PermissionsRh.PRET_VISER, a.getDirectionId(), LocalDate.now(horloge)).stream()
                .filter(u -> !u.equals(a.getUtilisateurId())).toList();
    }

    // Retenue sur le salaire ----------------------------------------------------------------------

    /** Salaire mensuel hors primes ; {@code net} est nul quand le salaire n'est pas renseigné. */
    public record Retenue(BigDecimal salaire, BigDecimal retenue, BigDecimal net) {
    }

    @Transactional(readOnly = true)
    public Retenue retenueDuMois(Long agentId) {
        BigDecimal salaire = dossiers.visible(agentId).getSalaireMensuel();
        BigDecimal retenue = ReglesPret.retenues(LocalDate.now(horloge), prets.findByAgentIdOrderByIdDesc(agentId));
        return new Retenue(salaire, retenue, salaire == null ? null : salaire.subtract(retenue));
    }

    /** Les retenues ne dépassent jamais le salaire ; sans salaire au dossier, rien à comparer. */
    private void verifierRetenue(Agent a, Pret p) {
        LocalDate jour = LocalDate.now(horloge);
        BigDecimal celleCi = ReglesPret.retenue(jour, p);
        if (a.getSalaireMensuel() == null || celleCi.signum() == 0) {
            return;
        }
        BigDecimal autres = ReglesPret.retenues(jour, prets.findByAgentIdOrderByIdDesc(a.getId()).stream()
                .filter(x -> !x.getId().equals(p.getId())).toList());
        if (autres.add(celleCi).compareTo(a.getSalaireMensuel()) > 0) {
            throw new ErreurMetier("RETENUE_TROP_ELEVEE", "Les mensualités des prêts internes dépassent le salaire mensuel.");
        }
    }

    /** Le dossier de l'agent connecté : personne ne demande un prêt pour un autre. */
    private Agent sonDossier(Long agentId) {
        Agent a = dossiers.visible(agentId);
        if (!DossierService.estLuiMeme(a, DossierService.connecte())) {
            throw ErreurMetier.interdit("Seul l'agent demande un prêt depuis son dossier.");
        }
        return a;
    }

    Pret duDossier(Long agentId, Long pretId) {
        return prets.findById(pretId).filter(x -> x.getAgentId().equals(agentId))
                .orElseThrow(() -> ErreurMetier.introuvable("Prêt introuvable."));
    }

    /** {@code actuel} : le prêt modifié ; sa banque reste acceptée même si elle n'est plus dans la liste. */
    void valider(Saisie s, Pret actuel) {
        if (actuel != null && actuel.getEtat() != EtatPret.ACCORDE) {
            throw new ErreurMetier("PRET_NON_ACCORDE", "Une demande de prêt ne se modifie pas : l'agent la retire et la refait.");
        }
        if (s.type() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Précisez s'il s'agit d'un prêt à la banque ou d'un prêt interne.");
        }
        if (s.type() == TypePret.BANQUE) {
            String banque = Textes.nettoyer(s.banqueCode());
            if (banque == null) {
                throw new ErreurMetier("BANQUE_OBLIGATOIRE", "Choisissez la banque du prêt.");
            }
            boolean inchangee = actuel != null && Objects.equals(actuel.getBanqueCode(), banque);
            if (!inchangee && !banques.findById(banque).map(Banque::isActif).orElse(false)) {
                throw new ErreurMetier("BANQUE_INCONNUE", "Banque inconnue.");
            }
        }
        if (s.montant() == null || DossierService.montant(s.montant()).signum() <= 0
                || s.montant().compareTo(DossierService.MONTANT_MAX) > 0) {
            throw new ErreurMetier("MONTANT_INVALIDE", "Montant du prêt : un montant positif, en gourdes.");
        }
        if (s.mensualite() != null && (DossierService.montant(s.mensualite()).signum() <= 0
                || s.mensualite().compareTo(s.type() == TypePret.INTERNE ? s.montant() : DossierService.MONTANT_MAX) > 0)) {
            throw new ErreurMetier("MENSUALITE_INVALIDE",
                    "La mensualité est positive ; pour un prêt interne, elle ne dépasse pas le montant du prêt.");
        }
        if ((s.soldeReleve() == null) != (s.soldeAu() == null)) {
            throw new ErreurMetier("SOLDE_INCOMPLET", "Indiquez le solde relevé et la date de ce relevé.");
        }
        if (s.soldeReleve() != null && (s.soldeReleve().signum() < 0
                || s.soldeReleve().compareTo(DossierService.MONTANT_MAX) > 0)) {
            throw new ErreurMetier("MONTANT_INVALIDE", "Solde relevé : un montant positif ou nul, en gourdes.");
        }
        LocalDate jour = LocalDate.now(horloge);
        if (s.soldeAu() != null && (s.soldeAu().isAfter(jour)
                || s.datePret() != null && s.soldeAu().isBefore(s.datePret()))) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Le relevé se situe entre la date du prêt et aujourd'hui.");
        }
        if (s.dateFin() != null && s.datePret() != null && s.dateFin().isBefore(s.datePret())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La fin prévue suit la date du prêt.");
        }
        if (s.datePret() != null && s.datePret().isAfter(jour) || s.rembourseLe() != null && s.rembourseLe().isAfter(jour)) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Les dates du prêt ne peuvent pas être dans le futur.");
        }
        if (s.datePret() != null && s.rembourseLe() != null && s.rembourseLe().isBefore(s.datePret())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Le remboursement suit la date du prêt.");
        }
    }

    private static boolean memeMontant(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && DossierService.montant(a).compareTo(b) == 0;
    }

    /** Reporte la saisie sur le prêt ; la banque n'est gardée que pour un prêt bancaire. */
    private static void appliquer(Pret p, Saisie s) {
        p.setType(s.type());
        p.setBanqueCode(s.type() == TypePret.BANQUE ? s.banqueCode().trim() : null);
        p.setMontant(DossierService.montant(s.montant()));
        p.setDatePret(s.datePret());
        p.setMensualite(DossierService.montant(s.mensualite()));
        p.setDateFin(s.dateFin());
        p.setSoldeReleve(DossierService.montant(s.soldeReleve()));
        p.setSoldeAu(s.soldeAu());
        p.setRembourseLe(s.rembourseLe());
    }

    public static Saisie saisieDe(Pret p) {
        return new Saisie(p.getType(), p.getBanqueCode(), p.getMontant(), p.getDatePret(),
                p.getMensualite(), p.getDateFin(), p.getSoldeReleve(), p.getSoldeAu(), p.getRembourseLe());
    }

    private void tracer(ActionAudit action, String resume, Agent a, Pret p) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("pret", p.getId()).apres(Map.of("agent_id", a.getId())).construire());
    }
}
