package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.commun.securite.Chiffreur;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.depot.DemandeModificationDepot;
import ht.arca.plateforme.rh.depot.PeriodeServiceDepot;
import ht.arca.plateforme.rh.depot.TitulairesRequetes;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.DemandeModification;
import ht.arca.plateforme.rh.domaine.DemandeModification.Nature;
import ht.arca.plateforme.rh.domaine.DemandeModification.Statut;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.socle.service.Perimetre;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Demandes de modification des gestionnaires RH (Orelus, 11 déc.) : « on peut demander l'autorisation
 * de ces responsables ». La demande garde la saisie complète ; le dossier ne change qu'à l'acceptation,
 * par le DRH ou un chef de service RH, qui applique alors la saisie avec ses propres droits.
 */
@Service
public class DemandeModificationService {

    private static final TypeReference<Map<String, Object>> CARTE = new TypeReference<>() { };

    private final DemandeModificationDepot demandes;
    private final AgentDepot agents;
    private final PeriodeServiceDepot periodes;
    private final DossierService dossiers;
    private final FamilleService famille;
    private final CarriereService carriere;
    private final DisciplineService discipline;
    private final FormationService formations;
    private final ProtectionService protection;
    private final PretService prets;
    private final CloisonnementService cloisonnement;
    private final TitulairesRequetes titulaires;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final JsonMapper json;
    private final Clock horloge;
    private final Chiffreur chiffreur;

    public DemandeModificationService(DemandeModificationDepot demandes, AgentDepot agents,
                                      PeriodeServiceDepot periodes, DossierService dossiers,
                                      FamilleService famille, CarriereService carriere,
                                      DisciplineService discipline, FormationService formations,
                                      ProtectionService protection, PretService prets,
                                      CloisonnementService cloisonnement, TitulairesRequetes titulaires,
                                      NotificationService notifications, JournalAudit audit, JsonMapper json,
                                      Clock horloge, Chiffreur chiffreur) {
        this.chiffreur = chiffreur;
        this.demandes = demandes;
        this.agents = agents;
        this.periodes = periodes;
        this.dossiers = dossiers;
        this.famille = famille;
        this.carriere = carriere;
        this.discipline = discipline;
        this.formations = formations;
        this.protection = protection;
        this.prets = prets;
        this.cloisonnement = cloisonnement;
        this.titulaires = titulaires;
        this.notifications = notifications;
        this.audit = audit;
        this.json = json;
        this.horloge = horloge;
    }

    @Transactional
    public DemandeModification proposerDossier(Long agentId, DossierService.Saisie s, String motif) {
        Agent a = proposable(agentId);
        dossiers.valider(s, a.getId());
        return enregistrer(a, Nature.DOSSIER, null, carteTransformee(json.convertValue(s, CARTE), chiffreur::chiffrer), motif);
    }

    /**
     * Propose la modification d'une période de service ; rien ne change avant l'accord du DRH ou d'un chef de service
     * RH.
     */
    @Transactional
    public DemandeModification proposerPeriode(Long agentId, Long periodeId, DossierService.SaisiePeriode s,
                                               String motif) {
        Agent a = proposable(agentId);
        periodes.findById(periodeId).filter(p -> p.getAgentId().equals(a.getId()))
                .orElseThrow(() -> ErreurMetier.introuvable("Période introuvable."));
        DossierService.validerPeriode(s);
        return enregistrer(a, Nature.PERIODE, periodeId, json.convertValue(s, CARTE), motif);
    }

    /** Propose la modification d'un proche de l'agent. */
    @Transactional
    public DemandeModification proposerProche(Long agentId, Long procheId, FamilleService.Saisie s, String motif) {
        Agent a = proposable(agentId);
        famille.duDossier(a.getId(), procheId);
        famille.valider(a, s);
        return enregistrer(a, Nature.PROCHE, procheId, json.convertValue(s, CARTE), motif);
    }

