package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.DemandePosteDepot;
import ht.arca.plateforme.rh.depot.PostePrevuDepot;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DecisionPapier;
import ht.arca.plateforme.rh.domaine.DemandePoste;
import ht.arca.plateforme.rh.domaine.EtatDemandePoste;
import ht.arca.plateforme.rh.domaine.NatureDemandePoste;
import ht.arca.plateforme.rh.domaine.PostePrevu;
import ht.arca.plateforme.rh.domaine.Recrutement;
import ht.arca.plateforme.rh.service.DecisionDirectionGenerale.Titre;
import ht.arca.plateforme.rh.service.PostesService.Occupant;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demandes de poste, circuit accepté par Orelus le 29 déc. 2026 : la direction demande de pourvoir ou de créer un poste ;
 * la RH vérifie qu'il est prévu et vacant, et propose un recrutement interne ou externe ; le DG décide
 * ({@link DecisionDirectionGenerale}) ; la RH enregistre la personne retenue.
 *
 * <p>Le décret du 17 mai 2005 ajoute la disponibilité budgétaire (art. 56) et la communication du besoin à l'OMRH
 * (art. 55), que l'arrêté du 2 avril 2013 (art. 14) place avant le recrutement : elle est exigée pour un recrutement
 * externe.
 */
@Service
public class DemandePosteService {

    private static final String PAGE = "/rh/postes?vue=demandes";

    private final DemandePosteDepot demandes;
    private final PostePrevuDepot postesPrevus;
    private final PostesService postes;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;
    private final TitulairesRequetes titulaires;
    private final DecisionDirectionGenerale directionGenerale;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;
    private final DecisionPapierService papiers;

