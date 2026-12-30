package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeCongeDepot;
import ht.arca.plateforme.rh.depot.EtapeCircuitCongeDepot;
import ht.arca.plateforme.rh.depot.PeriodeServiceDepot;
import ht.arca.plateforme.rh.depot.PieceJointeDepot;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.depot.TypeCongeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.Avis;
import ht.arca.plateforme.rh.domaine.CategoriePiece;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.DemandeConge;
import ht.arca.plateforme.rh.domaine.EtapeCircuitConge;
import ht.arca.plateforme.rh.domaine.NatureEtapeCircuit;
import ht.arca.plateforme.rh.domaine.NatureHistorique;
import ht.arca.plateforme.rh.domaine.PeriodeService;
import ht.arca.plateforme.rh.domaine.PieceJointe;
import ht.arca.plateforme.rh.domaine.PorteeEtape;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutConge;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeConge;
import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.rh.domaine.HistoriqueConge;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.HierarchieService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demandes de congé (RH-02, processus 4.7, RG-18, D-41).
 *
 * <p>L'agent remplit sa demande ; pour un employé sans compte, son chef de service ou la RH la
 * saisit « pour son compte », formulaire papier signé joint. La demande suit ensuite les étapes
 * paramétrées du circuit ({@code rh.etape_circuit_conge}), dans l'ordre :
 * <ul>
 *   <li>AVIS (chef de service, puis directeur ; l'étape du DGA existe mais est inactive depuis V6_12) : favorable ou défavorable, avec motif ; le circuit
 *       continue et la DRH comme la DG voient chaque avis ;</li>
 *   <li>CONTROLE (DRH) : contrôle du solde et approbation, ou refus ; une demande qui dépasse le solde
 *       n'est approuvée qu'avec une dérogation motivée (RG-18) ;</li>
 *   <li>DECISION (DG) : congé accordé ou refusé, motif du refus obligatoire.</li>
 * </ul>
 * Une étape d'avis est passée, et l'historique le dit, quand elle ne s'applique pas (agent rattaché
 * directement à une direction : pas de chef de service), quand le demandeur en est lui-même le
 * titulaire, ou quand personne n'en est titulaire. Le contrôle n'est passé que pour la demande du DRH
 * (la DG décide alors directement) ; la décision ne se passe jamais ; nul ne traite sa propre demande.
 */
@Service
public class CongeService {

    private static final int RESULTATS_MAX = 200;

    private final DemandeCongeDepot demandes;
    private final TypeCongeDepot types;
    private final EtapeCircuitCongeDepot circuit;
    private final AgentDepot agents;
    private final PieceJointeDepot pieces;
    private final PieceService pieceService;
    private final TitulairesRequetes titulaires;
    private final DirectionDepot directions;
    private final OrganigrammeService organigramme;
    private final CalendrierConges calendrier;
    private final SoldeService soldes;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;
    private final PeriodeServiceDepot periodes;
    private final UtilisateurDepot utilisateurs;
    private final DecisionDirectionGenerale fileDg;
    private final AttributionRoleDepot attributions;
    private final InterimService interims;
    private final HierarchieService hierarchie;
    private final DecisionPapierService papiers;
    private static final String ROLE_DIRECTEUR = "DIRECTEUR";

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter JOUR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm")
            .withZone(ZoneId.of("America/Port-au-Prince"));

    public CongeService(DemandeCongeDepot demandes, TypeCongeDepot types, EtapeCircuitCongeDepot circuit,
                        AgentDepot agents, PieceJointeDepot pieces, PieceService pieceService,
                        TitulairesRequetes titulaires,
                        DirectionDepot directions, OrganigrammeService organigramme, CalendrierConges calendrier,
                        SoldeService soldes, CloisonnementService cloisonnement, DroitsService droits,
                        NotificationService notifications, JournalAudit audit, Clock horloge,
                        PeriodeServiceDepot periodes, UtilisateurDepot utilisateurs, DecisionDirectionGenerale fileDg,
                        AttributionRoleDepot attributions, InterimService interims, HierarchieService hierarchie,
                        DecisionPapierService papiers) {
        this.papiers = papiers;
        this.hierarchie = hierarchie;
        this.interims = interims;
        this.fileDg = fileDg;
        this.attributions = attributions;
        this.periodes = periodes;
        this.utilisateurs = utilisateurs;
        this.demandes = demandes;
        this.types = types;
        this.circuit = circuit;
        this.agents = agents;
        this.pieces = pieces;
        this.pieceService = pieceService;
        this.titulaires = titulaires;
        this.directions = directions;
        this.organigramme = organigramme;
        this.calendrier = calendrier;
        this.soldes = soldes;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** Une demande ; {@code agentId} vide = l'agent connecté ; {@code remplacantId} : proposé par un responsable. */
    public record Saisie(Long agentId, Long typeId, LocalDate dateDebut, LocalDate dateFin, String motif,
                         Long pieceJointeId, Long remplacantId) {
    }

    /**
     * Ce que l'agent connecté peut faire (pour l'interface ; le serveur revérifie). {@code papier} : l'intérimaire extérieur du
     * DG dont il peut enregistrer la décision signée sur papier, ou vide.
     */
    public record Actions(NatureEtapeCircuit traiter, boolean annuler, boolean modifier, boolean corriger,
                          boolean reserver, boolean leverReserve, boolean reviser, boolean retablir,
                          DecisionPapierService.SignatairePapier papier) {
    }

    /** Simulation avant envoi : jours ouvrables, date de reprise, exercice et solde. */
    public record Simulation(int joursOuvrables, LocalDate dateReprise, int exercice, String libelleExercice,
                             SoldeService.Solde solde, CalendrierConges.Chevauchement chevauchement) {
    }

    public enum Vue { MES_DEMANDES, A_TRAITER, TOUTES }

    // Soumission --------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Simulation simuler(Saisie s) {
        return simuler(s, null);
    }

    /** Simulation ; {@code demandeId} = demande en cours de modification, dont les jours ne comptent pas deux fois. */
    @Transactional(readOnly = true)
    public Simulation simuler(Saisie s, Long demandeId) {
        Agent a = agentDemandeur(s.agentId(), connecte());
        TypeConge t = type(s.typeId());
        verifierPeriode(s);
        int ex = calendrier.exercice(s.dateDebut());
        int jours = calendrier.joursOuvrables(s.dateDebut(), s.dateFin());
        int dejaCompte = 0;
        int partAncienne = 0;
        if (demandeId != null) {
            DemandeConge d = consulter(demandeId);
            if (d.getAgentId().equals(a.getId()) && d.getType().getId().equals(t.getId()) && d.getExercice() == ex
                    && d.getStatut() == StatutConge.EN_COURS) {
                dejaCompte = d.getJoursOuvrables();
            }
            if (d.getAgentId().equals(a.getId()) && d.getStatut() == StatutConge.EN_COURS) {
                partAncienne = partAncienne(d, t, ex);
            }
        }
        verifierDateDebut(s);
        verifierDroit(a, t, ex, jours, dejaCompte);
        verifierOuverture(a, t, s, ex, dejaCompte);
        return new Simulation(jours, calendrier.dateReprise(s.dateFin()),
                ex, calendrier.libelleExercice(ex), t.typeSolde() != null ? soldes.calculer(a, t.typeSolde(), ex) : null,
                repartition(ex, jours, calendrier.chevauchement(s.dateDebut(), s.dateFin()),
                        joursExerciceSuivant(a, t, s.dateDebut(), s.dateFin(), partAncienne)));
    }

