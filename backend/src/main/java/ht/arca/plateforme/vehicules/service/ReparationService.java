package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale;
import ht.arca.plateforme.rh.service.DecisionPapierService;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.rh.service.StockageFichiers;
import ht.arca.plateforme.vehicules.depot.DemandeReparationDepot;
import ht.arca.plateforme.vehicules.depot.FichierReparationDepot;
import ht.arca.plateforme.vehicules.depot.IncidentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.SignalementVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.VehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.CategorieFichierReparation;
import ht.arca.plateforme.vehicules.domaine.DemandeReparation;
import ht.arca.plateforme.vehicules.domaine.EntretienVehicule;
import ht.arca.plateforme.vehicules.domaine.FichierReparation;
import ht.arca.plateforme.vehicules.domaine.IncidentVehicule;
import ht.arca.plateforme.vehicules.domaine.NatureEtapeReparation;
import ht.arca.plateforme.vehicules.domaine.ParametresVehicules;
import ht.arca.plateforme.vehicules.domaine.PositionPneu;
import ht.arca.plateforme.vehicules.domaine.SignalementVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutReparation;
import ht.arca.plateforme.vehicules.domaine.StatutVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeRemplacement;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demandes de réparation (Orelus, 23 déc. 2026) : celui qui utilise le véhicule demande ; la logistique choisit le garage
 * et saisit le devis ; selon son montant, elle décide seule, ou le directeur dont elle relève (DAB) décide, puis le
 * DG, ou le DGA qui a sa signature. Au garage, la réparation devient un entretien du véhicule. Ni le directeur ni la Direction générale ne valident
 * leur propre demande, et personne ne revient sur la décision du DG.
 */
@Service
public class ReparationService {

    static final int FICHIERS_MAX = 20;

    static final List<StatutReparation> OUVERTES = Stream.of(StatutReparation.values()).filter(StatutReparation::ouverte).toList();

    private final DemandeReparationDepot depot;
    private final FichierReparationDepot pieces;
    private final FichiersJoints fichiers;
    private final IncidentVehiculeDepot incidents;
    private final SignalementVehiculeDepot problemes;
    private final SignalementService signalements;
    private final EntretienVehiculeService entretiens;
    private final VehiculeService vehicules;
    private final VehiculeDepot parVehicule;
    private final ParcService parc;
    private final DecisionDirectionGenerale directionGenerale;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final ConservationFactures factures;
    private final JournalAudit audit;
    private final Clock horloge;
    private final DecisionPapierService papiers;