    /** Propose la modification d'un événement de carrière. */
    @Transactional
    public DemandeModification proposerEvenement(Long agentId, Long evenementId, CarriereService.Saisie s,
                                                 String motif) {
        Agent a = proposable(agentId);
        carriere.validerModification(a.getId(), evenementId, s);
        return enregistrer(a, Nature.EVENEMENT, evenementId, json.convertValue(s, CARTE), motif);
    }

    /** Propose la modification d'une sanction. */
    @Transactional
    public DemandeModification proposerSanction(Long agentId, Long sanctionId, DisciplineService.Saisie s,
                                                String motif) {
        Agent a = proposable(agentId);
        discipline.duDossier(a.getId(), sanctionId);
        discipline.valider(a, s);
        return enregistrer(a, Nature.SANCTION, sanctionId, json.convertValue(s, CARTE), motif);
    }

    /** Propose la modification d'une formation. */
    @Transactional
    public DemandeModification proposerFormation(Long agentId, Long formationId, FormationService.Saisie s,
                                                 String motif) {
        Agent a = proposable(agentId);
        formations.duDossier(a.getId(), formationId);
        formations.valider(s);
        return enregistrer(a, Nature.FORMATION, formationId, json.convertValue(s, CARTE), motif);
    }

    /** Propose la modification de la protection sociale. */
    @Transactional
    public DemandeModification proposerProtection(Long agentId, ProtectionService.Saisie s, String motif) {
        Agent a = proposable(agentId);
        protection.duDossier(a.getId());
        protection.valider(a, s);
        return enregistrer(a, Nature.PROTECTION, null, json.convertValue(s, CARTE), motif);
    }

    @Transactional
    public DemandeModification proposerPret(Long agentId, Long pretId, PretService.Saisie s, String motif) {
        Agent a = proposable(agentId);
        prets.valider(s, prets.duDossier(a.getId(), pretId));
        return enregistrer(a, Nature.PRET, pretId, json.convertValue(s, CARTE), motif);
    }

    /** L'état actuel de ce que la demande modifie, sous la forme de sa saisie. */
    @Transactional(readOnly = true)
    public Map<String, Object> etatActuel(DemandeModification d) {
        Object saisie = switch (d.getNature()) {
            case DOSSIER -> DossierService.saisieDe(agents.findById(d.getAgentId()).orElseThrow(DossierService::introuvable));
            case PERIODE -> DossierService.saisieDe(periodes.findById(d.getPeriodeId())
                    .orElseThrow(() -> ErreurMetier.introuvable("Période introuvable.")));
            case PROCHE -> FamilleService.saisieDe(famille.duDossier(d.getAgentId(), d.getProcheId()));
            case EVENEMENT -> CarriereService.saisieDe(carriere.duDossier(d.getAgentId(), d.getEvenementId()));
            case SANCTION -> DisciplineService.saisieDe(discipline.duDossier(d.getAgentId(), d.getSanctionId()));
            case FORMATION -> FormationService.saisieDe(formations.duDossier(d.getAgentId(), d.getFormationId()));
            case PROTECTION -> ProtectionService.saisieDe(protection.duDossier(d.getAgentId()));
            case PRET -> PretService.saisieDe(prets.duDossier(d.getAgentId(), d.getPretId()));
        };
        return json.convertValue(saisie, CARTE);
    }

