package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.FormationSuivieDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.FormationSuivie;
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

/** Formations suivies par l'agent (Orelus, 22 déc.). Le certificat numérisé se range dans les pièces. */
@Service
public class FormationService {

    private final FormationSuivieDepot formations;
    private final DossierService dossiers;
    private final JournalAudit audit;
    private final Clock horloge;

    public FormationService(FormationSuivieDepot formations, DossierService dossiers, JournalAudit audit,
                            Clock horloge) {
        this.formations = formations;
        this.dossiers = dossiers;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(String intitule, String organisme, String lieu, LocalDate dateDebut, LocalDate dateFin,
                         boolean certificatObtenu, String certificat, String observations) {
    }

    @Transactional(readOnly = true)
    public List<FormationSuivie> lister(Long agentId) {
        return formations.findByAgentIdOrderByDateDebutDescIdDesc(dossiers.visible(agentId).getId());
    }

    /** Ajoute une formation au dossier. */
    @Transactional
    public FormationSuivie ajouter(Long agentId, Saisie s) {
        Agent a = dossiers.gerable(agentId);
        valider(s);
        FormationSuivie f = new FormationSuivie(a.getId());
        appliquer(f, s);
        formations.save(f);
        tracer(ActionAudit.CREATION, "Formation ajoutée au dossier ", a, f);
        return f;
    }

    /** Modifie une formation du dossier. */
    @Transactional
    public FormationSuivie modifier(Long agentId, Long formationId, Saisie s, Integer version) {
        Agent a = dossiers.gerable(agentId);
        FormationSuivie f = duDossier(a.getId(), formationId);
        Textes.verifierVersion(FormationSuivie.class, f.getVersion(), version);
        valider(s);
        appliquer(f, s);
        formations.flush();
        tracer(ActionAudit.MODIFICATION, "Formation modifiée dans le dossier ", a, f);
        return f;
    }

    /** Retire une formation du dossier ; le retrait reste au journal d'audit. */
    @Transactional
    public void supprimer(Long agentId, Long formationId) {
        Agent a = dossiers.gerable(agentId);
        FormationSuivie f = duDossier(a.getId(), formationId);
        formations.delete(f);
        tracer(ActionAudit.ANNULATION, "Formation retirée du dossier ", a, f);
    }

    FormationSuivie duDossier(Long agentId, Long formationId) {
        return formations.findById(formationId).filter(x -> x.getAgentId().equals(agentId))
                .orElseThrow(() -> ErreurMetier.introuvable("Formation introuvable."));
    }

    /** Contrôle la saisie : un certificat ne s'obtient qu'une fois la formation finie. */
    void valider(Saisie s) {
        if (Textes.nettoyer(s.intitule()) == null || s.dateDebut() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "L'intitulé et la date de début sont obligatoires.");
        }
        if (s.dateFin() != null && s.dateFin().isBefore(s.dateDebut())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La date de fin précède la date de début.");
        }
        if (s.certificatObtenu() && (s.dateFin() == null || s.dateFin().isAfter(LocalDate.now(horloge)))) {
            throw new ErreurMetier("FORMATION_EN_COURS",
                    "Un certificat s'obtient à la fin de la formation : indiquez sa date de fin, déjà passée.");
        }
    }

    /** Reporte la saisie sur la formation. */
    private static void appliquer(FormationSuivie f, Saisie s) {
        f.setIntitule(s.intitule().trim());
        f.setOrganisme(Textes.nettoyer(s.organisme()));
        f.setLieu(Textes.nettoyer(s.lieu()));
        f.setDateDebut(s.dateDebut());
        f.setDateFin(s.dateFin());
        f.setCertificatObtenu(s.certificatObtenu());
        f.setCertificat(s.certificatObtenu() ? Textes.nettoyer(s.certificat()) : null);
        f.setObservations(Textes.nettoyer(s.observations()));
    }

    public static Saisie saisieDe(FormationSuivie f) {
        return new Saisie(f.getIntitule(), f.getOrganisme(), f.getLieu(), f.getDateDebut(), f.getDateFin(),
                f.isCertificatObtenu(), f.getCertificat(), f.getObservations());
    }

    private void tracer(ActionAudit action, String resume, Agent a, FormationSuivie f) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("formation_suivie", f.getId()).apres(Map.of("agent_id", a.getId())).construire());
    }
}