    public ReparationService(DemandeReparationDepot depot, FichierReparationDepot pieces, FichiersJoints fichiers,
                             IncidentVehiculeDepot incidents, SignalementVehiculeDepot problemes, SignalementService signalements,
                             EntretienVehiculeService entretiens, VehiculeService vehicules, VehiculeDepot parVehicule, ParcService parc,
                             DecisionDirectionGenerale directionGenerale, DroitsService droits, NotificationService notifications,
                             ConservationFactures factures, JournalAudit audit, Clock horloge,
                             DecisionPapierService papiers) {
        this.papiers = papiers;
        this.depot = depot;
        this.pieces = pieces;
        this.fichiers = fichiers;
        this.incidents = incidents;
        this.problemes = problemes;
        this.signalements = signalements;
        this.entretiens = entretiens;
        this.vehicules = vehicules;
        this.parVehicule = parVehicule;
        this.parc = parc;
        this.directionGenerale = directionGenerale;
        this.droits = droits;
        this.notifications = notifications;
        this.factures = factures;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** {@code incidentId}, {@code signalementId} : ce que la réparation doit régler, s'il est déjà enregistré. */
    public record SaisieDemande(String probleme, Boolean immobilise, Long incidentId, Long signalementId, Integer version) {
    }

    public record SaisieDevis(String garage, String travaux, BigDecimal devis, Integer version) {
    }

    public record PieceChangee(TypeRemplacement type, PositionPneu position, String designation, Integer quantite) {
    }

    /** {@code cout} : tout ce que le garage facture, pièces comprises. */
    public record SaisieRetour(LocalDate dateFin, Integer kilometrage, String travaux, BigDecimal cout, List<PieceChangee> pieces,
                               Integer prochainKilometrage, LocalDate prochaineDate) {
    }

    /** Ce que l'agent connecté peut faire de la demande maintenant. */
    public record Actions(boolean modifier, boolean annuler, boolean chiffrer, boolean valider, boolean refuser, boolean reserver,
                          boolean leverReserve, boolean reviser, boolean demarrer, boolean terminer,
                          List<CategorieFichierReparation> joindre, DecisionPapierService.SignatairePapier papier) {

        public boolean decider() {
            return chiffrer || valider;
        }
    }

    public record Fichier(FichierReparation piece, Resource contenu) {
    }

    // Lecture ------------------------------------------------------------------------------------

    /** Toutes pour qui voit le parc et pour la Direction générale ; sinon les siennes et celles de ses véhicules. */
    @Transactional(readOnly = true)
    public List<DemandeReparation> visibles() {
        if (voitTout()) {
            return depot.findAllByOrderByDateDescIdDesc();
        }
        Map<Long, Boolean> utilises = new java.util.HashMap<>();
        return depot.findAllByOrderByDateDescIdDesc().stream()
                .filter(d -> d.getDemandeurId().equals(moi()) || utilises.computeIfAbsent(d.getVehiculeId(), signalements::utilise)).toList();
    }

    /** Donne la demande si l'utilisateur peut la voir ; sinon elle est dite introuvable. */
    @Transactional(readOnly = true)
    public DemandeReparation visible(Long id) {
        DemandeReparation d = depot.findById(id).orElseThrow(ReparationService::introuvable);
        if (!voitTout() && !d.getDemandeurId().equals(moi()) && !signalements.utilise(d.getVehiculeId())) {
            throw introuvable();
        }
        d.getEtapes().size();
        return d;
    }

    /** Demandes qui attendent une décision de l'agent connecté. */
    @Transactional(readOnly = true)
    public long aDecider() {
        return depot.findByStatutIn(OUVERTES).stream().filter(d -> {
            Actions a = actions(d);
            return a.valider() || a.chiffrer() && d.getStatut() == StatutReparation.DEMANDEE;
        }).count();
    }

    @Transactional(readOnly = true)
    public List<FichierReparation> fichiers(Collection<Long> demandes) {
        return demandes.isEmpty() ? List.of() : pieces.findByDemandeIdInOrderById(demandes);
    }

    /** Actions permises sur la demande, selon son état et le rôle de l'utilisateur. */
    @Transactional(readOnly = true)
    public Actions actions(DemandeReparation d) {
        StatutReparation s = d.getStatut();
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        boolean demandeur = d.getDemandeurId().equals(moi());
        boolean gere = parc.peutGerer();
        boolean finale = s == StatutReparation.A_VALIDER_DG;
        boolean valide = peutValider(d);
        boolean chiffre = gere && (s == StatutReparation.DEMANDEE || s == StatutReparation.A_VALIDER_DAB);
        return new Actions(demandeur && s == StatutReparation.DEMANDEE,
                (demandeur || gere) && s.enExamen() || gere && s == StatutReparation.VALIDEE && d.getDecideeA() == null,
                chiffre, valide, valide || gere && s == StatutReparation.DEMANDEE,
                finale && directionGenerale.peutReserver(u, PermissionsVehicules.REPARATION_DECIDER, d.getDemandeurId(), d.getReserveePar()),
                finale && directionGenerale.peutLeverReserve(u, d.getDemandeurId(), d.getReserveePar()),
                peutReviser(d), gere && s == StatutReparation.VALIDEE, gere && s == StatutReparation.EN_REPARATION,
                Stream.of(CategorieFichierReparation.values()).filter(c -> peutJoindre(d, c)).toList(),
                finale && gere ? papiers.interimaire(PermissionsVehicules.REPARATION_DECIDER, d.getDemandeurId(), d.getDate()).orElse(null) : null);
    }

    /** Véhicules pour lesquels l'agent connecté peut demander une réparation. */
    @Transactional(readOnly = true)
    public List<Vehicule> vehicules() {
        boolean gere = parc.peutGerer();
        return parVehicule.findByStatutNotOrderByImmatriculation(StatutVehicule.REFORME).stream()
                .filter(v -> gere || signalements.utilise(v.getId())).toList();
    }

    // Demande ------------------------------------------------------------------------------------

    /** Demande de réparation, par la logistique ou celui qui utilise le véhicule. */
    @Transactional
    public DemandeReparation demander(Long vehiculeId, SaisieDemande s) {
        boolean gere = parc.peutGerer();
        if (!gere && !signalements.utilise(vehiculeId)) {
            throw ErreurMetier.introuvable("Véhicule introuvable.");
        }
        // Une demande après l'autre : jamais deux ouvertes pour le même véhicule.
        parc.verrouillerReservations();
        Vehicule v = vehicules.enUsage(vehiculeId);
        depot.findFirstByVehiculeIdAndStatutIn(vehiculeId, OUVERTES).ifPresent(d -> {
            throw new ErreurMetier("DEMANDE_OUVERTE", "Ce véhicule a déjà une demande de réparation (n° " + d.getId() + ") : "
                    + d.getStatut().getLibelle().toLowerCase(java.util.Locale.ROOT) + ".");
        });
        ParametresVehicules p = parc.parametres();
        DemandeReparation d = new DemandeReparation(vehiculeId, moi(), droits.aujourdhui(), p.getReparationLimiteLogistique(),
                p.getReparationLimiteDab());
        d.decrire(Saisies.obligatoire(s.probleme(), 2000, "Problème"), Boolean.TRUE.equals(s.immobilise()));
        relier(d, s, gere);
        d.etape(NatureEtapeReparation.DEMANDE, moi(), horloge.instant(), null);
        d = depot.save(d);
        immobiliser(d, v);
        tracer(d, v, ActionAudit.CREATION, "Demande de réparation");
        avertir(parc.gestionnaires(), "REPARATION_A_EXAMINER", "Réparation demandée : " + v.getLibelle(), d.getProbleme(), d);
        return d;
    }

    /** Le demandeur corrige sa demande avant l'avis de la logistique. */
    @Transactional
    public DemandeReparation modifier(Long id, SaisieDemande s) {
        DemandeReparation d = verrouiller(id);
        Saisies.verifierVersion(DemandeReparation.class, d.getVersion(), s.version());
        exiger(actions(d).modifier(), d, "Le demandeur ne change sa demande qu'avant l'avis de la logistique.");
        d.decrire(Saisies.obligatoire(s.probleme(), 2000, "Problème"), Boolean.TRUE.equals(s.immobilise()));
        d.etape(NatureEtapeReparation.MODIFICATION, moi(), horloge.instant(), null);
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        immobiliser(d, v);
        tracer(d, v, ActionAudit.MODIFICATION, "Modification de la demande de réparation");
        return depot.saveAndFlush(d);
    }

    /** Annule la demande et prévient le demandeur et la logistique. */
    @Transactional
    public DemandeReparation annuler(Long id, String motif) {
        DemandeReparation d = verrouiller(id);
        exiger(actions(d).annuler(), d, "Cette demande ne peut plus être annulée.");
        String m = Saisies.obligatoire(motif, 1000, "Motif");
        clore(d, StatutReparation.ANNULEE, NatureEtapeReparation.ANNULATION, m);
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        tracer(d, v, ActionAudit.ANNULATION, "Annulation de la demande de réparation");
        avertir(Stream.concat(Stream.of(d.getDemandeurId()), parc.gestionnaires().stream()).distinct().toList(), "REPARATION_ANNULEE",
                "Demande de réparation annulée : " + v.getLibelle(), "Motif : " + m, d);
        return depot.saveAndFlush(d);
    }

    // Avis de la logistique ----------------------------------------------------------------------

    /** Le devis dit qui décide. Il se corrige tant que le directeur n'a pas répondu. */
    @Transactional
    public DemandeReparation chiffrer(Long id, SaisieDevis s) {
        DemandeReparation d = verrouiller(id);
        Saisies.verifierVersion(DemandeReparation.class, d.getVersion(), s.version());
        parc.exigerGestion();
        exiger(actions(d).chiffrer(), d, "Le devis ne change plus après une décision.");
        d.evaluer(Saisies.obligatoire(s.garage(), 150, "Garage"), Saisies.obligatoire(s.travaux(), 2000, "Travaux à faire"),
                Saisies.montant(Saisies.present(s.devis(), "Montant du devis"), "Montant du devis"));
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        d.etape(NatureEtapeReparation.DEVIS, moi(), horloge.instant(), d.getGarage() + ", " + montant(d.getDevis()));
        if (d.logistiqueSuffit()) {
            accorder(d, v, NatureEtapeReparation.ACCORD_LOGISTIQUE, null);
        } else {
            // Un directeur ne valide pas sa propre demande : elle va à la Direction générale.
            List<Long> directeurs = droits.titulaires(PermissionsVehicules.DEMANDE_VALIDER, parc.parametres().getServiceGestionnaireId())
                    .stream().filter(c -> !c.equals(d.getDemandeurId())).toList();
            if (directeurs.isEmpty()) {
                transmettreALaDirectionGenerale(d, v);
            } else {
                d.setStatut(StatutReparation.A_VALIDER_DAB);
                avertir(directeurs, "REPARATION_A_VALIDER", "Réparation à valider : " + v.getLibelle(), resume(d), d);
            }
        }
        tracer(d, v, ActionAudit.MODIFICATION, "Devis de " + montant(d.getDevis()) + ", demande de réparation");
        return depot.saveAndFlush(d);
    }

    // Décisions ----------------------------------------------------------------------------------

    /**
     * Accord du directeur ou de la Direction générale ; au-delà de la limite du directeur, la demande monte à la DG.
     */
    @Transactional
    public DemandeReparation valider(Long id, String commentaire) {
        DemandeReparation d = verrouiller(id);
        exigerDecision(d);
        String c = Saisies.texte(commentaire, 1000, "Commentaire");
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        if (d.getStatut() == StatutReparation.A_VALIDER_DG) {
            trancher(d, v, true, c, titre());
        } else if (d.exigeLaDirectionGenerale()) {
            d.etape(NatureEtapeReparation.ACCORD_DAB, moi(), horloge.instant(), c);
            transmettreALaDirectionGenerale(d, v);
        } else {
            accorder(d, v, NatureEtapeReparation.ACCORD_DAB, c);
        }
        tracer(d, v, ActionAudit.MODIFICATION, "Accord, demande de réparation");
        return depot.saveAndFlush(d);
    }

    /** Refuse la demande avec un motif. */
    @Transactional
    public DemandeReparation refuser(Long id, String motif) {
        DemandeReparation d = verrouiller(id);
        if (d.getStatut() == StatutReparation.DEMANDEE) {
            parc.exigerGestion();
        } else {
            exigerDecision(d);
        }
        String m = Saisies.obligatoire(motif, 1000, "Motif du refus");
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        boolean finale = d.getStatut() == StatutReparation.A_VALIDER_DG;
        if (finale) {
            trancher(d, v, false, m, titre());
        } else {
            refuser(d, v, NatureEtapeReparation.REFUS, m);
        }
        tracer(d, v, ActionAudit.MODIFICATION, "Refus, demande de réparation");
        return depot.saveAndFlush(d);
    }

    /** La logistique enregistre la décision que l'intérimaire extérieur du DG a signée sur papier (Orelus, 29 déc. 2026). */
    @Transactional
    public DemandeReparation enregistrerDecisionPapier(Long id, boolean accorder, String motif, DecisionPapierService.Document document) {
        DemandeReparation d = verrouiller(id);
        if (actions(d).papier() == null) {
            throw DecisionPapierService.impossible();
        }
        String m = accorder ? Saisies.texte(motif, 1000, "Commentaire") : Saisies.obligatoire(motif, 1000, "Motif du refus");
        papiers.enregistrer(Module.VEHICULES, DecisionPapier.Objet.REPARATION, id, d.getDate(), document);
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        trancher(d, v, accorder, m, Titre.INTERIM);
        tracer(d, v, ActionAudit.MODIFICATION, (accorder ? "Accord" : "Refus") + " de l'intérimaire du DG, demande de réparation");
        return depot.saveAndFlush(d);
    }

    /** Le document signé, pour qui voit la demande. */
    @Transactional(readOnly = true)
    public DecisionPapierService.Fichier decisionPapier(Long id) {
        return papiers.ouvrir(DecisionPapier.Objet.REPARATION, id, visible(id).getDecideeA());
    }

    /** Applique la décision finale, celle du DG ou de qui signe à sa place. */
    private void trancher(DemandeReparation d, Vehicule v, boolean accorder, String texte, Titre titre) {
        d.setDecideeA(titre.name());
        if (accorder) {
            accorder(d, v, NatureEtapeReparation.ACCORD_DG, texte);
        } else {
            refuser(d, v, NatureEtapeReparation.REFUS, texte);
        }
        annoncerLaDecision(d, v, accorder ? "accordée" : "refusée");
    }

    /** Le DG se réserve la décision, ou laisse aussi signer le DGA qui a sa délégation. */
    @Transactional
    public DemandeReparation reserver(Long id, boolean reserver) {
        DemandeReparation d = verrouiller(id);
        Actions a = actions(d);
        if (!(reserver ? a.reserver() : a.leverReserve())) {
            throw ErreurMetier.interdit("Seul le DG se réserve une demande ou la rend, jamais la sienne.");
        }
        d.setReserveePar(reserver ? moi() : null);
        d.etape(reserver ? NatureEtapeReparation.RESERVE : NatureEtapeReparation.FIN_RESERVE, moi(), horloge.instant(), null);
        tracer(d, vehicules.trouver(d.getVehiculeId()), ActionAudit.MODIFICATION,
                reserver ? "Décision réservée au DG, demande de réparation" : "Réserve du DG levée, demande de réparation");
        return depot.saveAndFlush(d);
    }

    /** Le DG inverse la décision du DGA, avec un motif écrit, avant que le véhicule n'entre au garage. */
    @Transactional
    public DemandeReparation reviser(Long id, String motif) {
        parc.verrouillerReservations();
        DemandeReparation d = verrouiller(id);
        if (!peutReviser(d)) {
            throw ErreurMetier.interdit("Seul le DG revient sur une décision du DGA, avant l'entrée au garage.");
        }
        String m = Saisies.obligatoire(motif, 1000, "Motif");
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        d.setDecideeA(Titre.DG.name());
        boolean accorde = d.getStatut() == StatutReparation.REFUSEE;
        if (accorde) {
            if (depot.findFirstByVehiculeIdAndStatutIn(v.getId(), OUVERTES).isPresent()) {
                throw new ErreurMetier("DEMANDE_OUVERTE", "Ce véhicule a depuis une autre demande de réparation ouverte.");
            }
            accorder(d, v, NatureEtapeReparation.REVISION, m);
        } else {
            refuser(d, v, NatureEtapeReparation.REVISION, m);
        }
        annoncerLaDecision(d, v, accorde ? "accordée" : "refusée");
        tracer(d, v, ActionAudit.MODIFICATION, "Décision du DGA revue par le DG, demande de réparation");
        return depot.saveAndFlush(d);
    }

    // Garage -------------------------------------------------------------------------------------

    /** Le véhicule entre au garage : il n'est plus disponible pour une mission. */
    @Transactional
    public DemandeReparation demarrer(Long id, LocalDate sortiePrevue) {
        parc.exigerGestion();
        parc.verrouillerReservations();
        DemandeReparation d = verrouiller(id);
        exiger(actions(d).demarrer(), d, "Cette réparation n'est pas accordée ou a déjà commencé.");
        EntretienVehicule e = entretiens.ouvrir(d.getVehiculeId(), new EntretienVehiculeService.SaisieEntretien(TypeEntretien.REPARATION,
                droits.aujourdhui(), sortiePrevue, d.getGarage(), d.getTravaux(), true, null));
        d.entrerAuGarage(e.getId());
        incident(d).ifPresent(i -> i.setEntretienId(e.getId()));
        d.etape(NatureEtapeReparation.ENTREE_GARAGE, moi(), horloge.instant(), d.getGarage());
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        tracer(d, v, ActionAudit.MODIFICATION, "Entrée au garage, demande de réparation");
        avertir(List.of(d.getDemandeurId()), "REPARATION_COMMENCEE", "Véhicule au garage : " + v.getLibelle(), d.getGarage() + ".", d);
        return depot.saveAndFlush(d);
    }

    /** Travaux faits, pièces changées et coût réel ; un signalement relié est réglé en même temps. */
    @Transactional
    public DemandeReparation terminer(Long id, SaisieRetour s) {
        parc.exigerGestion();
        DemandeReparation d = verrouiller(id);
        exiger(actions(d).terminer(), d, "Ce véhicule n'est pas au garage pour cette demande.");
        BigDecimal cout = Saisies.montant(Saisies.present(s.cout(), "Coût réel"), "Coût réel");
        String travaux = Saisies.obligatoire(s.travaux(), 2000, "Travaux faits");
        EntretienVehicule e = entretiens.sortir(d.getEntretienId(), new EntretienVehiculeService.SaisieFin(s.dateFin(), s.kilometrage(), travaux,
                cout, s.prochainKilometrage(), s.prochaineDate()));
        for (PieceChangee p : s.pieces() == null ? List.<PieceChangee>of() : s.pieces()) {
            // Sans coût : il est déjà dans celui de la réparation.
            entretiens.ajouterRemplacement(d.getVehiculeId(), new EntretienVehiculeService.SaisieRemplacement(p.type(), p.position(),
                    e.getDateFin(), e.getKilometrage(), "Réparation n° " + id, d.getGarage(), null, null, null, null, p.designation(), p.quantite()));
        }
        Vehicule v = vehicules.trouver(d.getVehiculeId());
        boolean depasse = cout.compareTo(d.getDevis()) > 0;
        clore(d, StatutReparation.TERMINEE, NatureEtapeReparation.RETOUR,
                montant(cout) + (depasse ? ", soit " + montant(cout.subtract(d.getDevis())) + " de plus que le devis" : ""));
        if (d.getSignalementId() != null) {
            problemes.findById(d.getSignalementId()).filter(p -> p.getTraiteLe() == null)
                    .ifPresent(p -> signalements.traiter(p.getId(), couper("Réparé : " + travaux, 500)));
        }
        tracer(d, v, ActionAudit.MODIFICATION, "Retour du garage, demande de réparation");
        avertir(List.of(d.getDemandeurId()), "REPARATION_TERMINEE", "Réparation terminée : " + v.getLibelle(),
                v.getStatut() == StatutVehicule.EN_SERVICE ? "Le véhicule est de nouveau disponible." : "Le véhicule reste hors service.", d);
        if (depasse) {
            avertir(Stream.concat(droits.titulaires(PermissionsVehicules.DEMANDE_VALIDER, parc.parametres().getServiceGestionnaireId()).stream(),
                            d.getDecideeA() == null ? Stream.empty() : directionGenerale.decideurs(PermissionsVehicules.REPARATION_DECIDER, d.getDemandeurId()).stream()).distinct().toList(),
                    "REPARATION_DEPASSE_DEVIS", "Réparation plus chère que le devis : " + v.getLibelle(),
                    "Devis : " + montant(d.getDevis()) + ". Coût réel : " + montant(cout) + ".", d);
        }
        return depot.saveAndFlush(d);
    }

    // Fichiers -----------------------------------------------------------------------------------

    /** Ajoute une photo, un devis ou une facture, selon l'étape. */
    @Transactional
    public FichierReparation joindre(Long id, CategorieFichierReparation categorie, String nom, String typeMime, InputStream contenu) {
        DemandeReparation d = visible(id);
        if (!peutJoindre(d, Saisies.present(categorie, "Genre de fichier"))) {
            throw new ErreurMetier("FICHIER_IMPOSSIBLE", "Ce fichier ne peut pas être ajouté à cette étape, ou pas par vous.");
        }
        if (pieces.countByDemandeId(id) >= FICHIERS_MAX) {
            throw new ErreurMetier("TROP_DE_FICHIERS", FICHIERS_MAX + " fichiers au plus par demande.");
        }
        StockageFichiers.Ecrit e = fichiers.ecrire(d.getVehiculeId(), typeMime, contenu);
        FichierReparation f = pieces.save(new FichierReparation(id, categorie, FichiersJoints.nettoyer(nom, "fichier"), typeMime, e.taille(),
                e.empreinte(), e.chemin()));
        tracer(d, vehicules.trouver(d.getVehiculeId()), ActionAudit.MODIFICATION, libelle(categorie) + " joint(e) à la demande de réparation");
        return f;
    }

    @Transactional(readOnly = true)
    public Fichier ouvrir(Long id, Long fichierId) {
        visible(id);
        FichierReparation f = piece(id, fichierId);
        return new Fichier(f, fichiers.lire(f));
    }

    /** Retire un fichier, tant que l'étape le permet ; une facture ne se retire que le jour de son ajout. */
    @Transactional
    public void retirer(Long id, Long fichierId) {
        DemandeReparation d = visible(id);
        FichierReparation f = piece(id, fichierId);
        if (!peutJoindre(d, f.getCategorie())) {
            throw new ErreurMetier("FICHIER_IMPOSSIBLE", "Ce fichier ne peut plus être retiré, ou pas par vous.");
        }
        // Les photos et devis se retirent tant que l'étape le permet ; une facture, seulement le jour même.
        if (f.getCategorie() == CategorieFichierReparation.FACTURE) {
            factures.exigerRetirable(f);
        }
        pieces.delete(f);
        fichiers.supprimer(List.of(f));
        tracer(d, vehicules.trouver(d.getVehiculeId()), ActionAudit.MODIFICATION, libelle(f.getCategorie()) + " retiré(e) de la demande de réparation");
    }

    /** Un devis ne change plus une fois soumis à décision par le directeur ; la facture vient avec le retour. */
    private boolean peutJoindre(DemandeReparation d, CategorieFichierReparation c) {
        boolean gere = parc.peutGerer();
        return switch (c) {
            case PHOTO -> d.getStatut().enExamen() && (gere || d.getDemandeurId().equals(moi()));
            case DEVIS -> gere && (d.getStatut() == StatutReparation.DEMANDEE || d.getStatut() == StatutReparation.A_VALIDER_DAB
                    || d.getStatut() == StatutReparation.VALIDEE && d.logistiqueSuffit());
            case FACTURE -> gere && (d.getStatut() == StatutReparation.EN_REPARATION || d.getStatut() == StatutReparation.TERMINEE);
        };
    }

    /** Genre du fichier, en clair. */
    private static String libelle(CategorieFichierReparation c) {
        return switch (c) {
            case PHOTO -> "Photo";
            case DEVIS -> "Devis";
            case FACTURE -> "Facture";
        };
    }

    // Outils -------------------------------------------------------------------------------------

    private boolean voitTout() {
        return parc.peutConsulter() || directionGenerale.titre(CloisonnementService.utilisateurCourant(), PermissionsVehicules.REPARATION_DECIDER).isPresent();
    }

    /** Dit si l'utilisateur peut décider à cette étape. */
    private boolean peutValider(DemandeReparation d) {
        return switch (d.getStatut()) {
            case A_VALIDER_DAB -> !d.getDemandeurId().equals(moi()) && parc.donneValidationFinale();
            case A_VALIDER_DG -> directionGenerale.peutDecider(CloisonnementService.utilisateurCourant(), PermissionsVehicules.REPARATION_DECIDER, d.getDemandeurId(), d.getReserveePar());
            default -> false;
        };
    }

    private boolean peutReviser(DemandeReparation d) {
        return (d.getStatut() == StatutReparation.VALIDEE || d.getStatut() == StatutReparation.REFUSEE) && Titre.DGA.name().equals(d.getDecideeA())
                && directionGenerale.peutReviser(CloisonnementService.utilisateurCourant(), d.getDemandeurId(), Titre.DGA);
    }

    /** Refuse la décision, en disant pourquoi. */
    private void exigerDecision(DemandeReparation d) {
        if (d.getStatut() != StatutReparation.A_VALIDER_DAB && d.getStatut() != StatutReparation.A_VALIDER_DG) {
            throw new ErreurMetier("DEJA_TRAITEE", "Cette demande n'attend pas de décision.");
        }
        if (d.getDemandeurId().equals(moi())) {
            throw ErreurMetier.interdit("Personne ne valide sa propre demande.");
        }
        if (!peutValider(d)) {
            throw ErreurMetier.interdit(d.getReserveePar() != null ? "Le DG s'est réservé cette demande." : "Ce n'est pas à vous de décider.");
        }
    }

    private static void exiger(boolean permis, DemandeReparation d, String message) {
        if (!permis) {
            throw new ErreurMetier("ETAPE_IMPOSSIBLE", message + " Elle est : " + d.getStatut().getLibelle().toLowerCase(java.util.Locale.ROOT) + ".");
        }
    }

    private void transmettreALaDirectionGenerale(DemandeReparation d, Vehicule v) {
        d.setStatut(StatutReparation.A_VALIDER_DG);
        avertir(directionGenerale.decideurs(PermissionsVehicules.REPARATION_DECIDER, d.getDemandeurId()), "REPARATION_A_VALIDER", "Réparation à valider : " + v.getLibelle(), resume(d), d);
    }

    /** Note l'accord et prévient le demandeur et la logistique. */
    private void accorder(DemandeReparation d, Vehicule v, NatureEtapeReparation nature, String commentaire) {
        d.setStatut(StatutReparation.VALIDEE);
        d.etape(nature, moi(), horloge.instant(), commentaire);
        avertir(Stream.concat(Stream.of(d.getDemandeurId()), parc.gestionnaires().stream()).distinct().toList(), "REPARATION_ACCORDEE",
                "Réparation accordée : " + v.getLibelle(), resume(d), d);
    }

    private void refuser(DemandeReparation d, Vehicule v, NatureEtapeReparation nature, String motif) {
        clore(d, StatutReparation.REFUSEE, nature, motif);
        avertir(Stream.concat(Stream.of(d.getDemandeurId()), parc.gestionnaires().stream()).distinct().toList(), "REPARATION_REFUSEE",
                "Réparation refusée : " + v.getLibelle(), "Motif : " + motif, d);
    }

    /** Le DG et le DGA savent l'un ce que l'autre a décidé. */
    private void annoncerLaDecision(DemandeReparation d, Vehicule v, String mot) {
        avertir(directionGenerale.autresDecideurs(PermissionsVehicules.REPARATION_DECIDER, d.getDemandeurId(), moi()), "REPARATION_DECIDEE", "Réparation " + mot + " : " + v.getLibelle(),
                Titre.decisionPrise(d.getDecideeA()) + ".", d);
    }

    private void clore(DemandeReparation d, StatutReparation statut, NatureEtapeReparation nature, String commentaire) {
        d.setStatut(statut);
        d.etape(nature, moi(), horloge.instant(), commentaire);
    }

    /** Seule la logistique relie : elle seule voit les signalements et les accidents du véhicule. */
    private void relier(DemandeReparation d, SaisieDemande s, boolean gere) {
        if (s.incidentId() == null && s.signalementId() == null) {
            return;
        }
        if (!gere) {
            throw ErreurMetier.interdit("Seul le gestionnaire du parc peut faire cette action.");
        }
        if (s.incidentId() != null) {
            IncidentVehicule i = incidents.findById(s.incidentId()).filter(x -> x.getVehiculeId().equals(d.getVehiculeId()))
                    .orElseThrow(() -> ErreurMetier.introuvable("Accident ou panne introuvable."));
            if (i.getClosLe() != null || i.getEntretienId() != null) {
                throw new ErreurMetier("REPARATION_EXISTANTE", "Ce dossier est clos ou sa réparation est déjà enregistrée.");
            }
        }
        if (s.signalementId() != null) {
            SignalementVehicule p = problemes.findById(s.signalementId()).filter(x -> x.getVehiculeId().equals(d.getVehiculeId()))
                    .orElseThrow(() -> ErreurMetier.introuvable("Signalement introuvable."));
            if (p.getTraiteLe() != null) {
                throw new ErreurMetier("DEJA_TRAITE", "Ce signalement est déjà traité.");
            }
        }
        d.relier(s.incidentId(), s.signalementId());
    }

    private java.util.Optional<IncidentVehicule> incident(DemandeReparation d) {
        return d.getIncidentId() == null ? java.util.Optional.empty() : incidents.findById(d.getIncidentId());
    }

    private void immobiliser(DemandeReparation d, Vehicule v) {
        if (d.isImmobilise() && v.getStatut() == StatutVehicule.EN_SERVICE) {
            v.mettreHorsService(droits.aujourdhui(), "En attente de réparation, demande n° " + d.getId(), false);
        }
    }

    private DemandeReparation verrouiller(Long id) {
        visible(id);
        return depot.verrouiller(id).orElseThrow(ReparationService::introuvable);
    }

    private FichierReparation piece(Long id, Long fichierId) {
        return pieces.findById(fichierId).filter(f -> f.getDemandeId().equals(id))
                .orElseThrow(() -> ErreurMetier.introuvable("Fichier introuvable."));
    }

    private Titre titre() {
        return directionGenerale.titre(CloisonnementService.utilisateurCourant(), PermissionsVehicules.REPARATION_DECIDER).orElseThrow();
    }

    private void avertir(Collection<Long> comptes, String type, String titre, String message, DemandeReparation d) {
        notifications.notifierTous(comptes.stream().filter(c -> !Objects.equals(c, moi())).toList(), Module.VEHICULES, type, titre, message,
                "/vehicules/reparations/" + d.getId());
    }

    private void tracer(DemandeReparation d, Vehicule v, ActionAudit action, String resume) {
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, action, resume + " n° " + d.getId() + " : " + v.getLibelle())
                .entite("demande_reparation", d.getId()).apres(Map.of("statut", d.getStatut().name())).construire());
    }

    private static String resume(DemandeReparation d) {
        return couper(d.getTravaux(), 300) + " " + d.getGarage() + ", devis de " + montant(d.getDevis()) + ".";
    }

    static String montant(BigDecimal m) {
        return String.format(java.util.Locale.FRENCH, m.stripTrailingZeros().scale() > 0 ? "%,.2f" : "%,.0f", m) + " HTG";
    }

    private static String couper(String t, int max) {
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }

    private static Long moi() {
        return CloisonnementService.utilisateurCourant().id();
    }

    private static ErreurMetier introuvable() {
        return ErreurMetier.introuvable("Demande introuvable.");
    }
}
