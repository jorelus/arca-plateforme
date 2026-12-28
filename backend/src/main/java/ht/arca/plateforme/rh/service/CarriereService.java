package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.EvenementCarriereDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import ht.arca.plateforme.rh.domaine.MotifDisponibilite;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeEvenementCarriere;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Événements de carrière (Orelus, 22 déc.) : prolongation de stage, titularisation, promotion,
 * détachement, disponibilité et réintégration, avec les durées du décret du 17 mai 2005
 * ({@link ReglesCarriere}). Une titularisation ou une promotion peut mettre à jour le dossier dans la
 * même opération (statut d'emploi, poste) : rien à saisir deux fois.
 */
@Service
public class CarriereService {

    private static final TypeReference<Map<String, Object>> CARTE = new TypeReference<>() { };

    private final EvenementCarriereDepot evenements;
    private final DossierService dossiers;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final JsonMapper json;
    private final Clock horloge;

    public CarriereService(EvenementCarriereDepot evenements, DossierService dossiers,
                           CloisonnementService cloisonnement, JournalAudit audit, JsonMapper json, Clock horloge) {
        this.evenements = evenements;
        this.dossiers = dossiers;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.json = json;
        this.horloge = horloge;
    }

    public record Saisie(TypeEvenementCarriere type, LocalDate dateEffet, LocalDate dateFin,
                         MotifDisponibilite motifDisponibilite, String poste, String grade, String organisme,
                         String acte, String observations) {
    }

    /** Événements, et position hors activité à ce jour s'il y en a une. */
    public record Carriere(List<EvenementCarriere> evenements, Optional<ReglesCarriere.Position> position) {
    }

    @Transactional(readOnly = true)
    public Carriere consulter(Long agentId) {
        List<EvenementCarriere> tous = evenements.findByAgentIdOrderByDateEffetAscIdAsc(dossiers.visible(agentId).getId());
        return new Carriere(tous, ReglesCarriere.positionAu(tous, LocalDate.now(horloge)));
    }

    /** Ajoute un événement de carrière et, sur demande, reporte son effet dans le dossier de l'agent. */
    @Transactional
    public EvenementCarriere ajouter(Long agentId, Saisie s, boolean appliquerAuDossier) {
        Agent a = dossiers.gerable(agentId);
        verifierStatut(a, s);
        EvenementCarriere e = new EvenementCarriere(a.getId());
        controler(a, e, s);
        evenements.save(e);
        tracer(ActionAudit.CREATION, "Événement de carrière ajouté au dossier ", a, e);
        if (appliquerAuDossier) {
            reporterAuDossier(a, e);
        }
        return e;
    }

    /** Corrige un événement de carrière ; la cohérence de toute la carrière est vérifiée de nouveau. */
    @Transactional
    public EvenementCarriere modifier(Long agentId, Long evenementId, Saisie s, Integer version) {
        Agent a = dossiers.gerable(agentId);
        EvenementCarriere e = duDossier(a.getId(), evenementId);
        Textes.verifierVersion(EvenementCarriere.class, e.getVersion(), version);
        if (s.type() != e.getType()) {
            verifierStatut(a, s);
        }
        controler(a, e, s);
        evenements.flush();
        tracer(ActionAudit.MODIFICATION, "Événement de carrière modifié dans le dossier ", a, e);
        return e;
    }

    /** Retire un événement saisi par erreur ; le statut et le poste du dossier ne changent pas. */
    @Transactional
    public void supprimer(Long agentId, Long evenementId) {
        Agent a = dossiers.gerable(agentId);
        EvenementCarriere e = duDossier(a.getId(), evenementId);
        ReglesCarriere.verifierEnsemble(autres(a.getId(), e));
        evenements.delete(e);
        tracer(ActionAudit.ANNULATION, "Événement de carrière retiré du dossier ", a, e);
    }

    EvenementCarriere duDossier(Long agentId, Long evenementId) {
        return evenements.findById(evenementId).filter(x -> x.getAgentId().equals(agentId))
                .orElseThrow(() -> ErreurMetier.introuvable("Événement introuvable."));
    }

    /** Contrôle une modification demandée, sans rien changer au dossier. */
    void validerModification(Long agentId, Long evenementId, Saisie s) {
        EvenementCarriere actuel = duDossier(agentId, evenementId);
        valider(s);
        EvenementCarriere essai = new EvenementCarriere(agentId);
        remplir(essai, s);
        List<EvenementCarriere> ensemble = autres(agentId, actuel);
        ensemble.add(essai);
        ReglesCarriere.verifierEnsemble(ensemble);
    }

    /** Valide la saisie puis vérifie l'ensemble des événements de l'agent, le nouveau compris. */
    private void controler(Agent a, EvenementCarriere e, Saisie s) {
        valider(s);
        // La liste est lue avant de remplir l'événement : une requête l'enverrait sinon en base.
        List<EvenementCarriere> ensemble = autres(a.getId(), e);
        remplir(e, s);
        ensemble.add(e);
        ReglesCarriere.verifierEnsemble(ensemble);
    }

    private List<EvenementCarriere> autres(Long agentId, EvenementCarriere e) {
        List<EvenementCarriere> liste = new ArrayList<>(evenements.findByAgentIdOrderByDateEffetAscIdAsc(agentId));
        liste.removeIf(x -> x.getId().equals(e.getId()));
        return liste;
    }

    /** Contrôle les champs obligatoires, qui dépendent du type d'événement. */
    private static void valider(Saisie s) {
        if (s.type() == null || s.dateEffet() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Le type d'événement et la date d'effet sont obligatoires.");
        }
        if (s.type() == TypeEvenementCarriere.DISPONIBILITE && s.motifDisponibilite() == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez le motif de la mise en disponibilité.");
        }
        if (s.type() == TypeEvenementCarriere.DETACHEMENT && Textes.nettoyer(s.organisme()) == null) {
            throw new ErreurMetier("ORGANISME_OBLIGATOIRE", "Indiquez l'administration d'accueil du détachement.");
        }
        if (s.type() == TypeEvenementCarriere.PROMOTION && Textes.nettoyer(s.poste()) == null
                && Textes.nettoyer(s.grade()) == null) {
            throw new ErreurMetier("PROMOTION_INCOMPLETE", "Indiquez le nouveau poste ou le nouveau grade.");
        }
        if (s.dateFin() != null && s.dateFin().isBefore(s.dateEffet())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La date de fin précède la date d'effet.");
        }
        ReglesCarriere.verifierDuree(s);
    }

    /** Détachement et disponibilité sont des positions du fonctionnaire (art. 102). */
    private static void verifierStatut(Agent a, Saisie s) {
        if (s.type() != null && s.type().estPosition() && a.getStatutEmploi() != StatutEmploi.FONCTIONNAIRE) {
            throw new ErreurMetier("RESERVE_AUX_FONCTIONNAIRES",
                    "Le détachement et la disponibilité sont réservés aux fonctionnaires (art. 102).");
        }
    }

    /** Ne garde que les champs du type choisi. */
    private static void remplir(EvenementCarriere e, Saisie s) {
        TypeEvenementCarriere t = s.type();
        boolean nomination = t == TypeEvenementCarriere.TITULARISATION || t == TypeEvenementCarriere.PROMOTION;
        e.setType(t);
        e.setDateEffet(s.dateEffet());
        e.setDateFin(t.estPosition() || t == TypeEvenementCarriere.PROLONGATION_STAGE ? s.dateFin() : null);
        e.setMotifDisponibilite(t == TypeEvenementCarriere.DISPONIBILITE ? s.motifDisponibilite() : null);
        e.setPoste(nomination ? Textes.nettoyer(s.poste()) : null);
        e.setGrade(nomination ? Textes.nettoyer(s.grade()) : null);
        e.setOrganisme(t == TypeEvenementCarriere.DETACHEMENT ? Textes.nettoyer(s.organisme()) : null);
        e.setActe(Textes.nettoyer(s.acte()));
        e.setObservations(Textes.nettoyer(s.observations()));
    }

    /**
     * Titularisation : l'agent devient fonctionnaire ; le nouveau poste, s'il est donné, remplace
     * l'ancien. C'est une modification du dossier : elle demande le droit de modifier.
     */
    private void reporterAuDossier(Agent a, EvenementCarriere e) {
        if (!cloisonnement.perimetre(PermissionsRh.DOSSIER_MODIFIER).couvre(a.getDirectionId())) {
            throw ErreurMetier.interdit("La mise à jour du dossier revient au DRH ou à un chef de service RH.");
        }
        if (e.getDateEffet().isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("EFFET_FUTUR",
                    "Le dossier ne peut être mis à jour qu'à partir de la date d'effet.");
        }
        Map<String, Object> contenu = new HashMap<>(json.convertValue(DossierService.saisieDe(a), CARTE));
        if (e.getType() == TypeEvenementCarriere.TITULARISATION) {
            contenu.put("statutEmploi", StatutEmploi.FONCTIONNAIRE.name());
        }
        if (e.getPoste() != null) {
            contenu.put("poste", e.getPoste());
        }
        dossiers.modifier(a.getId(), json.convertValue(contenu, DossierService.Saisie.class), null);
    }

    public static Saisie saisieDe(EvenementCarriere e) {
        return new Saisie(e.getType(), e.getDateEffet(), e.getDateFin(), e.getMotifDisponibilite(), e.getPoste(),
                e.getGrade(), e.getOrganisme(), e.getActe(), e.getObservations());
    }

    /** Trace l'action dans le journal d'audit. */
    private void tracer(ActionAudit action, String resume, Agent a, EvenementCarriere e) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("evenement_carriere", e.getId())
                .apres(Map.of("agent_id", a.getId(), "type", e.getType().name(),
                        "date_effet", e.getDateEffet().toString()))
                .construire());
    }
}