    /**
     * Dépose une demande de congé, pour soi ou pour le compte d'un agent, après contrôle de la période, des jours
     * ouvrables et des chevauchements.
     */
    @Transactional
    public DemandeConge soumettre(Saisie s) {
        UtilisateurConnecte moi = connecte();
        Agent a = agentDemandeur(s.agentId(), moi);
        boolean pourLeCompte = !DossierService.estLuiMeme(a, moi);
        if (a.getStatut() != StatutAgent.ACTIF) {
            throw new ErreurMetier("AGENT_INACTIF", "L'agent n'est plus en activité.");
        }
        TypeConge t = type(s.typeId());
        verifierPeriode(s);
        int jours = calendrier.joursOuvrables(s.dateDebut(), s.dateFin());
        if (jours == 0) {
            throw new ErreurMetier("AUCUN_JOUR_OUVRABLE", "La période ne compte aucun jour ouvrable.");
        }
        if (demandes.chevauchement(a.getId(), s.dateDebut(), s.dateFin())) {
            throw new ErreurMetier("CHEVAUCHEMENT", "Une autre demande en cours ou un congé accordé couvre déjà une partie de cette période.");
        }
        int exercice = calendrier.exercice(s.dateDebut());
        verifierDateDebut(s);
        verifierDroit(a, t, exercice, jours, 0);
        verifierOuverture(a, t, s, exercice, 0);
        if (pourLeCompte && s.pieceJointeId() == null) {
            throw new ErreurMetier("FORMULAIRE_OBLIGATOIRE",
                    "Joignez le formulaire de demande signé par l'agent.");
        }
        if (s.pieceJointeId() != null && pieces.findById(s.pieceJointeId())
                .filter(p -> p.getAgentId().equals(a.getId()) && !p.isRetiree()).isEmpty()) {
            throw new ErreurMetier("PIECE_INCONNUE", "La pièce jointe doit appartenir au dossier de l'agent.");
        }
        DemandeConge d = new DemandeConge(a.getId(), a.getDirectionId(), t, exercice, s.dateDebut(), s.dateFin(),
                calendrier.dateReprise(s.dateFin()), jours, moi.id(), pourLeCompte, horloge.instant());
        d.setJoursExerciceSuivant(joursExerciceSuivant(a, t, s.dateDebut(), s.dateFin(), 0));
        d.setMotif(Textes.nettoyer(s.motif()));
        d.setPieceJointeId(s.pieceJointeId());
        signer(d.tracer(null, NatureHistorique.SOUMISSION, null, moi.id(), horloge.instant(),
                pourLeCompte ? "Saisie pour le compte de l'agent (formulaire papier signé)" : null), d, moi);
        demandes.save(d);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION,
                        "Demande de congé n° " + d.getId() + " (" + t.getLibelle() + ", " + jours + " jour(s))"
                                + (pourLeCompte ? " saisie pour le compte de l'agent " + a.getMatricule() : ""))
                .entite("demande_conge", d.getId())
                .apres(Map.of("agent_id", a.getId(), "type", t.getCode(), "debut", s.dateDebut().toString(),
                        "fin", s.dateFin().toString(), "jours", jours))
                .construire());
        if (s.remplacantId() != null) {
            interims.enregistrerProposition(d, a, s.remplacantId());
        }
        if (hierarchie.estLeDg(a.getUtilisateurId())) {
            enregistrerCongeDuDg(d, a);
        } else {
            avancer(d, a, Integer.MIN_VALUE);
        }
        if (pourLeCompte && a.getUtilisateurId() != null) {
            notifications.notifierTous(List.of(a.getUtilisateurId()), Module.RH, "CONGE_SAISI_POUR_VOUS",
                    "Demande de congé n° " + d.getId() + " saisie pour vous",
                    "La RH a saisi pour vous une demande de " + t.getLibelle().toLowerCase() + " du " + JOUR.format(s.dateDebut())
                            + " au " + JOUR.format(s.dateFin()) + " (" + jours + " jour(s) ouvrable(s)), d'après votre formulaire signé.",
                    lien(d));
        }
        return charge(d);
    }

    // Traitement --------------------------------------------------------------------------------

    /**
     * Avis, contrôle ou décision de l'étape en attente, selon sa nature.
     *
     * @param derogation motif de la dérogation au solde (contrôle DRH seulement, RG-18)
     */
    @Transactional
    public DemandeConge traiter(Long id, Avis avis, String commentaire, String derogation) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        if (d.getStatut() != StatutConge.EN_COURS) {
            exigerVisible(d, moi);
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "Cette demande n'attend plus aucun avis.");
        }
        EtapeCircuitConge e = etapeCourante(d);
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        if (!peutAgir(d, a, e, moi)) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit(DossierService.estLuiMeme(a, moi)
                    ? "Vous ne pouvez pas traiter votre propre demande."
                    : hierarchie.estSuperieurDe(a.getUtilisateurId(), moi.id())
                    ? "Un subalterne ne décide pas de la demande de son supérieur."
                    : "Cette demande attend : " + e.getLibelle() + ".");
        }
        if (avis == null) {
            throw new ErreurMetier("AVIS_OBLIGATOIRE", "Indiquez votre avis : favorable ou défavorable.");
        }
        String c = commentaire(avis, commentaire);
        switch (e.getNature()) {
            case AVIS -> {
                signer(d.tracer(e.getCode(), NatureHistorique.AVIS, avis, moi.id(), horloge.instant(), c), d, moi);
                tracer(d, e.getLibelle() + " : " + avis.name().toLowerCase());
                avancer(d, a, e.getOrdre());
                prevenirDemandeur(d, a, e, avis, c, moi.id());
            }
            case CONTROLE -> {
                if (avis == Avis.DEFAVORABLE) {
                    signer(d.tracer(e.getCode(), NatureHistorique.CONTROLE, avis, moi.id(), horloge.instant(), c), d, moi);
                    cloreEtPrevenir(d, a, StatutConge.REFUSEE, "refusée par la DRH. Motif : " + c);
                } else {
                    String der = Textes.nettoyer(derogation);
                    verifierSolde(d, a, der);
                    signer(d.tracer(e.getCode(), NatureHistorique.CONTROLE, avis, moi.id(), horloge.instant(),
                            d.getDerogation() == null ? c : join(c, "Dérogation au solde : " + d.getDerogation())), d, moi);
                    tracer(d, e.getLibelle() + " : approuvée" + (d.getDerogation() == null ? "" : " avec dérogation au solde"));
                    avancer(d, a, e.getOrdre());
                    prevenirDemandeur(d, a, e, avis, c, moi.id());
                }
            }
            case DECISION -> decider(d, a, e, avis, c, derogation, moi, null);
        }
        return charge(d);
    }

    /**
     * Enregistre la décision que l'intérimaire extérieur du DG a signée sur papier (Orelus, 29 déc. 2026), par qui contrôle les
     * congés de l'agent, jamais pour sa propre demande.
     */
    @Transactional
    public DemandeConge enregistrerDecisionPapier(Long id, Avis avis, String commentaire, String derogation,
                                                  DecisionPapierService.Document document) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        exigerVisible(d, moi);
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        if (!enAttenteDeDecision(d) || interimaire(d, a).isEmpty()) {
            throw DecisionPapierService.impossible();
        }
        String c = commentaire(avis, commentaire);
        DecisionPapier papier = papiers.enregistrer(Module.RH, DecisionPapier.Objet.CONGE, id, papiers.jour(d.getSoumiseLe()), document);
        decider(d, a, etapeCourante(d), avis, c, derogation, moi, papier);
        return charge(d);
    }

    /** Le document signé, pour qui voit la demande. */
    @Transactional(readOnly = true)
    public DecisionPapierService.Fichier decisionPapier(Long id) {
        return papiers.ouvrir(DecisionPapier.Objet.CONGE, id, consulter(id).getDecisionTitre());
    }

    /** L'intérimaire dont l'agent connecté peut enregistrer la décision, quand la demande attend le DG. */
    private Optional<DecisionPapierService.SignatairePapier> interimaire(DemandeConge d, Agent a) {
        return cloisonnement.perimetre(PermissionsRh.CONGE_CONTROLER).couvre(d.getDirectionId())
                ? papiers.interimaire(PermissionsRh.CONGE_DECIDER, a.getUtilisateurId(), d.getSoumiseLe()) : Optional.empty();
    }

    private static String commentaire(Avis avis, String saisi) {
        String c = Textes.nettoyer(saisi);
        if (avis == Avis.DEFAVORABLE && c == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Le motif est obligatoire pour un avis défavorable ou un refus.");
        }
        return c;
    }

    /** Applique la décision du DG, ou celle de son intérimaire quand {@code papier} est donné. */
    private void decider(DemandeConge d, Agent a, EtapeCircuitConge e, Avis avis, String c, String derogation,
                         UtilisateurConnecte moi, DecisionPapier papier) {
        if (papier != null) {
            d.setDecisionTitre(DecisionDirectionGenerale.Titre.INTERIM.name());
        } else {
            fileDg.titre(moi, PermissionsRh.CONGE_DECIDER).ifPresent(t -> d.setDecisionTitre(t.name()));
        }
        if (avis == Avis.FAVORABLE && etapesPour(d, a).stream().noneMatch(x -> x.getNature() == NatureEtapeCircuit.CONTROLE)) {
            // Sans contrôle de la DRH (demande d'un directeur), le solde se vérifie en accordant.
            verifierSolde(d, a, Textes.nettoyer(derogation));
        }
        HistoriqueConge ligne = d.tracer(e.getCode(), NatureHistorique.DECISION, avis, moi.id(), horloge.instant(),
                d.getDerogation() == null ? c : join(c, "Dérogation au solde : " + d.getDerogation()));
        if (papier != null) {
            ligne.signerSurPapier(papier.getSignataire());
        } else {
            signer(ligne, d, moi);
        }
        if (avis == Avis.FAVORABLE && !derniereEtape(d, a, e)) {
            // Circuit où la décision précède encore une étape (paramétrage) : la demande continue.
            tracer(d, e.getLibelle() + " : favorable, transmise à la DRH");
            avancer(d, a, e.getOrdre());
            prevenirDemandeur(d, a, e, avis, c, moi.id());
        } else if (avis == Avis.FAVORABLE) {
            cloreEtPrevenir(d, a, StatutConge.ACCORDEE, "accordée.");
            prevenirAutresDecideurs(d, a, moi);
        } else {
            cloreEtPrevenir(d, a, StatutConge.REFUSEE, "refusée. Motif : " + c);
            prevenirAutresDecideurs(d, a, moi);
        }
    }

    /**
     * Modification par le demandeur (l'agent, ou qui a saisi pour lui) tant qu'aucun supérieur n'a
     * réagi (Orelus, 16 déc. 2026). L'étape en attente ne change pas : elle dépend de l'agent, pas de
     * la période. Ses titulaires sont prévenus de la modification.
     */
    @Transactional
    public DemandeConge modifier(Long id, Saisie s) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        exigerModifiable(d, a, moi, "modifiée");
        verifierDateDebut(s);
        String[] avantApres = appliquer(d, a, s, true, true);
        if (DossierService.estLuiMeme(a, moi) && !Objects.equals(s.remplacantId(), d.getRemplacantProposeId())) {
            interims.enregistrerProposition(d, a, s.remplacantId());
        }
        String apres = avantApres[1];
        d.tracer(null, NatureHistorique.MODIFICATION, null, moi.id(), horloge.instant(),
                "Avant : " + avantApres[0] + ". Après : " + apres + ".");
        etapeEnAttente(d).ifPresent(e -> notifications.notifierTous(
                titulairesDe(e, d).stream().filter(i -> !i.equals(a.getUtilisateurId())).toList(), Module.RH, "CONGE_MODIFIE",
                "Demande de congé n° " + d.getId() + " modifiée",
                a.getNomComplet() + " a modifié sa demande avant votre avis. " + apres + ".", lien(d)));
        return charge(d);
    }

    /**
     * Correction par la DRH d'une erreur du demandeur (Orelus, 16 déc. 2026) : type, période ou motif,
     * sur une demande en cours ou un congé accordé, avec la raison obligatoire. Le circuit reste où il
     * en est ; le demandeur (et qui a saisi pour lui) et l'étape en attente sont prévenus.
     */
    @Transactional
    public DemandeConge corriger(Long id, Saisie s, String raison) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        if (!peutCorriger(d, a, moi)) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit(DossierService.estLuiMeme(a, moi)
                    ? "La DRH ne corrige pas sa propre demande : utilisez Modifier tant qu'aucun avis n'est rendu."
                    : demandeDeDirecteur(d, a)
                            ? "La demande d'un directeur relève de la Direction générale : la DRH ne la corrige pas."
                    : d.getStatut() == StatutConge.ACCORDEE
                            ? "Un congé accordé est une décision de la Direction générale : la DRH ne le corrige plus."
                    : d.getStatut() == StatutConge.EN_COURS
                            ? "Seule la DRH corrige une demande de congé."
                            : "Une demande refusée ou annulée ne se corrige plus.");
        }
        String r = Textes.nettoyer(raison);
        if (r == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez l'erreur corrigée (raison de la correction).");
        }
        String[] avantApres = appliquer(d, a, s, s.motif() != null, false);
        String texte = "Correction par la DRH : " + r + ". Avant : " + avantApres[0] + ". Après : " + avantApres[1] + ".";
        d.tracer(null, NatureHistorique.MODIFICATION, null, moi.id(), horloge.instant(), texte);
        List<Long> dest = new ArrayList<>();
        if (a.getUtilisateurId() != null) {
            dest.add(a.getUtilisateurId());
        }
        if (!d.getSaisiePar().equals(a.getUtilisateurId())) {
            dest.add(d.getSaisiePar());
        }
        etapeEnAttente(d).ifPresent(e -> dest.addAll(titulairesDe(e, d)));
        notifications.notifierTous(dest.stream().distinct().filter(i -> !i.equals(moi.id())).toList(), Module.RH,
                "CONGE_CORRIGE", "Demande de congé n° " + d.getId() + " corrigée par la DRH", texte, lien(d));
        return charge(d);
    }

    /**
     * Vrai si la DRH peut corriger la demande : jamais la sienne, jamais celle d'un directeur, jamais après la
     * décision.
     */
    private boolean peutCorriger(DemandeConge d, Agent a, UtilisateurConnecte moi) {
        if (demandeDeDirecteur(d, a)) {
            // Pour un directeur, la DRH contrôle seulement les jours pris : elle ne change pas la demande
            // que le DG décide (Orelus, 23 déc. 2026).
            return false;
        }
        // Avant la décision seulement : un congé accordé est une décision de la Direction générale.
        return d.getStatut() == StatutConge.EN_COURS
                && !DossierService.estLuiMeme(a, moi)
                && cloisonnement.perimetre(PermissionsRh.CONGE_CONTROLER).couvre(d.getDirectionId());
    }

    /** Applique type, période, motif et pièce ; rend la période avant et après. Journalise. */
    private String[] appliquer(DemandeConge d, Agent a, Saisie s, boolean changerMotif, boolean controleOuverture) {
        TypeConge t = type(s.typeId());
        verifierPeriode(s);
        int jours = calendrier.joursOuvrables(s.dateDebut(), s.dateFin());
        if (jours == 0) {
            throw new ErreurMetier("AUCUN_JOUR_OUVRABLE", "La période ne compte aucun jour ouvrable.");
        }
        if (demandes.chevauchementHors(a.getId(), s.dateDebut(), s.dateFin(), d.getId())) {
            throw new ErreurMetier("CHEVAUCHEMENT", "Une autre demande en cours ou un congé accordé couvre déjà une partie de cette période.");
        }
        int exercice = calendrier.exercice(s.dateDebut());
        int dejaCompte = d.getType().getId().equals(t.getId()) && d.getExercice() == exercice ? d.getJoursOuvrables() : 0;
        verifierDroit(a, t, exercice, jours, dejaCompte);
        if (controleOuverture) {
            verifierOuverture(a, t, s, exercice, dejaCompte);
        }
        String avant = resumePeriode(d);
        int suivant = joursExerciceSuivant(a, t, s.dateDebut(), s.dateFin(), partAncienne(d, t, exercice));
        d.modifier(t, exercice, s.dateDebut(), s.dateFin(), calendrier.dateReprise(s.dateFin()), jours);
        d.setJoursExerciceSuivant(suivant);
        if (changerMotif) {
            d.setMotif(Textes.nettoyer(s.motif()));
        }
        if (s.pieceJointeId() != null) {
            if (pieces.findById(s.pieceJointeId()).filter(p -> p.getAgentId().equals(a.getId()) && !p.isRetiree()).isEmpty()) {
                throw new ErreurMetier("PIECE_INCONNUE", "La pièce jointe doit appartenir au dossier de l'agent.");
            }
            d.setPieceJointeId(s.pieceJointeId());
        }
        String apres = resumePeriode(d);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION, "Modification de la demande de congé n° " + d.getId())
                .entite("demande_conge", d.getId())
                .apres(Map.of("type", t.getCode(), "debut", s.dateDebut().toString(), "fin", s.dateFin().toString(), "jours", jours))
                .construire());
        return new String[] {avant, apres};
    }

    /**
     * Suppression par le demandeur tant qu'aucun supérieur n'a réagi : la demande quitte le circuit
     * (statut ANNULEE, l'historique des congés étant en ajout seul) et les titulaires de l'étape en
     * attente sont prévenus qu'ils n'ont plus rien à faire.
     */
    @Transactional
    public DemandeConge supprimer(Long id) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        exigerModifiable(d, a, moi, "supprimée");
        List<Long> aPrevenir = etapeEnAttente(d)
                .map(e -> titulairesDe(e, d).stream().filter(i -> !i.equals(a.getUtilisateurId())).toList())
                .orElse(List.of());
        String resume = resumePeriode(d);
        d.tracer(null, NatureHistorique.ANNULATION, null, moi.id(), horloge.instant(),
                "Supprimée par le demandeur avant tout avis.");
        d.clore(StatutConge.ANNULEE, horloge.instant());
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.ANNULATION, "Suppression de la demande de congé n° " + d.getId()
                        + " par le demandeur (aucun avis rendu) : " + resume)
                .entite("demande_conge", d.getId()).construire());
        notifications.notifierTous(aPrevenir, Module.RH, "CONGE_SUPPRIME", "Demande de congé n° " + d.getId() + " retirée",
                a.getNomComplet() + " a retiré sa demande (" + resume + ") avant votre avis : rien à faire.", lien(d));
        return charge(d);
    }

    /** Le demandeur seul, sur une demande en cours qu'aucun supérieur n'a encore examinée. */
    private void exigerModifiable(DemandeConge d, Agent a, UtilisateurConnecte moi, String verbe) {
        boolean demandeur = DossierService.estLuiMeme(a, moi) || d.getSaisiePar().equals(moi.id());
        if (!demandeur) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit("Seul le demandeur peut modifier ou supprimer sa demande.");
        }
        if (d.getStatut() != StatutConge.EN_COURS) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", "Cette demande est " + LIBELLES_STATUT.get(d.getStatut())
                    + " : elle ne peut plus être " + verbe + ".");
        }
        Optional<HistoriqueConge> r = d.premiereReaction();
        if (r.isPresent()) {
            throw new ErreurMetier("DEJA_EXAMINEE", reactionEnClair(r.get())
                    + " : votre demande ne peut plus être " + verbe + ". Pour la changer, adressez-vous à la DRH.");
        }
    }

    private boolean peutModifier(DemandeConge d, Agent a, UtilisateurConnecte moi) {
        return d.getStatut() == StatutConge.EN_COURS && d.premiereReaction().isEmpty()
                && (DossierService.estLuiMeme(a, moi) || d.getSaisiePar().equals(moi.id()));
    }

    private static final Map<StatutConge, String> LIBELLES_STATUT = Map.of(StatutConge.EN_COURS, "en cours",
            StatutConge.ACCORDEE, "accordée", StatutConge.REFUSEE, "refusée", StatutConge.ANNULEE, "annulée");

    /** « Marc Pierre (avis du chef de service) a donné un avis favorable le 16/12/2026 à 10h05 ». */
    private String reactionEnClair(HistoriqueConge h) {
        String qui = utilisateurs.findById(h.getAuteurId()).map(Utilisateur::getNomComplet).orElse("Un supérieur");
        String etape = h.getEtapeCode() == null ? "" : circuit.findAllByOrderByOrdreAsc().stream()
                .filter(e -> e.getCode().equals(h.getEtapeCode())).findFirst()
                .map(e -> " (" + e.getLibelle().toLowerCase() + ")").orElse("");
        String quoi = switch (h.getNature()) {
            case CONTROLE -> h.getAvis() == Avis.FAVORABLE ? "a approuvé la demande" : "a refusé la demande";
            case DECISION -> h.getAvis() == Avis.FAVORABLE ? "a accordé le congé" : "a refusé le congé";
            default -> "a donné un avis " + (h.getAvis() == Avis.FAVORABLE ? "favorable" : "défavorable");
        };
        return qui + etape + " " + quoi + " le " + JOUR_HEURE.format(h.getDate());
    }

    /**
     * Message clair au demandeur (et à qui a saisi pour lui) dès qu'un supérieur réagit : qui, quoi,
     * quand, le commentaire, la suite du circuit, et le fait que la demande n'est plus modifiable.
     */
    private void prevenirDemandeur(DemandeConge d, Agent a, EtapeCircuitConge e, Avis avis, String commentaire, Long auteur) {
        if (d.getStatut() != StatutConge.EN_COURS) {
            return; // la clôture a déjà prévenu le demandeur (accordée ou refusée)
        }
        List<Long> dest = new ArrayList<>();
        if (a.getUtilisateurId() != null) {
            dest.add(a.getUtilisateurId());
        }
        if (!d.getSaisiePar().equals(a.getUtilisateurId())) {
            dest.add(d.getSaisiePar());
        }
        dest.remove(auteur);
        HistoriqueConge h = d.getHistorique().get(d.getHistorique().size() - 1);
        for (HistoriqueConge x : d.getHistorique()) {
            if (e.getCode().equals(x.getEtapeCode()) && x.getNature() != NatureHistorique.ETAPE_PASSEE) {
                h = x; // la ligne de cette réaction (les étapes passées ensuite viennent après)
            }
        }
        String suite = etapeEnAttente(d).map(x -> "Votre demande passe maintenant à l'étape : " + x.getLibelle().toLowerCase() + ".")
                .orElse("");
        notifications.notifierTous(dest, Module.RH, "CONGE_AVIS_RENDU",
                "Demande de congé n° " + d.getId() + " : " + (e.getNature() == NatureEtapeCircuit.CONTROLE
                        ? "approuvée par la DRH"
                        : (avis == Avis.FAVORABLE ? "avis favorable" : "avis défavorable") + " (" + e.getLibelle().toLowerCase() + ")"),
                reactionEnClair(h) + " sur votre " + d.getType().getLibelle().toLowerCase() + " du " + JOUR.format(d.getDateDebut())
                        + " au " + JOUR.format(d.getDateFin()) + "."
                        + (commentaire == null ? "" : " Commentaire : « " + commentaire + " ».")
                        + " " + suite + " Elle ne peut plus être modifiée ni supprimée.",
                lien(d));
    }

    private String resumePeriode(DemandeConge d) {
        return d.getType().getLibelle() + " du " + JOUR.format(d.getDateDebut()) + " au " + JOUR.format(d.getDateFin())
                + " (" + d.getJoursOuvrables() + " jour(s) ouvrable(s))";
    }

    /**
     * Annulation : par l'agent (ou qui a saisi pour lui) tant que la demande est dans le circuit ; par
     * la DRH, avec motif, même accordée, tant que le congé n'a pas commencé.
     */
    @Transactional
    public DemandeConge annuler(Long id, String motif) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        if (!peutAnnuler(d, a, moi)) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit(d.getStatut() == StatutConge.ACCORDEE
                    ? "Un congé accordé ne s'annule que par la Direction générale, avant son début."
                    : "Cette demande ne peut plus être annulée.");
        }
        String m = Textes.nettoyer(motif);
        if (d.getStatut() == StatutConge.ACCORDEE && m == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Le motif de l'annulation d'un congé accordé est obligatoire.");
        }
        d.tracer(null, NatureHistorique.ANNULATION, null, moi.id(), horloge.instant(), m);
        d.clore(StatutConge.ANNULEE, horloge.instant());
        interims.congeRetire(d, a);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.ANNULATION, "Annulation de la demande de congé n° " + d.getId())
                .entite("demande_conge", d.getId()).construire());
        if (a.getUtilisateurId() != null && !a.getUtilisateurId().equals(moi.id())) {
            notifications.notifier(a.getUtilisateurId(), Module.RH, "CONGE_ANNULE",
                    "Demande de congé n° " + d.getId() + " annulée", m == null ? "" : "Motif : " + m, lien(d));
        }
        return charge(d);
    }

    // Consultation ------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public DemandeConge consulter(Long id) {
        DemandeConge d = demandes.findById(id).orElseThrow(CongeService::introuvable);
        exigerVisible(d, connecte());
        return charge(d);
    }

    /**
     * Ce que porte la feuille de congé imprimable, comme le formulaire papier de la DRH : la demande,
     * l'agent et son état de carrière au service de l'État (périodes et ancienneté au départ en congé).
     * Visible de ceux qui voient la demande (l'agent, le circuit d'avis, la RH).
     */
    public record Feuille(DemandeConge demande, Agent agent, List<PeriodeService> carriere, Anciennete anciennete) {
    }

    /** Tout ce qu'il faut pour imprimer la feuille de congé ; l'ancienneté est calculée au premier jour du congé. */
    @Transactional(readOnly = true)
    public Feuille feuille(Long id) {
        DemandeConge d = consulter(id);
        Agent a = agent(d);
        List<PeriodeService> p = periodes.findByAgentIdOrderByDateDebutAscIdAsc(a.getId());
        return new Feuille(d, a, p, Anciennete.calculer(a.getDateEntree(), a.getDateDepart(), p, d.getDateDebut()));
    }

    /** Le justificatif joint à une demande, pour ceux qui voient la demande (circuit d'avis compris). */
    @Transactional
    public PieceService.Fichier justificatif(Long id) {
        DemandeConge d = consulter(id);
        if (d.getPieceJointeId() == null) {
            throw introuvable();
        }
        return pieceService.ouvrir(agent(d), d.getPieceJointeId());
    }

    /** Demandes de la vue choisie, limitées à ce que l'agent connecté a le droit de voir. */
    @Transactional(readOnly = true)
    public List<DemandeConge> lister(Vue vue) {
        UtilisateurConnecte moi = connecte();
        Optional<Agent> moiAgent = agents.findByUtilisateurId(moi.id());
        Stream<DemandeConge> s = switch (vue == null ? Vue.TOUTES : vue) {
            case MES_DEMANDES -> demandes.findAll().stream().filter(d -> d.getSaisiePar().equals(moi.id())
                    || moiAgent.map(a -> a.getId().equals(d.getAgentId())).orElse(false));
            case A_TRAITER -> {
                // Toutes les étapes : une demande reste en attente d'une étape désactivée depuis.
                List<EtapeCircuitConge> etapes = circuit.findAllByOrderByOrdreAsc();
                yield demandes.findByStatutOrderBySoumiseLeAscIdAsc(StatutConge.EN_COURS).stream().filter(d -> {
                    EtapeCircuitConge e = etapes.stream().filter(x -> x.getOrdre() == d.getEtapeOrdre()).findFirst().orElse(null);
                    return e != null && peutAgir(d, agents.findById(d.getAgentId()).orElseThrow(), e, moi);
                });
            }
            case TOUTES -> demandes.findAll().stream().filter(d -> visible(d, moi));
        };
        List<DemandeConge> liste = s.sorted((x, y) -> y.getSoumiseLe().compareTo(x.getSoumiseLe()))
                .limit(RESULTATS_MAX).toList();
        liste.forEach(CongeService::charge);
        return liste;
    }

    /** Ce que l'agent connecté peut faire sur cette demande : l'interface n'affiche que ces boutons. */
    @Transactional(readOnly = true)
    public Actions actions(DemandeConge d) {
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        NatureEtapeCircuit traiter = null;
        if (d.getStatut() == StatutConge.EN_COURS) {
            EtapeCircuitConge e = etapeCourante(d);
            if (peutAgir(d, a, e, moi)) {
                traiter = e.getNature();
            }
        }
        boolean aDecider = enAttenteDeDecision(d);
        return new Actions(traiter, peutAnnuler(d, a, moi), peutModifier(d, a, moi), peutCorriger(d, a, moi),
                aDecider && fileDg.peutReserver(moi, PermissionsRh.CONGE_DECIDER, a.getUtilisateurId(), d.getReserveePar()),
                aDecider && fileDg.peutLeverReserve(moi, a.getUtilisateurId(), d.getReserveePar()),
                peutReviser(d, a, moi), peutRetablir(d, a, moi), aDecider ? interimaire(d, a).orElse(null) : null);
    }

    @Transactional(readOnly = true)
    public Optional<EtapeCircuitConge> etapeEnAttente(DemandeConge d) {
        return d.getEtapeOrdre() == null ? Optional.empty() : Optional.of(etapeCourante(d));
    }

    @Transactional(readOnly = true)
    public Agent agent(DemandeConge d) {
        return agents.findById(d.getAgentId()).orElseThrow();
    }

    /** Agents sans compte pour qui l'agent connecté peut saisir une demande (son chef, la RH). */
    @Transactional(readOnly = true)
    public List<Agent> agentsSansCompte() {
        var p = cloisonnement.perimetre(PermissionsRh.CONGE_SAISIR_POUR_AUTRUI);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Saisie pour le compte d'un agent réservée au chef de service et à la RH.");
        }
        var rh = cloisonnement.perimetre(PermissionsRh.CONGE_CONTROLER);
        UtilisateurConnecte moi = connecte();
        // Agents sans compte ; pour la RH, aussi les agents qui ont un compte (Orelus, 16 déc. 2026).
        return agents.enActivite(p.touteLArca(), p.directions().isEmpty() ? List.of(-1L) : p.directions()).stream()
                .filter(a -> a.getStatut() == StatutAgent.ACTIF && !DossierService.estLuiMeme(a, moi))
                .filter(a -> a.getUtilisateurId() == null || rh.couvre(a.getDirectionId())).toList();
    }

    // File commune DG/DGA ----------------------------------------------------------------------

    /**
     * Le DG se réserve la décision (le DGA voit encore la demande mais ne décide plus), ou la rend à
     * la file commune (Orelus, 22 déc. 2026).
     */
    @Transactional
    public DemandeConge reserver(Long id, boolean reserver) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        boolean permis = enAttenteDeDecision(d) && (reserver
                ? fileDg.peutReserver(moi, PermissionsRh.CONGE_DECIDER, a.getUtilisateurId(), d.getReserveePar())
                : fileDg.peutLeverReserve(moi, a.getUtilisateurId(), d.getReserveePar()));
        if (!permis) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit(reserver
                    ? "Seul le DG se réserve une demande qui attend la décision de la Direction générale."
                    : "Seul le DG rend une demande réservée à la file commune.");
        }
        d.setReserveePar(reserver ? moi.id() : null);
        d.tracer(etapeCourante(d).getCode(), NatureHistorique.RESERVATION, null, moi.id(), horloge.instant(),
                reserver ? "Le DG se réserve la décision." : "Demande rendue : le DGA qui a la signature du DG peut aussi la traiter.");
        tracer(d, "Demande de congé n° " + d.getId() + (reserver ? " réservée par le DG" : " rendue à la file commune"));
        return charge(d);
    }

    /**
     * Le DG revient sur la décision du DGA, avant le début du congé, avec un motif écrit : un congé
     * accordé devient refusé, un congé refusé devient accordé (solde vérifié, dérogation motivée au besoin).
     */
    @Transactional
    public DemandeConge reviser(Long id, String motif, String derogation) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        if (!peutReviser(d, a, moi)) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit("Seul le DG revient sur une décision du DGA, avant le début du congé.");
        }
        String m = Textes.nettoyer(motif);
        if (m == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Le motif est obligatoire pour revenir sur une décision.");
        }
        StatutConge nouveau = d.getStatut() == StatutConge.ACCORDEE ? StatutConge.REFUSEE : StatutConge.ACCORDEE;
        if (nouveau == StatutConge.ACCORDEE) {
            verifierSolde(d, a, Textes.nettoyer(derogation));
        }
        Optional<HistoriqueConge> decision = d.getHistorique().stream()
                .filter(h -> h.getNature() == NatureHistorique.DECISION).reduce((x, y) -> y);
        Long auteurDga = decision.map(HistoriqueConge::getAuteurId).orElse(null);
        d.reviser(nouveau, horloge.instant());
        signer(d.tracer(decision.map(HistoriqueConge::getEtapeCode).orElse(null), NatureHistorique.REVISION,
                nouveau == StatutConge.ACCORDEE ? Avis.FAVORABLE : Avis.DEFAVORABLE, moi.id(), horloge.instant(),
                nouveau == StatutConge.ACCORDEE && d.getDerogation() != null
                        ? join(m, "Dérogation au solde : " + d.getDerogation()) : m), d, moi);
        String fin = nouveau == StatutConge.ACCORDEE ? "accordée" : "refusée";
        tracer(d, "Demande de congé n° " + d.getId() + " : le DG revient sur la décision du DGA, désormais " + fin);
        List<Long> dest = new ArrayList<>();
        if (a.getUtilisateurId() != null) {
            dest.add(a.getUtilisateurId());
        }
        if (!d.getSaisiePar().equals(a.getUtilisateurId())) {
            dest.add(d.getSaisiePar());
        }
        if (auteurDga != null && !dest.contains(auteurDga)) {
            dest.add(auteurDga);
        }
        notifications.notifierTous(dest.stream().filter(i -> !i.equals(moi.id())).toList(), Module.RH, "CONGE_REVISE",
                "Demande de congé n° " + d.getId() + " " + fin + " par le DG",
                "Le DG revient sur la décision du DGA : " + d.getType().getLibelle() + " du " + d.getDateDebut() + " au "
                        + d.getDateFin() + " désormais " + fin + ". Motif : " + m, lien(d));
        if (nouveau == StatutConge.ACCORDEE) {
            interims.congeAccorde(d, a);
        } else {
            interims.congeRetire(d, a);
        }
        return charge(d);
    }

    /**
     * La Direction générale rétablit le congé accordé d'un directeur qui a été annulé (par la DRH avant
     * la correction du 23 déc. 2026, ou par erreur) : motif écrit, solde revérifié, demandeur prévenu.
     */
    @Transactional
    public DemandeConge retablir(Long id, String motif, String derogation) {
        DemandeConge d = demandes.verrouiller(id).orElseThrow(CongeService::introuvable);
        UtilisateurConnecte moi = connecte();
        Agent a = agents.findById(d.getAgentId()).orElseThrow();
        if (!peutRetablir(d, a, moi)) {
            exigerVisible(d, moi);
            throw ErreurMetier.interdit("Seule la Direction générale rétablit un congé annulé qu'elle avait accordé.");
        }
        String m = Textes.nettoyer(motif);
        if (m == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Le motif du rétablissement est obligatoire.");
        }
        verifierSolde(d, a, Textes.nettoyer(derogation));
        d.reviser(StatutConge.ACCORDEE, horloge.instant());
        fileDg.titre(moi, PermissionsRh.CONGE_DECIDER).ifPresent(t -> d.setDecisionTitre(t.name()));
        String etape = d.getHistorique().stream().filter(h -> h.getNature() == NatureHistorique.DECISION)
                .reduce((x, y) -> y).map(HistoriqueConge::getEtapeCode).orElse(null);
        String texte = "Congé rétabli après son annulation. " + m;
        signer(d.tracer(etape, NatureHistorique.REVISION, Avis.FAVORABLE, moi.id(), horloge.instant(),
                d.getDerogation() == null ? texte : join(texte, "Dérogation au solde : " + d.getDerogation())), d, moi);
        tracer(d, "Demande de congé n° " + d.getId() + " rétablie (accordée) par la Direction générale");
        if (a.getUtilisateurId() != null && !a.getUtilisateurId().equals(moi.id())) {
            notifications.notifier(a.getUtilisateurId(), Module.RH, "CONGE_RETABLI",
                    "Demande de congé n° " + d.getId() + " rétablie",
                    d.getType().getLibelle() + " du " + d.getDateDebut() + " au " + d.getDateFin()
                            + " de nouveau accordé par la Direction générale. Motif : " + m, lien(d));
        }
        interims.congeAccorde(d, a);
        return charge(d);
    }

    /** Vrai si la Direction générale peut rétablir ce congé : il a été annulé après avoir été accordé. */
    private boolean peutRetablir(DemandeConge d, Agent a, UtilisateurConnecte moi) {
        return d.getStatut() == StatutConge.ANNULEE && estTitreDg(moi)
                && !DossierService.estLuiMeme(a, moi) && !hierarchie.estLeDg(a.getUtilisateurId())
                && d.getHistorique().stream().anyMatch(h -> h.getNature() == NatureHistorique.DECISION
                        && h.getAvis() == Avis.FAVORABLE);
    }

    private boolean estTitreDg(UtilisateurConnecte moi) {
        return fileDg.titre(moi, PermissionsRh.CONGE_DECIDER).filter(t -> t == DecisionDirectionGenerale.Titre.DG).isPresent();
    }

    private boolean enAttenteDeDecision(DemandeConge d) {
        return d.getStatut() == StatutConge.EN_COURS && d.getEtapeOrdre() != null
                && etapeCourante(d).getNature() == NatureEtapeCircuit.DECISION;
    }

    /** Vrai si la décision peut encore être revue : le congé n'a pas commencé et le titre de l'agent le permet. */
    private boolean peutReviser(DemandeConge d, Agent a, UtilisateurConnecte moi) {
        if ((d.getStatut() != StatutConge.ACCORDEE && d.getStatut() != StatutConge.REFUSEE)
                || !d.getDateDebut().isAfter(droits.aujourdhui()) || d.getDecisionTitre() == null) {
            return false;
        }
        return fileDg.peutReviser(moi, a.getUtilisateurId(), DecisionDirectionGenerale.Titre.valueOf(d.getDecisionTitre()));
    }

    /** L'autre décideur de la file commune apprend que la demande est fermée, et par qui. */
    private void prevenirAutresDecideurs(DemandeConge d, Agent a, UtilisateurConnecte moi) {
        String auteur = d.getDecisionTitre() == null ? moi.nomComplet()
                : DecisionDirectionGenerale.Titre.INTERIM.name().equals(d.getDecisionTitre()) ? "l'intérimaire du DG"
                : moi.nomComplet() + " (" + d.getDecisionTitre() + ")";
        notifications.notifierTous(fileDg.autresDecideurs(PermissionsRh.CONGE_DECIDER, a.getUtilisateurId(), moi.id()), Module.RH, "CONGE_DECIDE",
                "Demande de congé n° " + d.getId() + " décidée par " + auteur,
                a.getNomComplet() + " : " + d.getType().getLibelle() + " du " + d.getDateDebut() + " au " + d.getDateFin()
                        + (d.getStatut() == StatutConge.ACCORDEE ? " accordé." : " refusé.") + " Plus rien à décider.",
                lien(d));
    }

    // Circuit -----------------------------------------------------------------------------------

    /** Passe à la première étape applicable après {@code apres} ; accorde la demande s'il n'y en a plus. */
    private void avancer(DemandeConge d, Agent a, int apres) {
        Long demandeur = a.getUtilisateurId();
        List<EtapeCircuitConge> etapes = etapesPour(d, a);
        int debut = 0;
        for (int i = 0; i < etapes.size(); i++) {
            if (etapes.get(i).getOrdre() == apres) {
                debut = i + 1;
            }
        }
        for (EtapeCircuitConge e : etapes.subList(debut, etapes.size())) {
            if (e.getPortee() == PorteeEtape.SERVICE && !auNiveauService(d.getDirectionId())) {
                continue;
            }
            List<Long> t = titulairesDe(e, d);
            if (e.getNature() == NatureEtapeCircuit.AVIS) {
                if (demandeur != null && (t.contains(demandeur)
                        || e.getPortee() == PorteeEtape.DIRECTION && estDirecteur(a, d, etapes))) {
                    d.tracer(e.getCode(), NatureHistorique.ETAPE_PASSEE, null, d.getSaisiePar(), horloge.instant(),
                            "Demande du titulaire de cette étape : avis passé.");
                    continue;
                }
                if (t.isEmpty()) {
                    d.tracer(e.getCode(), NatureHistorique.ETAPE_PASSEE, null, d.getSaisiePar(), horloge.instant(),
                            "Aucun titulaire pour cette étape : avis passé.");
                    continue;
                }
            }
            if (e.getNature() == NatureEtapeCircuit.CONTROLE && demandeur != null && t.contains(demandeur)
                    && estDirecteurRh(demandeur, d)) {
                // Le DRH ne contrôle pas sa propre demande, et ses subordonnés de la DRH ne contrôlent pas
                // celle de leur directeur (Orelus, 16 déc. 2026) : la DG décide directement.
                d.tracer(e.getCode(), NatureHistorique.ETAPE_PASSEE, null, d.getSaisiePar(), horloge.instant(),
                        "Demande du directeur des ressources humaines : contrôle passé, la Direction générale décide.");
                continue;
            }
            d.setEtapeOrdre(e.getOrdre());
            List<Long> destinataires = t.stream().filter(i -> !i.equals(demandeur)).toList();
            notifications.notifierTous(destinataires, Module.RH, "CONGE_A_TRAITER", "Demande de congé : " + e.getLibelle().toLowerCase(),
                    a.getNomComplet() + " : " + d.getType().getLibelle() + " du " + d.getDateDebut() + " au " + d.getDateFin()
                            + " (" + d.getJoursOuvrables() + " jour(s) ouvrable(s)).", lien(d));
            return;
        }
        cloreEtPrevenir(d, a, StatutConge.ACCORDEE, "accordée.");
    }

    /**
     * « Le DG informe de son congé et décide de son intérim » (Orelus, 29 déc. 2026) : personne ne l'accorde ni ne le refuse.
     * Il vaut dès son dépôt ; la RH l'apprend pour tenir le solde.
     */
    private void enregistrerCongeDuDg(DemandeConge d, Agent a) {
        d.tracer(null, NatureHistorique.ETAPE_PASSEE, null, d.getSaisiePar(), horloge.instant(),
                "Le Directeur général informe de son congé : aucun accord à demander.");
        cloreEtPrevenir(d, a, StatutConge.ACCORDEE, "enregistré, sans accord à demander.");
        notifications.notifierTous(titulaires.titulaires(PermissionsRh.CONGE_CONTROLER, d.getDirectionId(), droits.aujourdhui()).stream()
                        .filter(i -> !i.equals(a.getUtilisateurId()) && !i.equals(d.getSaisiePar())).toList(),
                Module.RH, "CONGE_DU_DG", "Le Directeur général informe de son congé",
                a.getNomComplet() + " : " + d.getType().getLibelle() + " du " + d.getDateDebut() + " au " + d.getDateFin()
                        + ". Aucune décision à prendre.", lien(d));
    }

    /** Termine la demande et prévient l'agent concerné, ainsi que la personne qui l'a saisie pour lui. */
    private void cloreEtPrevenir(DemandeConge d, Agent a, StatutConge statut, String fin) {
        d.clore(statut, horloge.instant());
        tracer(d, "Demande de congé n° " + d.getId() + " " + fin);
        List<Long> dest = new ArrayList<>();
        if (a.getUtilisateurId() != null) {
            dest.add(a.getUtilisateurId());
        }
        if (!d.getSaisiePar().equals(a.getUtilisateurId())) {
            dest.add(d.getSaisiePar());
        }
        notifications.notifierTous(dest, Module.RH, statut == StatutConge.ACCORDEE ? "CONGE_ACCORDE" : "CONGE_REFUSE",
                "Demande de congé n° " + d.getId() + (statut == StatutConge.ACCORDEE ? " accordée" : " refusée"),
                d.getType().getLibelle() + " du " + d.getDateDebut() + " au " + d.getDateFin() + " : " + fin
                        + (statut == StatutConge.ACCORDEE ? " Reprise le " + d.getDateReprise() + "." : ""), lien(d));
        if (statut == StatutConge.ACCORDEE) {
            interims.congeAccorde(d, a);
        }
    }

    /** Vrai si l'agent connecté peut traiter l'étape : il en a la permission et ce n'est pas sa propre demande. */
    private boolean peutAgir(DemandeConge d, Agent a, EtapeCircuitConge e, UtilisateurConnecte moi) {
        if (DossierService.estLuiMeme(a, moi)) {
            return false;
        }
        if (e.getNature() == NatureEtapeCircuit.DECISION
                && !fileDg.peutDecider(moi, PermissionsRh.CONGE_DECIDER, a.getUtilisateurId(), d.getReserveePar())) {
            // File commune DG/DGA : le DGA ne décide pas une demande que le DG s'est réservée.
            return false;
        }
        return cloisonnement.perimetre(e.getPermission()).couvre(cible(e, d))
                && !(e.getNature() != NatureEtapeCircuit.DECISION && hierarchie.estSuperieurDe(a.getUtilisateurId(), moi.id()));
    }

    /** Vrai si l'agent connecté peut annuler un congé déjà accordé. */
    private boolean peutAnnuler(DemandeConge d, Agent a, UtilisateurConnecte moi) {
        if (d.getStatut() == StatutConge.EN_COURS) {
            // Avant tout avis, le demandeur supprime sa demande ; ensuite, seule la DRH l'arrête (contrôle).
            return false;
        }
        if (d.getStatut() != StatutConge.ACCORDEE || !d.getDateDebut().isAfter(droits.aujourdhui())) {
            return false;
        }
        // Un congé accordé est une décision de la Direction générale : seule elle l'annule, avant son début.
        // « En aucun cas la DRH n'annule une décision déjà accordée par le DG » (Orelus, 23 déc. 2026). Annuler n'est pas une
        // affaire courante : le DGA ne le fait pas par délégation. Le DG annule lui-même son congé, et lui seul.
        if (hierarchie.estLeDg(a.getUtilisateurId())) {
            return DossierService.estLuiMeme(a, moi);
        }
        return estTitreDg(moi) && !DossierService.estLuiMeme(a, moi);
    }

    /** Demande d'un directeur (circuit sans contrôle de la DRH). */
    private boolean demandeDeDirecteur(DemandeConge d, Agent a) {
        return estDirecteur(a, d, new ArrayList<>(circuit.findByActifTrueOrderByOrdreAsc()));
    }

    /**
     * Une étape d'avis désactivée dans les paramètres ne doit bloquer aucune demande : celles qui
     * l'attendaient passent à l'étape suivante. Appelé à la désactivation et au démarrage (rattrapage).
     */
    @EventListener(ApplicationReadyEvent.class)
    @org.springframework.scheduling.annotation.Scheduled(cron = "${arca.rh.rattrapage-conges:0 */15 * * * *}",
            zone = "America/Port-au-Prince")
    @Transactional
    public void passerEtapesDesactivees() {
        for (DemandeConge d : demandes.findByStatutOrderBySoumiseLeAscIdAsc(StatutConge.EN_COURS)) {
            if (d.getEtapeOrdre() == null) {
                continue;
            }
            EtapeCircuitConge e = etapeCourante(d);
            Agent a = agents.findById(d.getAgentId()).orElse(null);
            if (a == null) {
                continue;
            }
            if (hierarchie.estLeDg(a.getUtilisateurId())) {
                enregistrerCongeDuDg(d, a);
                continue;
            }
            List<EtapeCircuitConge> etapes = etapesPour(d, a);
            if (position(etapes, e) >= 0) {
                continue;
            }
            d.tracer(e.getCode(), NatureHistorique.ETAPE_PASSEE, null, d.getSaisiePar(), horloge.instant(),
                    e.isActif() ? "Demande d'un directeur : la décision de la Direction générale suffit, sans contrôle de la DRH."
                            : "Étape désactivée dans les paramètres des congés : avis passé.");
            // On reprend après la dernière étape du circuit déjà franchie par la demande.
            java.util.Set<String> franchies = new java.util.HashSet<>();
            d.getHistorique().forEach(h -> franchies.add(h.getEtapeCode()));
            int apres = Integer.MIN_VALUE;
            for (EtapeCircuitConge x : etapes) {
                if (franchies.contains(x.getCode())) {
                    apres = x.getOrdre();
                }
            }
            avancer(d, a, apres);
        }
    }

    /**
     * Rattrapage au démarrage : une demande du DRH déposée avant que son contrôle ne soit passé
     * (PR #65) reste au « contrôle de la DRH » ; elle passe désormais à la décision de la DG.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void rattraperDemandesDuDrh() {
        for (DemandeConge d : demandes.findByStatutOrderBySoumiseLeAscIdAsc(StatutConge.EN_COURS)) {
            if (d.getEtapeOrdre() == null) {
                continue;
            }
            EtapeCircuitConge e = etapeCourante(d);
            Agent a = agents.findById(d.getAgentId()).orElse(null);
            if (e.getNature() == NatureEtapeCircuit.CONTROLE && a != null && a.getUtilisateurId() != null
                    && estDirecteurRh(a.getUtilisateurId(), d)) {
                List<EtapeCircuitConge> etapes = etapesPour(d, a);
                int i = position(etapes, e);
                avancer(d, a, i <= 0 ? Integer.MIN_VALUE : etapes.get(i - 1).getOrdre());
            }
        }
    }

    /**
     * Étapes actives dans l'ordre où la demande les parcourt. La demande d'un directeur va directement
     * au DG, sans contrôle de la DRH (Orelus, 21 déc. 2026, remplace « DG puis DRH ») : le DG vérifie
     * alors le solde en décidant.
     */
    private List<EtapeCircuitConge> etapesPour(DemandeConge d, Agent a) {
        List<EtapeCircuitConge> etapes = new ArrayList<>(circuit.findByActifTrueOrderByOrdreAsc());
        if (hierarchie.estDgOuDga(a.getUtilisateurId())) {
            // Personne d'autre que le DG n'est au-dessus du DGA : ni avis, ni contrôle.
            etapes.removeIf(e -> e.getNature() != NatureEtapeCircuit.DECISION);
        } else if (estDirecteur(a, d, etapes)) {
            etapes.removeIf(e -> e.getNature() == NatureEtapeCircuit.CONTROLE);
        }
        return etapes;
    }

    /**
     * Le demandeur est un directeur : titulaire de l'avis du directeur de sa direction, ou responsable,
     * dans l'organigramme, d'une entité de rang direction (direction, unité, cellule), même si son rôle
     * ou son dossier est rattaché ailleurs (Orelus, 22 déc. 2026 : un directeur restait au contrôle DRH).
     */
    private boolean estDirecteur(Agent a, DemandeConge d, List<EtapeCircuitConge> etapes) {
        Long demandeur = a.getUtilisateurId();
        if (demandeur == null) {
            return false;
        }
        boolean responsable = directions.findByResponsableIdAndActifTrue(demandeur).stream()
                .anyMatch(x -> x.getType().estDeRangDirection());
        // Le rôle « Directeur » du jour, quelle que soit l'entité sur laquelle il est attribué
        // (le dossier RH peut être rattaché ailleurs que la direction du rôle).
        boolean roleDirecteur = attributions.titulairesActifs(ROLE_DIRECTEUR, droits.aujourdhui()).contains(demandeur);
        return responsable || roleDirecteur || etapes.stream()
                .filter(e -> e.getNature() == NatureEtapeCircuit.AVIS && e.getPortee() == PorteeEtape.DIRECTION)
                .anyMatch(e -> titulairesDe(e, d).contains(demandeur));
    }

    private boolean derniereEtape(DemandeConge d, Agent a, EtapeCircuitConge e) {
        List<EtapeCircuitConge> etapes = etapesPour(d, a);
        return position(etapes, e) == etapes.size() - 1;
    }

    /** Rang de l'étape dans le circuit, ou -1 si elle n'y figure plus. */
    private static int position(List<EtapeCircuitConge> etapes, EtapeCircuitConge e) {
        for (int i = 0; i < etapes.size(); i++) {
            if (etapes.get(i).getOrdre() == e.getOrdre()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Signature électronique d'une ligne d'historique (Orelus, 21 déc. 2026) : l'identité a été confirmée
     * (mot de passe ou code) avant l'action ; on fige le nom et la fonction du signataire et un code de
     * vérification calculé sur la demande et l'avis, imprimé sur la feuille de congé.
     */
    private void signer(HistoriqueConge h, DemandeConge d, UtilisateurConnecte moi) {
        String signataire = utilisateurs.findById(moi.id())
                .map(u -> u.getNomComplet() + (u.getFonction() == null || u.getFonction().isBlank() ? "" : ", " + u.getFonction()))
                .orElse(moi.identifiant());
        h.signer(signataire, codeVerification(d, h));
    }

    private static final String ALPHABET_CODE = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    /**
     * Code de vérification d'une signature : empreinte de la demande et de l'avis signé. Si l'un change, le code
     * change.
     */
    static String codeVerification(DemandeConge d, HistoriqueConge h) {
        String contenu = String.join("|", String.valueOf(d.getAgentId()), d.getType().getCode(),
                String.valueOf(d.getDateDebut()), String.valueOf(d.getDateFin()), String.valueOf(d.getJoursOuvrables()),
                String.valueOf(h.getEtapeCode()), h.getNature().name(), String.valueOf(h.getAvis()),
                String.valueOf(h.getAuteurId()), String.valueOf(h.getDate()));
        try {
            byte[] empreinte = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(contenu.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                if (i == 4) {
                    code.append('-');
                }
                code.append(ALPHABET_CODE.charAt(empreinte[i] & 31));
            }
            return code.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Le DRH : seul titulaire de la suppression des dossiers (Orelus, 11 déc. 2026). */
    private boolean estDirecteurRh(Long utilisateur, DemandeConge d) {
        return titulaires.titulaires(PermissionsRh.DOSSIER_SUPPRIMER, d.getDirectionId(), droits.aujourdhui())
                .contains(utilisateur);
    }

    /** Qui peut traiter l'étape : jamais un subalterne du demandeur (Orelus, 29 déc. 2026). */
    private List<Long> titulairesDe(EtapeCircuitConge e, DemandeConge d) {
        List<Long> t = titulaires.titulaires(e.getPermission(), cible(e, d), droits.aujourdhui());
        if (e.getNature() == NatureEtapeCircuit.DECISION) {
            return t; // le DG, ou qui assure son intérim, décide pour tous
        }
        Long demandeur = agents.getReferenceById(d.getAgentId()).getUtilisateurId();
        return t.stream().filter(i -> !hierarchie.estSuperieurDe(demandeur, i)).toList();
    }

    /** Entité que doit couvrir le titulaire : le service de l'agent, ou sa direction (D-44). */
    private Long cible(EtapeCircuitConge e, DemandeConge d) {
        if (e.getPortee() == PorteeEtape.DIRECTION) {
            return organigramme.entiteDeRangDirection(d.getDirectionId()).map(Direction::getId).orElse(d.getDirectionId());
        }
        return d.getDirectionId();
    }

    private boolean auNiveauService(Long directionId) {
        return directions.findById(directionId)
                .map(x -> x.getType() == TypeDirection.SERVICE || x.getType() == TypeDirection.SECTION).orElse(false);
    }

    private EtapeCircuitConge etapeCourante(DemandeConge d) {
        return circuit.findAllByOrderByOrdreAsc().stream().filter(e -> e.getOrdre() == d.getEtapeOrdre()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Étape du circuit introuvable : " + d.getEtapeOrdre()));
    }

    // Outils ------------------------------------------------------------------------------------

    /** L'agent concerné : soi-même, ou un agent sans compte de son périmètre (saisie pour son compte). */
    /**
     * Dépose un justificatif (certificat, formulaire papier signé) dans le dossier de l'agent pour
     * l'attacher à sa demande : l'agent lui-même, ou celui qui saisit pour un agent sans compte.
     */
    @Transactional
    public PieceJointe deposerJustificatif(Long agentId, String nomFichier, String typeMime, InputStream contenu) {
        Agent a = agentDemandeur(agentId, connecte());
        return pieceService.enregistrer(a, CategoriePiece.CONGE, "Justificatif de demande de congé", nomFichier,
                typeMime, contenu);
    }

    /**
     * L'agent pour qui la demande est faite. Sans précision, c'est l'agent connecté ; pour un autre, il faut le droit
     * de saisir à sa place.
     */
    private Agent agentDemandeur(Long agentId, UtilisateurConnecte moi) {
        if (agentId == null) {
            return agents.findByUtilisateurId(moi.id()).orElseThrow(() -> new ErreurMetier("SANS_DOSSIER",
                    "Votre compte n'est relié à aucun dossier du personnel : adressez-vous à la DRH."));
        }
        Agent a = agents.findById(agentId).orElseThrow(DossierService::introuvable);
        if (DossierService.estLuiMeme(a, moi)) {
            return a;
        }
        if (!cloisonnement.perimetre(PermissionsRh.CONGE_SAISIR_POUR_AUTRUI).couvre(a.getDirectionId())) {
            throw DossierService.introuvable();
        }
        // Un agent qui a un compte fait sa demande lui-même ; seule la RH peut la saisir pour lui
        // (absent, malade…), formulaire signé joint (Orelus, 16 déc. 2026).
        if (a.getUtilisateurId() != null && !cloisonnement.perimetre(PermissionsRh.CONGE_CONTROLER).couvre(a.getDirectionId())) {
            throw new ErreurMetier("AGENT_AVEC_COMPTE",
                    "Cet agent a un compte : il fait sa demande lui-même, ou la RH la saisit pour lui.");
        }
        return a;
    }

    /**
     * Contrôle du solde (RG-18) : une demande qui dépasse le solde d'un de ses exercices n'est approuvée
     * qu'avec le motif d'une dérogation.
     */
    private void verifierSolde(DemandeConge d, Agent a, String der) {
        if (d.getType().typeSolde() != null) {
            SoldeService.Solde s = soldes.calculer(a, d.getType().typeSolde(), d.getExercice());
            int suivant = d.getJoursExerciceSuivant();
            SoldeService.Solde s2 = suivant > 0
                    ? soldes.calculer(a, d.getType().typeSolde(), d.getExercice() + 1) : null;
            String depasse = null;
            if (d.getJoursOuvrables() - suivant > s.restant()) {
                depasse = "La demande (" + (d.getJoursOuvrables() - suivant) + " jours sur l'exercice "
                        + s.libelleExercice() + ") dépasse le solde restant (" + s.restant() + " jours)";
            } else if (s2 != null && suivant > s2.restant()) {
                depasse = "La demande (" + suivant + " jours sur l'exercice " + s2.libelleExercice()
                        + ") dépasse le solde restant (" + s2.restant() + " jours)";
            }
            if (depasse != null) {
                if (der == null) {
                    throw new ErreurMetier("DEPASSE_SOLDE", depasse
                            + " : indiquez le motif de la dérogation pour l'approuver (RG-18).");
                }
                d.setDerogation(der);
            }
        }
    }

    /**
     * Jours d'un congé à cheval sur deux exercices déduits de l'exercice suivant (Orelus, 21 déc. 2026) :
     * ceux qui tombent dans le nouvel exercice, plus ceux de l'exercice qui finit que son solde ne couvre
     * plus. {@code partAncienne} : jours de la demande modifiée déjà comptés sur l'exercice qui finit.
     */
    private int joursExerciceSuivant(Agent a, TypeConge t, LocalDate debut, LocalDate fin, int partAncienne) {
        CalendrierConges.Chevauchement c = calendrier.chevauchement(debut, fin);
        if (c == null) {
            return 0;
        }
        TypeConge ts = t.typeSolde();
        if (ts == null) {
            return c.joursExerciceSuivant();
        }
        SoldeService.Solde s = soldes.calculer(a, ts, calendrier.exercice(debut));
        int disponible = Math.max(0, s.restant() - s.enAttente() + partAncienne);
        return c.joursExerciceSuivant() + Math.max(0, c.joursExerciceDebut() - disponible);
    }

    /** Jours de la demande {@code d} comptés sur l'exercice {@code exercice} du solde de {@code t}. */
    private static int partAncienne(DemandeConge d, TypeConge t, int exercice) {
        TypeConge avant = d.getType().typeSolde();
        boolean memeSolde = avant != null && t.typeSolde() != null && avant.getId().equals(t.typeSolde().getId());
        return memeSolde && d.getExercice() == exercice ? d.getJoursOuvrables() - d.getJoursExerciceSuivant() : 0;
    }

    /** Ce qu'une demande déduit de chaque exercice, si elle en chevauche deux (sinon {@code null}). */
    public CalendrierConges.Chevauchement repartition(DemandeConge d) {
        return repartition(d.getExercice(), d.getJoursOuvrables(),
                calendrier.chevauchement(d.getDateDebut(), d.getDateFin()), d.getJoursExerciceSuivant());
    }

    /** Partage des jours entre deux exercices ; {@code null} si tout tombe dans un seul. */
    private CalendrierConges.Chevauchement repartition(int exercice, int jours, CalendrierConges.Chevauchement c,
                                                       int suivant) {
        if (c == null && suivant == 0) {
            return null;
        }
        return new CalendrierConges.Chevauchement(calendrier.libelleExercice(exercice), jours - suivant,
                calendrier.libelleExercice(exercice + 1), suivant);
    }

    /**
     * Droit au congé : un type à solde sans aucun jour acquis (stagiaire, art. 110 et décision d'Orelus)
     * n'ouvre pas de demande ; un type plafonné ne dépasse pas son plafond, par demande ou par exercice
     * (paternité, présence parentale, maladie).
     */
    private void verifierDroit(Agent a, TypeConge t, int exercice, int jours, int dejaCompte) {
        TypeConge ts = t.typeSolde();
        if (ts != null) {
            SoldeService.Solde solde = soldes.calculer(a, ts, exercice);
            if (solde.acquis() + solde.report() == 0) {
                throw new ErreurMetier("SANS_DROIT", "L'agent n'a pas droit au " + ts.getLibelle().toLowerCase()
                        + " pour cet exercice (statut " + a.getStatutEmploi().name().toLowerCase() + ").");
            }
        }
        if (t.getPlafondJours() != null) {
            int deja = t.isPlafondParExercice()
                    ? demandes.joursDuType(a.getId(), t.getId(), exercice, List.of(StatutConge.EN_COURS, StatutConge.ACCORDEE)) - dejaCompte
                    : 0;
            if (deja + jours > t.getPlafondJours()) {
                throw new ErreurMetier("PLAFOND_DEPASSE", t.getLibelle() + " : " + t.getPlafondJours()
                        + " jours ouvrables au plus" + (t.isPlafondParExercice()
                        ? " par exercice (" + deja + " déjà demandés ou accordés)." : " par demande."));
            }
        }
    }

    /** Pas de congé qui commence avant aujourd'hui (Orelus, 16 déc. 2026). */
    private void verifierDateDebut(Saisie s) {
        LocalDate aujourdhui = droits.aujourdhui();
        if (s.dateDebut() != null && s.dateDebut().isBefore(aujourdhui)) {
            throw new ErreurMetier("DATE_PASSEE", "Un congé ne peut pas commencer à une date passée (vous avez choisi le "
                    + JOUR.format(s.dateDebut()) + "). Choisissez une date à partir du " + JOUR.format(aujourdhui) + ".");
        }
    }

    /**
     * Congé annuel : avant l'ouverture des jours du nouvel exercice, l'agent ne prend que ce qui lui
     * reste de l'exercice passé. Seuls comptent les jours ouvrables de la demande avant l'ouverture.
     */
    private void verifierOuverture(Agent a, TypeConge t, Saisie s, int exercice, int dejaCompte) {
        TypeConge ts = t.typeSolde();
        if (ts == null || !SoldeService.estAnnuel(ts)) {
            return;
        }
        SoldeService.Solde solde = soldes.calculer(a, ts, exercice);
        LocalDate ouverture = solde.ouverture();
        if (!s.dateDebut().isBefore(ouverture)) {
            return;
        }
        LocalDate finAvant = s.dateFin().isBefore(ouverture) ? s.dateFin() : ouverture.minusDays(1);
        int joursAvant = calendrier.joursOuvrables(s.dateDebut(), finAvant);
        int disponible = Math.max(0, solde.report() - solde.pris() - solde.enAttente() + dejaCompte);
        if (joursAvant > disponible && a.getStatutEmploi() == StatutEmploi.CONTRACTUEL) {
            throw new ErreurMetier("AVANT_OUVERTURE", "En tant qu'agent contractuel, vous avez droit au congé annuel "
                    + "à partir du troisième mois après la signature de votre contrat, soit le " + JOUR.format(ouverture)
                    + ". Votre demande commence le " + JOUR.format(s.dateDebut()) + " : commencez votre congé à partir du "
                    + JOUR.format(ouverture) + ". Les jours non pris d'un contrat précédent ne se reportent pas.");
        }
        if (joursAvant > disponible) {
            String precedent = calendrier.libelleExercice(exercice - 1);
            throw new ErreurMetier("AVANT_OUVERTURE", "Vos jours de congé annuel de l'exercice "
                    + calendrier.libelleExercice(exercice) + " ne sont utilisables qu'à partir du " + JOUR.format(ouverture)
                    + (a.getDateEntree() != null && ouverture.equals(a.getDateEntree().plusYears(1))
                            ? " (un an après votre entrée en service)" : " (date anniversaire de votre entrée en service)")
                    + ". Avant cette date, vous ne pouvez prendre que les jours qui vous restent de l'exercice " + precedent
                    + " : " + disponible + " jour(s). Votre demande en compte " + joursAvant + " avant le "
                    + JOUR.format(ouverture) + " : réduisez-la ou commencez votre congé à partir du " + JOUR.format(ouverture) + ".");
        }
    }

    private TypeConge type(Long typeId) {
        return types.findById(typeId == null ? -1L : typeId).filter(TypeConge::isActif)
                .orElseThrow(() -> new ErreurMetier("TYPE_INCONNU", "Type de congé inconnu."));
    }

    /** Contrôle les dates : présentes, dans le bon ordre et sur un an au plus. */
    private static void verifierPeriode(Saisie s) {
        if (s.dateDebut() == null || s.dateFin() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Les dates de début et de fin sont obligatoires.");
        }
        if (s.dateFin().isBefore(s.dateDebut())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La date de fin précède la date de début.");
        }
        if (s.dateFin().isAfter(s.dateDebut().plusYears(1))) {
            throw new ErreurMetier("PERIODE_TROP_LONGUE", "Une demande ne peut pas dépasser un an.");
        }
    }

    /**
     * Vrai si l'agent connecté peut voir la demande : il l'a saisie, elle le concerne, il traite une étape ou il
     * relève de la RH.
     */
    private boolean visible(DemandeConge d, UtilisateurConnecte moi) {
        if (d.getSaisiePar().equals(moi.id())) {
            return true;
        }
        Agent a = agents.findById(d.getAgentId()).orElse(null);
        if (a != null && DossierService.estLuiMeme(a, moi)) {
            return true;
        }
        for (EtapeCircuitConge e : circuit.findAllByOrderByOrdreAsc()) {
            if (cloisonnement.perimetre(e.getPermission()).couvre(cible(e, d))) {
                return true;
            }
        }
        return cloisonnement.perimetre(PermissionsRh.CONGE_CONTROLER).couvre(d.getDirectionId())
                || cloisonnement.perimetre(PermissionsRh.DOSSIER_LIRE).couvre(d.getDirectionId());
    }

    private void exigerVisible(DemandeConge d, UtilisateurConnecte moi) {
        if (!visible(d, moi)) {
            throw introuvable();
        }
    }

    /** Trace l'action dans le journal d'audit. */
    private void tracer(DemandeConge d, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION, resume)
                .entite("demande_conge", d.getId())
                .apres(Map.of("statut", d.getStatut().name()))
                .construire());
    }

    private static String join(String a, String b) {
        return a == null ? b : a + ". " + b;
    }

    private static DemandeConge charge(DemandeConge d) {
        d.getHistorique().size();
        d.getType().getLibelle();
        return d;
    }

    private static String lien(DemandeConge d) {
        return "/rh/conges/" + d.getId();
    }

    private static UtilisateurConnecte connecte() {
        return DossierService.connecte();
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Demande de congé introuvable.");
    }
}