    public DemandePosteService(DemandePosteDepot demandes, PostePrevuDepot postesPrevus, PostesService postes,
                               DirectionDepot directions, CloisonnementService cloisonnement, TitulairesRequetes titulaires,
                               DecisionDirectionGenerale directionGenerale, NotificationService notifications,
                               JournalAudit audit, Clock horloge,
                               DecisionPapierService papiers) {
        this.papiers = papiers;
        this.demandes = demandes;
        this.postesPrevus = postesPrevus;
        this.postes = postes;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
        this.titulaires = titulaires;
        this.directionGenerale = directionGenerale;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** {@code postePrevuId} pour pourvoir ; {@code directionId} et {@code intitule} pour créer. */
    public record Saisie(NatureDemandePoste nature, Long postePrevuId, Long directionId, String intitule, Integer nombre,
                         String motif, String profil) {
    }

    public record Verification(boolean accepter, Recrutement recrutement, Boolean budgetPrevu, String avis) {
    }

    /** Ce que la personne connectée peut faire de la demande : l'interface n'affiche que ces boutons. */
    public record Actions(boolean modifier, boolean verifier, boolean decider, boolean reserver, boolean leverReserve,
                          boolean reviser, boolean transmettre, boolean pourvoir,
                          DecisionPapierService.SignatairePapier papier) {
    }

    // Lecture -------------------------------------------------------------------------------------

    /** Demandes visibles, la plus récente d'abord. */
    @Transactional(readOnly = true)
    public List<DemandePoste> lister() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.POSTE_CONSULTER);
        return demandes.findAllByOrderByIdDesc().stream().filter(d -> p.couvre(d.getDirectionId())).toList();
    }

    @Transactional(readOnly = true)
    public Actions actions(DemandePoste d) {
        UtilisateurConnecte moi = DossierService.connecte();
        boolean verifiee = d.getEtat() == EtatDemandePoste.VERIFIEE;
        boolean rh = peut(PermissionsRh.POSTE_VERIFIER, d);
        boolean dg = peut(PermissionsRh.POSTE_DECIDER, d);
        boolean accordee = d.getEtat() == EtatDemandePoste.ACCORDEE;
        return new Actions(
                d.getEtat() == EtatDemandePoste.DEMANDEE && moi.id().equals(d.getDemandeePar()),
                d.getEtat() == EtatDemandePoste.DEMANDEE && rh,
                verifiee && dg && directionGenerale.peutDecider(moi, PermissionsRh.POSTE_DECIDER, d.getDemandeePar(), d.getReservePar()),
                verifiee && dg && directionGenerale.peutReserver(moi, PermissionsRh.POSTE_DECIDER, d.getDemandeePar(), d.getReservePar()),
                verifiee && dg && directionGenerale.peutLeverReserve(moi, d.getDemandeePar(), d.getReservePar()),
                dg && revisable(d, moi),
                accordee && rh,
                accordee && rh && (d.getRecrutement() == Recrutement.INTERNE || d.getOmrhLe() != null),
                verifiee && rh ? papiers.interimaire(PermissionsRh.POSTE_DECIDER, d.getDemandeePar(), d.getCreeLe()).orElse(null) : null);
    }

    /** Une décision du DGA se revoit tant que personne n'est encore retenu. */
    private boolean revisable(DemandePoste d, UtilisateurConnecte moi) {
        return Titre.DGA.name().equals(d.getDecideA()) && d.getAgents().isEmpty()
                && directionGenerale.peutReviser(moi, d.getDemandeePar(), Titre.DGA);
    }

    /** Entités pour lesquelles la personne connectée peut demander un poste. */
    @Transactional(readOnly = true)
    public List<Direction> entites() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.POSTE_DEMANDER);
        return directions.findAll().stream()
                .filter(d -> d.isActif() && d.getType().accueilleDesComptes() && p.couvre(d.getId())).toList();
    }

    // La direction ----------------------------------------------------------------------------------

    @Transactional
    public DemandePoste demander(Saisie s) {
        DemandePoste d = new DemandePoste(DossierService.connecte().id());
        remplir(d, s);
        demandes.saveAndFlush(d);
        tracer(ActionAudit.CREATION, "Demande de poste : ", d);
        notifications.notifierTous(rh(d), Module.RH, "POSTE_DEMANDE", "Demande de poste : " + d.getIntitule(),
                entite(d) + (d.getNature() == NatureDemandePoste.CREER ? " demande de créer un poste."
                        : " demande de pourvoir un poste.") + " À vérifier par la RH.", PAGE);
        return d;
    }

    /** Le demandeur corrige sa demande tant que la RH n'a pas répondu. */
    @Transactional
    public DemandePoste modifier(Long id, Saisie s, Integer version) {
        DemandePoste d = aSoi(id);
        Textes.verifierVersion(DemandePoste.class, d.getVersion(), version);
        remplir(d, s);
        demandes.flush();
        tracer(ActionAudit.MODIFICATION, "Demande de poste modifiée : ", d);
        return d;
    }

    /** Le demandeur retire sa demande tant que la RH n'a pas répondu. */
    @Transactional
    public void retirer(Long id) {
        DemandePoste d = aSoi(id);
        demandes.delete(d);
        tracer(ActionAudit.ANNULATION, "Demande de poste retirée : ", d);
    }

    private DemandePoste aSoi(Long id) {
        DemandePoste d = visible(id);
        if (!DossierService.connecte().id().equals(d.getDemandeePar())) {
            throw ErreurMetier.interdit("Seul le demandeur modifie ou retire sa demande.");
        }
        exigerEtat(d, EtatDemandePoste.DEMANDEE, "La RH a déjà répondu à cette demande.");
        return d;
    }

    private void remplir(DemandePoste d, Saisie s) {
        if (s.nature() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Précisez s'il faut pourvoir un poste ou en créer un.");
        }
        if (s.nombre() == null || s.nombre() < 1 || s.nombre() > 99) {
            throw new ErreurMetier("NOMBRE_INVALIDE", "Nombre de places demandées : de 1 à 99.");
        }
        String motif = PostesService.texte(s.motif(), "Motif", 1000);
        String profil = PostesService.texte(s.profil(), "Profil recherché", 1000);
        if (motif == null || profil == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Indiquez le motif de la demande et le profil recherché.");
        }
        if (s.nature() == NatureDemandePoste.POURVOIR) {
            PostePrevu p = s.postePrevuId() == null ? null : postesPrevus.findById(s.postePrevuId())
                    .filter(x -> cloisonnement.perimetre(PermissionsRh.POSTE_DEMANDER).couvre(x.getDirectionId())).orElse(null);
            if (p == null) {
                throw new ErreurMetier("POSTE_INCONNU", "Choisissez un poste prévu dans votre direction.");
            }
            exigerPlaces(p.getId(), d.getId(), s.nombre());
            d.decrire(s.nature(), p.getDirectionId(), p.getId(), p.getIntitule(), s.nombre(), motif, profil);
            return;
        }
        Direction e = s.directionId() == null ? null : directions.findById(s.directionId()).filter(Direction::isActif)
                .filter(x -> x.getType().accueilleDesComptes())
                .filter(x -> cloisonnement.perimetre(PermissionsRh.POSTE_DEMANDER).couvre(x.getId())).orElse(null);
        if (e == null) {
            throw new ErreurMetier("DIRECTION_INCONNUE", "Choisissez une entité de votre direction.");
        }
        d.decrire(s.nature(), e.getId(), null, PostesService.intitule(s.intitule()), s.nombre(), motif, profil);
    }

    /** Un poste ne se pourvoit que s'il est vacant, ou s'il se libère bientôt. */
    private void exigerPlaces(Long posteId, Long saufDemandeId, int nombre) {
        int libres = Math.max(0, postes.disponibles(posteId, saufDemandeId));
        if (libres < nombre) {
            throw new ErreurMetier("POSTE_NON_VACANT", (libres == 0 ? "Aucune place vacante à pourvoir pour ce poste"
                    : "Places encore à pourvoir pour ce poste : " + libres)
                    + ", demandes en cours déduites. Pour une place de plus, demandez une création de poste.");
        }
    }

    // La RH -----------------------------------------------------------------------------------------

    /** La RH vérifie que le poste est prévu et vacant, dit si l'argent est prévu et propose le recrutement ; ou refuse. */
    @Transactional
    public void verifier(Long id, Verification v) {
        DemandePoste d = visible(id);
        exiger(PermissionsRh.POSTE_VERIFIER, d, "La vérification revient au DRH ou à un chef de service RH.");
        exigerEtat(d, EtatDemandePoste.DEMANDEE, "Cette demande a déjà été vérifiée.");
        Long moi = DossierService.connecte().id();
        if (!v.accepter()) {
            d.refuserParRh(moi, horloge.instant(), motif(v.avis()));
            demandes.flush();
            tracer(ActionAudit.MODIFICATION, "Demande de poste refusée par la RH : ", d);
            prevenirDemandeur(d, "Demande de poste refusée : ", "Motif de la RH : " + d.getMotifRefus());
            return;
        }
        if (v.recrutement() == null || v.budgetPrevu() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE",
                    "Proposez un recrutement interne ou externe, et dites si l'argent est prévu au budget.");
        }
        if (d.getNature() == NatureDemandePoste.POURVOIR) {
            exigerPlaces(d.getPostePrevuId(), d.getId(), d.getNombre());
        }
        d.verifier(moi, horloge.instant(), v.recrutement(), v.budgetPrevu(), PostesService.texte(v.avis(), "Avis", 500));
        demandes.flush();
        tracer(ActionAudit.MODIFICATION, "Demande de poste vérifiée par la RH : ", d);
        notifications.notifierTous(directionGenerale.decideurs(PermissionsRh.POSTE_DECIDER, d.getDemandeePar()), Module.RH, "POSTE_A_DECIDER",
                "Demande de poste à décider : " + d.getIntitule(),
                entite(d) + ". La RH propose un recrutement "
                        + (d.getRecrutement() == Recrutement.INTERNE ? "interne." : "externe.")
                        + (d.getBudgetPrevu() ? "" : " L'argent n'est pas prévu au budget."), PAGE);
    }

    /** Date d'envoi du besoin à l'OMRH. */
    @Transactional
    public void transmettre(Long id, LocalDate le, String reference) {
        DemandePoste d = visible(id);
        exiger(PermissionsRh.POSTE_VERIFIER, d, "Le suivi avec l'OMRH revient au DRH ou à un chef de service RH.");
        exigerEtat(d, EtatDemandePoste.ACCORDEE, "La demande doit d'abord être accordée par la Direction générale.");
        if (le == null || le.isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATE_INVALIDE", "Indiquez la date d'envoi à l'OMRH, aujourd'hui au plus tard.");
        }
        d.transmettre(le, PostesService.texte(reference, "Référence", 150));
        demandes.flush();
        tracer(ActionAudit.MODIFICATION, "Besoin transmis à l'OMRH : ", d);
    }

    /** Agents au poste demandé qui n'ont encore été retenus par aucune demande. */
    @Transactional(readOnly = true)
    public List<Agent> candidats(Long id) {
        DemandePoste d = visible(id);
        exiger(PermissionsRh.POSTE_VERIFIER, d, "Le choix de la personne retenue revient au DRH ou à un chef de service RH.");
        if (d.getPostePrevuId() == null) {
            return List.of();
        }
        Set<Long> dejaRetenus = demandes.findByPostePrevuId(d.getPostePrevuId()).stream()
                .flatMap(x -> x.getAgents().stream()).collect(Collectors.toSet());
        return postes.ligne(d.getPostePrevuId()).map(l -> l.occupants().stream().map(Occupant::agent)
                .filter(a -> !dejaRetenus.contains(a.getId())).toList()).orElse(List.of());
    }

    /**
     * Enregistre la personne retenue. Son dossier porte déjà le poste (mutation, promotion ou nouveau dossier) : c'est
     * lui qui rend la place occupée.
     */
    @Transactional
    public void pourvoir(Long id, Long agentId) {
        List<Agent> possibles = candidats(id);
        DemandePoste d = visible(id);
        exigerEtat(d, EtatDemandePoste.ACCORDEE, "La demande doit d'abord être accordée par la Direction générale.");
        if (d.getRecrutement() == Recrutement.EXTERNE && d.getOmrhLe() == null) {
            throw new ErreurMetier("OMRH_OBLIGATOIRE", "Notez d'abord la date d'envoi du besoin à l'OMRH "
                    + "(décret du 17 mai 2005, art. 55 ; arrêté du 2 avril 2013, art. 14).");
        }
        if (possibles.stream().noneMatch(a -> a.getId().equals(agentId))) {
            throw new ErreurMetier("AGENT_PAS_AU_POSTE",
                    "Le dossier de cet agent doit d'abord indiquer ce poste et cette entité.");
        }
        d.pourvoir(agentId, horloge.instant());
        demandes.flush();
        tracer(ActionAudit.MODIFICATION, d.getEtat() == EtatDemandePoste.POURVUE ? "Poste pourvu : "
                : "Place pourvue : ", d);
        if (d.getEtat() == EtatDemandePoste.POURVUE) {
            prevenirDemandeur(d, "Poste pourvu : ", "La RH a enregistré la personne retenue.");
        }
    }

    // La Direction générale ----------------------------------------------------------------------------

    /** Le DG accorde ou refuse ; une création accordée s'ajoute aussitôt aux postes prévus. */
    @Transactional
    public void decider(Long id, boolean accorder, String motifRefus) {
        DemandePoste d = visible(id);
        exigerEtat(d, EtatDemandePoste.VERIFIEE, "Cette demande n'attend pas de décision.");
        if (!actions(d).decider()) {
            throw ErreurMetier.interdit(d.getReservePar() != null ? "Le DG s'est réservé cette demande."
                    : "La décision revient au DG.");
        }
        trancher(d, accorder, motifRefus, directionGenerale.titre(DossierService.connecte(), PermissionsRh.POSTE_DECIDER).orElseThrow());
    }

    /** La RH enregistre la décision que l'intérimaire extérieur du DG a signée sur papier (Orelus, 29 déc. 2026). */
    @Transactional
    public void enregistrerDecisionPapier(Long id, boolean accorder, String motifRefus, DecisionPapierService.Document document) {
        DemandePoste d = visible(id);
        if (actions(d).papier() == null) {
            throw DecisionPapierService.impossible();
        }
        papiers.enregistrer(Module.RH, DecisionPapier.Objet.POSTE, id, papiers.jour(d.getCreeLe()), document);
        trancher(d, accorder, motifRefus, Titre.INTERIM);
    }

    @Transactional(readOnly = true)
    public DecisionPapierService.Fichier decisionPapier(Long id) {
        return papiers.ouvrir(DecisionPapier.Objet.POSTE, id, visible(id).getDecideA());
    }

    private void trancher(DemandePoste d, boolean accorder, String motifRefus, Titre titre) {
        d.decider(DossierService.connecte().id(), horloge.instant(), titre.name(), accorder ? null : motif(motifRefus));
        appliquer(d);
        conclure(d);
    }

    /** Le DG se réserve la demande, ou la rend à la file commune. */
    @Transactional
    public void reserver(Long id, boolean reserver) {
        DemandePoste d = visible(id);
        Actions a = actions(d);
        if (!(reserver ? a.reserver() : a.leverReserve())) {
            throw ErreurMetier.interdit("Seul le DG se réserve une demande vérifiée ou la rend.");
        }
        d.setReservePar(reserver ? DossierService.connecte().id() : null);
        demandes.flush();
        tracer(ActionAudit.MODIFICATION, reserver ? "Demande de poste réservée au DG : "
                : "Demande de poste rendue : ", d);
    }

    /** Le DG inverse la décision du DGA, avec un motif écrit. */
    @Transactional
    public void reviser(Long id, String motif) {
        DemandePoste d = visible(id);
        if (!actions(d).reviser()) {
            throw ErreurMetier.interdit("Seul le DG revient sur une décision du DGA, tant que personne n'est retenu.");
        }
        String m = motif(motif);
        if (d.getEtat() == EtatDemandePoste.REFUSEE && d.getNature() == NatureDemandePoste.POURVOIR) {
            if (d.getPostePrevuId() == null) {
                throw new ErreurMetier("POSTE_INCONNU", "Ce poste a été retiré du tableau depuis la décision.");
            }
            exigerPlaces(d.getPostePrevuId(), d.getId(), d.getNombre());
        }
        d.reviser(DossierService.connecte().id(), horloge.instant(), m);
        appliquer(d);
        conclure(d);
    }

    /** Reporte la décision sur les postes prévus : seule une création les change. */
    private void appliquer(DemandePoste d) {
        if (d.getNature() != NatureDemandePoste.CREER) {
            return;
        }
        if (d.getEtat() == EtatDemandePoste.ACCORDEE) {
            PostePrevu p = postes.trouverOuCreer(d.getDirectionId(), d.getIntitule(), d.getProfil());
            postes.ajuster(p, d.getNombre());
            d.setPostePrevuId(p.getId());
        } else if (d.getPostePrevuId() != null) {
            postesPrevus.findById(d.getPostePrevuId()).ifPresent(p -> postes.ajuster(p, -d.getNombre()));
            d.setPostePrevuId(null);
        }
    }

    /** Trace la décision et l'annonce au demandeur, à la RH et à l'autre décideur. */
    private void conclure(DemandePoste d) {
        demandes.flush();
        boolean accordee = d.getEtat() == EtatDemandePoste.ACCORDEE;
        String titre = "Demande de poste " + (accordee ? "accordée : " : "refusée : ");
        tracer(ActionAudit.MODIFICATION, titre, d);
        String message = Titre.decisionPrise(d.getDecideA()) + "."
                + (accordee ? "" : " Motif : " + d.getMotifRefus());
        prevenirDemandeur(d, titre, message);
        notifications.notifierTous(rh(d), Module.RH, "POSTE_DECIDE", titre + d.getIntitule(),
                message + (accordee ? " Le recrutement peut commencer." : ""), PAGE);
        notifications.notifierTous(directionGenerale.autresDecideurs(PermissionsRh.POSTE_DECIDER, d.getDemandeePar(), d.getDecidePar()), Module.RH,
                "POSTE_DECIDE", titre + d.getIntitule(), message, PAGE);
    }

    // Outils ------------------------------------------------------------------------------------------

    private DemandePoste visible(Long id) {
        return demandes.findById(id)
                .filter(d -> cloisonnement.perimetre(PermissionsRh.POSTE_CONSULTER).couvre(d.getDirectionId()))
                .orElseThrow(() -> ErreurMetier.introuvable("Demande introuvable."));
    }

    private boolean peut(String permission, DemandePoste d) {
        return cloisonnement.perimetre(permission).couvre(d.getDirectionId());
    }

    private void exiger(String permission, DemandePoste d, String message) {
        if (!peut(permission, d)) {
            throw ErreurMetier.interdit(message);
        }
    }

    private static void exigerEtat(DemandePoste d, EtatDemandePoste attendu, String message) {
        if (d.getEtat() != attendu) {
            throw new ErreurMetier("ETAT_INCOMPATIBLE", message);
        }
    }

    private static String motif(String saisi) {
        String m = PostesService.texte(saisi, "Motif", 500);
        if (m == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez le motif.");
        }
        return m;
    }

    /** Ceux qui vérifient les demandes de cette entité, sauf le demandeur (la DRH demande aussi pour elle-même). */
    private List<Long> rh(DemandePoste d) {
        return titulaires.titulaires(PermissionsRh.POSTE_VERIFIER, d.getDirectionId(), LocalDate.now(horloge)).stream()
                .filter(u -> !u.equals(d.getDemandeePar())).toList();
    }

    private void prevenirDemandeur(DemandePoste d, String titre, String message) {
        notifications.notifier(d.getDemandeePar(), Module.RH, "POSTE_REPONSE", titre + d.getIntitule(), message, PAGE);
    }

    private String entite(DemandePoste d) {
        return directions.findById(d.getDirectionId()).map(Direction::getLibelle).orElse("Une entité");
    }

    private void tracer(ActionAudit action, String resume, DemandePoste d) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + d.getIntitule())
                .entite("demande_poste", d.getId())
                .apres(Map.of("direction_id", d.getDirectionId(), "nature", d.getNature().name(), "nombre", d.getNombre(),
                        "etat", d.getEtat().name()))
                .construire());
    }
}
