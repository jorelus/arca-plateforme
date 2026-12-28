package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.EvenementCarriereDepot;
import ht.arca.plateforme.rh.depot.SanctionDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import ht.arca.plateforme.rh.domaine.MotifDisponibilite;
import ht.arca.plateforme.rh.domaine.Sanction;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeSanction;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sanctions disciplinaires du dossier (Orelus, 22 déc.), selon le décret du 17 mai 2005
 * ({@link ReglesDiscipline}). Mêmes règles d'accès que le dossier ; le journal note l'opération, jamais la
 * nature de la sanction ni son motif.
 */
@Service
public class DisciplineService {

    private final SanctionDepot sanctions;
    private final EvenementCarriereDepot evenements;
    private final DossierService dossiers;
    private final JournalAudit audit;
    private final Clock horloge;

    public DisciplineService(SanctionDepot sanctions, EvenementCarriereDepot evenements, DossierService dossiers,
                             JournalAudit audit, Clock horloge) {
        this.sanctions = sanctions;
        this.evenements = evenements;
        this.dossiers = dossiers;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(TypeSanction type, LocalDate dateDecision, LocalDate dateNotification, String motif,
                         LocalDate dateDebut, LocalDate dateFin, Integer joursRetenus, String autorite, String acte,
                         String recours) {
    }

    /** {@code effacement} : pour un blâme qu'aucune sanction n'a suivi, date à laquelle il s'efface. */
    public record Inscrite(Sanction sanction, LocalDate effacement) {
    }

    /** Sanctions encore inscrites : un blâme effacé (art. 189) n'est plus montré à personne. */
    @Transactional(readOnly = true)
    public List<Inscrite> lister(Long agentId) {
        Long id = dossiers.visible(agentId).getId();
        List<Sanction> toutes = sanctions.findByAgentIdOrderByDateDecisionDescIdDesc(id);
        List<LocalDate> disponibilites = evenements.findByAgentIdOrderByDateEffetAscIdAsc(id).stream()
                .filter(e -> e.getMotifDisponibilite() == MotifDisponibilite.DISCIPLINE)
                .map(EvenementCarriere::getDateEffet).toList();
        LocalDate jour = LocalDate.now(horloge);
        return toutes.stream().map(s -> new Inscrite(s, ReglesDiscipline.effacement(s, toutes, disponibilites)))
                .filter(i -> i.effacement() == null || i.effacement().isAfter(jour)).toList();
    }

    /** Ajoute une sanction au dossier. */
    @Transactional
    public Sanction ajouter(Long agentId, Saisie s) {
        Agent a = dossiers.gerable(agentId);
        valider(a, s);
        Sanction x = new Sanction(a.getId());
        appliquer(x, s);
        sanctions.save(x);
        tracer(ActionAudit.CREATION, "Rubrique discipline, ajout : dossier ", a, x);
        return x;
    }

    /** Modifie une sanction du dossier. */
    @Transactional
    public Sanction modifier(Long agentId, Long sanctionId, Saisie s, Integer version) {
        Agent a = dossiers.gerable(agentId);
        Sanction x = duDossier(a.getId(), sanctionId);
        Textes.verifierVersion(Sanction.class, x.getVersion(), version);
        valider(a, s);
        appliquer(x, s);
        sanctions.flush();
        tracer(ActionAudit.MODIFICATION, "Rubrique discipline, modification : dossier ", a, x);
        return x;
    }

    /** Retire une sanction du dossier ; le retrait reste au journal d'audit. */
    @Transactional
    public void supprimer(Long agentId, Long sanctionId) {
        Agent a = dossiers.gerable(agentId);
        Sanction x = duDossier(a.getId(), sanctionId);
        sanctions.delete(x);
        tracer(ActionAudit.ANNULATION, "Rubrique discipline, retrait : dossier ", a, x);
    }

    Sanction duDossier(Long agentId, Long sanctionId) {
        return sanctions.findById(sanctionId).filter(x -> x.getAgentId().equals(agentId))
                .orElseThrow(() -> ErreurMetier.introuvable("Sanction introuvable."));
    }

    /**
     * Contrôle la saisie : sanction motivée, dates cohérentes, et type permis par le statut de l'agent (art. 188).
     */
    void valider(Agent a, Saisie s) {
        if (s.type() == null || s.dateDecision() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "La sanction et la date de la décision sont obligatoires.");
        }
        if (Textes.nettoyer(s.motif()) == null) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Une sanction est toujours motivée (art. 188) : indiquez le motif.");
        }
        if (s.type() == TypeSanction.PREVUE_AU_CONTRAT && a.getStatutEmploi() == StatutEmploi.FONCTIONNAIRE) {
            throw new ErreurMetier("RESERVE_AUX_CONTRACTUELS",
                    "Un fonctionnaire ne peut recevoir que les sanctions du décret (art. 188).");
        }
        LocalDate jour = LocalDate.now(horloge);
        if (s.dateDecision().isAfter(jour) || s.dateNotification() != null && s.dateNotification().isAfter(jour)) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La décision et sa notification ne peuvent pas être dans le futur.");
        }
        if (s.dateNotification() != null && s.dateNotification().isBefore(s.dateDecision())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La notification suit la décision.");
        }
        if (aUnePeriode(s.type()) && s.dateFin() != null
                && (s.dateDebut() == null || s.dateFin().isBefore(s.dateDebut()))) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La date de fin précède la date de début.");
        }
        ReglesDiscipline.verifierDuree(s);
    }

    private static boolean aUnePeriode(TypeSanction t) {
        return t == TypeSanction.SUSPENSION_SEMAINE || t == TypeSanction.SUSPENSION_LONGUE
                || t == TypeSanction.PREVUE_AU_CONTRAT;
    }

    /** Ne garde que les champs du type choisi. */
    private static void appliquer(Sanction x, Saisie s) {
        boolean periode = aUnePeriode(s.type());
        x.setType(s.type());
        x.setDateDecision(s.dateDecision());
        x.setDateNotification(s.dateNotification());
        x.setMotif(s.motif().trim());
        x.setDateDebut(periode ? s.dateDebut() : null);
        x.setDateFin(periode ? s.dateFin() : null);
        x.setJoursRetenus(s.type() == TypeSanction.RETENUE_TRAITEMENT ? s.joursRetenus() : null);
        x.setAutorite(Textes.nettoyer(s.autorite()));
        x.setActe(Textes.nettoyer(s.acte()));
        x.setRecours(Textes.nettoyer(s.recours()));
    }

    public static Saisie saisieDe(Sanction x) {
        return new Saisie(x.getType(), x.getDateDecision(), x.getDateNotification(), x.getMotif(), x.getDateDebut(),
                x.getDateFin(), x.getJoursRetenus(), x.getAutorite(), x.getActe(), x.getRecours());
    }

    private void tracer(ActionAudit action, String resume, Agent a, Sanction x) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("sanction", x.getId()).apres(Map.of("agent_id", a.getId())).construire());
    }
}
