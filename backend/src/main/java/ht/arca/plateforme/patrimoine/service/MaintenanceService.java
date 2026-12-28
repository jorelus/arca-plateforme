package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.InterventionDepot;
import ht.arca.plateforme.patrimoine.depot.MaintenanceDepot;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Maintenance;
import ht.arca.plateforme.patrimoine.domaine.NatureMaintenance;
import ht.arca.plateforme.patrimoine.domaine.StatutBien;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maintenances des biens (INF-06). Une maintenance en cours met le bien « en réparation » ; il
 * revient « en service » quand la dernière se termine. Un bien réformé n'en reçoit plus.
 */
@Service
public class MaintenanceService {

    private final MaintenanceDepot maintenances;
    private final InterventionDepot interventions;
    private final BienService biens;
    private final JournalAudit audit;
    private final Clock horloge;

    public MaintenanceService(MaintenanceDepot maintenances, InterventionDepot interventions, BienService biens,
                              JournalAudit audit, Clock horloge) {
        this.maintenances = maintenances;
        this.interventions = interventions;
        this.biens = biens;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(Long interventionId, NatureMaintenance nature, LocalDate dateDebut, LocalDate dateFin,
                         String prestataire, String description, BigDecimal cout) {
    }

    /** Enregistre une maintenance sur un bien non réformé, liée si besoin à la demande d'intervention. */
    @Transactional
    public Maintenance enregistrer(Long bienId, Saisie s) {
        Bien b = biens.gere(bienId);
        if (b.getStatut() == StatutBien.REFORME) {
            throw new ErreurMetier("BIEN_REFORME", "Ce bien est réformé (RG-24).");
        }
        if (s.nature() == null) {
            throw new ErreurMetier("NATURE_OBLIGATOIRE", "Dites s'il s'agit d'un entretien ou d'une réparation.");
        }
        if (s.interventionId() != null) {
            interventions.findById(s.interventionId())
                    .filter(x -> b.getId().equals(x.getBienId()))
                    .orElseThrow(() -> new ErreurMetier("INTERVENTION_INCONNUE", "Cette demande ne porte pas sur ce bien."));
        }
        LocalDate aujourdhui = LocalDate.now(horloge);
        LocalDate debut = s.dateDebut() == null ? aujourdhui : s.dateDebut();
        if (debut.isAfter(aujourdhui) || (s.dateFin() != null && s.dateFin().isAfter(aujourdhui))) {
            throw new ErreurMetier("DATE_FUTURE", "Une maintenance s'enregistre une fois commencée.");
        }
        if (s.dateFin() != null && s.dateFin().isBefore(debut)) {
            throw new ErreurMetier("DATE_INVALIDE", "La fin ne peut pas précéder le début.");
        }
        Maintenance m = new Maintenance(b.getId(), s.interventionId(), s.nature(), debut,
                Saisies.obligatoire(s.description(), 2000, "Description"));
        m.setDateFin(s.dateFin());
        m.setPrestataire(Saisies.texte(s.prestataire(), 150, "Prestataire"));
        m.setCout(cout(s.cout()));
        maintenances.save(m);
        if (m.getDateFin() == null) {
            b.setStatut(StatutBien.EN_REPARATION);
        }
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Maintenance du bien " + b.getNumeroInventaire()).entite("maintenance", m.getId()).construire());
        return m;
    }

    /** Termine une maintenance ; le bien revient en service si plus rien n'est en cours. */
    @Transactional
    public Maintenance terminer(Long id, LocalDate dateFin, BigDecimal cout) {
        Maintenance m = maintenances.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Maintenance introuvable."));
        Bien b;
        try {
            b = biens.gere(m.getBienId());
        } catch (ErreurMetier e) {
            throw ErreurMetier.introuvable("Maintenance introuvable.");
        }
        if (m.getDateFin() != null) {
            throw new ErreurMetier("DEJA_TERMINEE", "Cette maintenance est déjà terminée.");
        }
        LocalDate fin = dateFin == null ? LocalDate.now(horloge) : dateFin;
        if (fin.isBefore(m.getDateDebut()) || fin.isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATE_INVALIDE", "La fin se date entre le début et aujourd'hui.");
        }
        m.setDateFin(fin);
        if (cout != null) {
            m.setCout(cout(cout));
        }
        boolean encoreEnCours = maintenances.findByBienIdOrderByDateDebutDescIdDesc(b.getId()).stream()
                .anyMatch(x -> x.getDateFin() == null);
        if (!encoreEnCours && b.getStatut() == StatutBien.EN_REPARATION) {
            b.setStatut(StatutBien.EN_SERVICE);
        }
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.MODIFICATION,
                "Fin de maintenance du bien " + b.getNumeroInventaire()).entite("maintenance", m.getId()).construire());
        return m;
    }

    @Transactional(readOnly = true)
    public List<Maintenance> duBien(Long bienId) {
        return maintenances.findByBienIdOrderByDateDebutDescIdDesc(biens.visible(bienId).getId());
    }

    /** Coût facultatif, jamais négatif. */
    private static BigDecimal cout(BigDecimal c) {
        if (c != null && c.signum() < 0) {
            throw new ErreurMetier("VALEUR_INVALIDE", "Le coût ne peut pas être négatif.");
        }
        return c;
    }
}