    /** Demandes en attente que l'appelant peut trancher (dans sa portée). */
    @Transactional(readOnly = true)
    public List<DemandeModification> aTrancher() {
        Perimetre p = cloisonnement.perimetre(PermissionsRh.MODIFICATION_VALIDER);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Réservé au DRH et aux chefs de service RH.");
        }
        return demandes.findByStatutOrderByDemandeeLeAscIdAsc(Statut.EN_ATTENTE).stream()
                .filter(d -> agents.findById(d.getAgentId()).map(a -> p.couvre(a.getDirectionId())).orElse(false))
                .toList();
    }

    /** Demandes faites sur un dossier, pour qui peut le gérer ou y proposer une modification. */
    @Transactional(readOnly = true)
    public List<DemandeModification> duDossier(Long agentId) {
        Agent a = agents.findById(agentId).orElseThrow(DossierService::introuvable);
        boolean voit = cloisonnement.perimetre(PermissionsRh.MODIFICATION_VALIDER).couvre(a.getDirectionId())
                || cloisonnement.perimetre(PermissionsRh.MODIFICATION_PROPOSER).couvre(a.getDirectionId());
        if (!voit) {
            throw DossierService.introuvable();
        }
        return demandes.findByAgentIdOrderByDemandeeLeDescIdDesc(agentId);
    }

    @Transactional
    public DemandeModification decider(Long id, boolean accepter, String motifRefus) {
        return decider(id, accepter, motifRefus, null);
    }

    /**
     * Accepte (tout ou seulement les {@code champs} retenus) ou refuse une demande. Une acceptation
     * partielle part du dossier actuel et n'y reporte que les champs cochés : le validateur n'a rien à
     * ressaisir.
     */
    @Transactional
    public DemandeModification decider(Long id, boolean accepter, String motifRefus, List<String> champs) {
        UtilisateurConnecte moi = DossierService.connecte();
        DemandeModification d = demandes.findById(id)
                .orElseThrow(() -> ErreurMetier.introuvable("Demande introuvable."));
        Agent a = agents.findById(d.getAgentId()).orElseThrow(DossierService::introuvable);
        if (!cloisonnement.perimetre(PermissionsRh.MODIFICATION_VALIDER).couvre(a.getDirectionId())) {
            throw ErreurMetier.introuvable("Demande introuvable.");
        }
        if (d.getStatut() != Statut.EN_ATTENTE) {
            throw new ErreurMetier("DEMANDE_DEJA_TRAITEE", "Cette demande a déjà été traitée.");
        }
        if (Objects.equals(d.getDemandeePar(), moi.id())) {
            throw new ErreurMetier("SOI_MEME", "Vous ne pouvez pas accepter votre propre demande.");
        }
        String refus = Textes.nettoyer(motifRefus);
        if (!accepter && refus == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez le motif du refus.");
        }
        if (accepter) {
            // La saisie s'applique avec les droits de celui qui accepte (modification tracée à son nom).
            Map<String, Object> contenu = retenus(contenu(d), etatActuel(d), champs);
            switch (d.getNature()) {
                case DOSSIER -> dossiers.modifier(a.getId(),
                        json.convertValue(contenu, DossierService.Saisie.class), null);
                case PERIODE -> dossiers.modifierPeriode(a.getId(), d.getPeriodeId(),
                        json.convertValue(contenu, DossierService.SaisiePeriode.class), null);
                case PROCHE -> famille.modifier(a.getId(), d.getProcheId(),
                        json.convertValue(contenu, FamilleService.Saisie.class), null);
                case EVENEMENT -> carriere.modifier(a.getId(), d.getEvenementId(),
                        json.convertValue(contenu, CarriereService.Saisie.class), null);
                case SANCTION -> discipline.modifier(a.getId(), d.getSanctionId(),
                        json.convertValue(contenu, DisciplineService.Saisie.class), null);
                case FORMATION -> formations.modifier(a.getId(), d.getFormationId(),
                        json.convertValue(contenu, FormationService.Saisie.class), null);
                case PROTECTION -> protection.modifier(a.getId(),
                        json.convertValue(contenu, ProtectionService.Saisie.class), null);
                case PRET -> prets.modifier(a.getId(), d.getPretId(),
                        json.convertValue(contenu, PretService.Saisie.class), null);
            }
        }
        d.decider(accepter, moi.id(), horloge.instant(), refus);
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        (accepter ? "Demande de modification acceptée : dossier " : "Demande de modification refusée : dossier ")
                                + a.getMatricule())
                .entite("demande_modification", d.getId()).construire());
        notifications.notifier(d.getDemandeePar(), Module.RH, accepter ? "MODIFICATION_ACCEPTEE" : "MODIFICATION_REFUSEE",
                (accepter ? "Modification acceptée : " : "Modification refusée : ") + a.getNomComplet(),
                accepter ? "Votre demande de modification a été appliquée au dossier."
                        : "Motif du refus : " + refus,
                "/rh/personnel/" + a.getId());
        return d;
    }

    /**
     * État actuel complété de la demande, ou des seuls champs retenus. Un champ absent de la demande (elle
     * date d'avant l'ajout du salaire, par exemple) garde sa valeur au lieu d'être effacé.
     */
    private static Map<String, Object> retenus(Map<String, Object> demande, Map<String, Object> actuel,
                                               List<String> champs) {
        Map<String, Object> resultat = new java.util.HashMap<>(actuel);
        if (champs == null) {
            resultat.putAll(demande);
            return resultat;
        }
        if (champs.isEmpty()) {
            throw new ErreurMetier("AUCUN_CHAMP", "Cochez au moins un changement à appliquer, ou refusez la demande.");
        }
        for (String champ : champs) {
            if (demande.containsKey(champ)) {
                resultat.put(champ, demande.get(champ));
            }
        }
        return resultat;
    }

    /** Le contenu lisible d'une demande : le numéro de carte y est gardé chiffré, comme dans le dossier. */
    public Map<String, Object> contenu(DemandeModification d) {
        return carteTransformee(d.getContenu(), chiffreur::dechiffrer);
    }

    /** Applique l'opération (chiffrer ou déchiffrer) au seul numéro de carte ; le reste est inchangé. */
    private static Map<String, Object> carteTransformee(Map<String, Object> contenu, UnaryOperator<String> operation) {
        if (!(contenu.get("carteNumero") instanceof String numero) || numero.isBlank()) {
            return contenu;
        }
        Map<String, Object> copie = new LinkedHashMap<>(contenu);
        copie.put("carteNumero", operation.apply(numero));
        return copie;
    }

    /** L'agent, si le gestionnaire connecté peut proposer une modification de son dossier. */
    private Agent proposable(Long agentId) {
        Agent a = agents.findById(agentId).orElseThrow(DossierService::introuvable);
        Perimetre p = cloisonnement.perimetre(PermissionsRh.MODIFICATION_PROPOSER);
        if (p.estVide()) {
            throw ErreurMetier.interdit("Accès réservé aux gestionnaires RH.");
        }
        if (!p.couvre(a.getDirectionId())) {
            throw DossierService.introuvable();
        }
        return a;
    }

    /** Enregistre la proposition, la trace et prévient les personnes qui peuvent l'accepter. */
    private DemandeModification enregistrer(Agent a, Nature nature, Long objetId, Map<String, Object> contenu,
                                            String motif) {
        String m = Textes.nettoyer(motif);
        if (m != null && m.length() > 500) {
            throw new ErreurMetier("TEXTE_TROP_LONG", "Motif : 500 caractères au plus.");
        }
        UtilisateurConnecte moi = DossierService.connecte();
        DemandeModification d = demandes.save(new DemandeModification(a.getId(), nature, objetId, contenu, m, moi.id(),
                horloge.instant()));
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.CREATION,
                        "Demande de modification du dossier " + a.getMatricule())
                .entite("demande_modification", d.getId()).construire());
        List<Long> destinataires = titulaires.titulaires(PermissionsRh.MODIFICATION_VALIDER, a.getDirectionId(),
                LocalDate.now(horloge)).stream().filter(u -> !u.equals(moi.id())).toList();
        notifications.notifierTous(destinataires, Module.RH, "MODIFICATION_A_VALIDER",
                "Modification à valider : " + a.getNomComplet(),
                switch (nature) {
                    case DOSSIER -> "Fiche d'identité";
                    case PERIODE -> "Période de service";
                    case PROCHE -> "Famille";
                    case EVENEMENT -> "Événement de carrière";
                    case SANCTION -> "Discipline";
                    case FORMATION -> "Formation suivie";
                    case PROTECTION -> "Assurance et retraite";
                    case PRET -> "Prêt";
                }
                        + (m == null ? "" : ". Motif : " + m),
                "/rh/modifications");
        return d;
    }
}
