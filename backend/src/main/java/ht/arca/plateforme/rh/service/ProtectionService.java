package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.ProtectionSocialeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.ProtectionSociale;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assurance santé et retraite de l'agent (Orelus, 22 déc.) : une fiche par dossier. Un gestionnaire RH la
 * remplit la première fois ; ensuite sa modification est une demande, comme pour le reste du dossier.
 */
@Service
public class ProtectionService {

    private final ProtectionSocialeDepot protections;
    private final DossierService dossiers;
    private final JournalAudit audit;

    public ProtectionService(ProtectionSocialeDepot protections, DossierService dossiers, JournalAudit audit) {
        this.protections = protections;
        this.dossiers = dossiers;
        this.audit = audit;
    }

    public record Saisie(String assureur, String numeroAssurance, LocalDate assuranceDebut, LocalDate assuranceFin,
                         String numeroPension, LocalDate dateRetraitePrevue, String observations) {
    }

    /** La fiche si elle est remplie, et les échéances calculées d'après le dossier. */
    public record Protection(Optional<ProtectionSociale> fiche, ReglesRetraite.Echeances echeances) {
    }

    @Transactional(readOnly = true)
    public Protection consulter(Long agentId) {
        Agent a = dossiers.visible(agentId);
        return new Protection(protections.findByAgentId(a.getId()), ReglesRetraite.de(a));
    }

    /** Remplit la fiche assurance et retraite pour la première fois ; il n'y en a qu'une par dossier. */
    @Transactional
    public void remplir(Long agentId, Saisie s) {
        Agent a = dossiers.gerable(agentId);
        if (protections.findByAgentId(a.getId()).isPresent()) {
            throw new ErreurMetier("DEJA_REMPLIE", "Cette fiche est déjà remplie : rechargez la page pour la modifier.");
        }
        valider(a, s);
        ProtectionSociale p = new ProtectionSociale(a.getId());
        appliquer(p, s);
        protections.save(p);
        tracer(ActionAudit.CREATION, "Assurance et retraite saisies au dossier ", a, p);
    }

    /** Modifie la fiche assurance et retraite. */
    @Transactional
    public void modifier(Long agentId, Saisie s, Integer version) {
        Agent a = dossiers.gerable(agentId);
        ProtectionSociale p = duDossier(a.getId());
        Textes.verifierVersion(ProtectionSociale.class, p.getVersion(), version);
        valider(a, s);
        appliquer(p, s);
        protections.flush();
        tracer(ActionAudit.MODIFICATION, "Assurance et retraite modifiées dans le dossier ", a, p);
    }

    ProtectionSociale duDossier(Long agentId) {
        return protections.findByAgentId(agentId)
                .orElseThrow(() -> ErreurMetier.introuvable("L'assurance et la retraite ne sont pas encore saisies."));
    }

    /** Contrôle la saisie : dates cohérentes et assureur indiqué avec le numéro. */
    void valider(Agent a, Saisie s) {
        if (s.assuranceDebut() != null && s.assuranceFin() != null && s.assuranceFin().isBefore(s.assuranceDebut())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La fin de l'assurance précède son début.");
        }
        if (Textes.nettoyer(s.numeroAssurance()) != null && Textes.nettoyer(s.assureur()) == null) {
            throw new ErreurMetier("ASSUREUR_OBLIGATOIRE", "Indiquez l'assureur du numéro saisi.");
        }
        if (s.dateRetraitePrevue() != null && !s.dateRetraitePrevue().isAfter(a.getDateEntree())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La retraite prévue suit l'entrée à l'ARCA.");
        }
    }

    /** Reporte la saisie sur la fiche. */
    private static void appliquer(ProtectionSociale p, Saisie s) {
        p.setAssureur(Textes.nettoyer(s.assureur()));
        p.setNumeroAssurance(Textes.nettoyer(s.numeroAssurance()));
        p.setAssuranceDebut(s.assuranceDebut());
        p.setAssuranceFin(s.assuranceFin());
        p.setNumeroPension(Textes.nettoyer(s.numeroPension()));
        p.setDateRetraitePrevue(s.dateRetraitePrevue());
        p.setObservations(Textes.nettoyer(s.observations()));
    }

    public static Saisie saisieDe(ProtectionSociale p) {
        return new Saisie(p.getAssureur(), p.getNumeroAssurance(), p.getAssuranceDebut(), p.getAssuranceFin(),
                p.getNumeroPension(), p.getDateRetraitePrevue(), p.getObservations());
    }

    private void tracer(ActionAudit action, String resume, Agent a, ProtectionSociale p) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("protection_sociale", p.getId()).apres(Map.of("agent_id", a.getId())).construire());
    }
}
