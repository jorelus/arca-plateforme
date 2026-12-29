package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.EvenementCarriereDepot;
import ht.arca.plateforme.rh.depot.ProtectionSocialeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.ProtectionSociale;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.time.Clock;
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
    private final EvenementCarriereDepot evenements;
    private final DossierService dossiers;
    private final JournalAudit audit;
    private final Clock horloge;

    public ProtectionService(ProtectionSocialeDepot protections, EvenementCarriereDepot evenements,
                             DossierService dossiers, JournalAudit audit, Clock horloge) {
        this.protections = protections;
        this.evenements = evenements;
        this.horloge = horloge;
        this.dossiers = dossiers;
        this.audit = audit;
    }

    public record Saisie(String assureur, String numeroAssurance, LocalDate assuranceDebut, LocalDate assuranceFin,
                         String numeroPension, LocalDate dateRetraitePrevue, Integer moisCotisesAilleurs,
                         Integer moisSansCotisation, LocalDate retraiteAnticipeeDemandeeLe, String observations) {
    }

    /** La fiche si elle est remplie, et les échéances calculées d'après le dossier. */
    public record Protection(Optional<ProtectionSociale> fiche, ReglesRetraite.Echeances echeances) {
    }

    @Transactional(readOnly = true)
    public Protection consulter(Long agentId) {
        Agent a = dossiers.visible(agentId);
        Optional<ProtectionSociale> fiche = protections.findByAgentId(a.getId());
        return new Protection(fiche, echeances(a, fiche.map(ProtectionSociale::getMoisCotisesAilleurs).orElse(null),
                fiche.map(ProtectionSociale::getMoisSansCotisation).orElse(null)));
    }

    private ReglesRetraite.Echeances echeances(Agent a, Integer ailleurs, Integer sansCotisation) {
        return ReglesRetraite.de(a, ailleurs, sansCotisation,
                evenements.findByAgentIdOrderByDateEffetAscIdAsc(a.getId()), LocalDate.now(horloge));
    }

    /** Un départ à la retraite n'est accepté qu'aux conditions du décret du 9 octobre 2015. */
    void verifierDepart(Agent a, LocalDate date) {
        Optional<ProtectionSociale> fiche = protections.findByAgentId(a.getId());
        verifierRetraite(echeances(a, fiche.map(ProtectionSociale::getMoisCotisesAilleurs).orElse(null),
                        fiche.map(ProtectionSociale::getMoisSansCotisation).orElse(null)), date,
                fiche.map(ProtectionSociale::getRetraiteAnticipeeDemandeeLe).orElse(null));
        if (a.getDateNaissance() == null) {
            throw new ErreurMetier("NAISSANCE_MANQUANTE",
                    "La date de naissance manque au dossier : elle est nécessaire pour un départ à la retraite.");
        }
    }

    /** 58 ans et 60 mois cotisés, ou dès 55 ans si l'agent lui-même l'a demandé (art. 2, 4 et 19). */
    private static void verifierRetraite(ReglesRetraite.Echeances e, LocalDate date, LocalDate demandeeLe) {
        if (!e.concerne()) {
            throw new ErreurMetier("PENSION_NON_APPLICABLE", "La pension civile de retraite concerne les fonctionnaires "
                    + "et les contractuels (décret du 9 octobre 2015, art. 2 et 5).");
        }
        if (e.normaleLe() == null || !date.isBefore(e.normaleLe())) {
            return;
        }
        if (date.isBefore(e.anticipeeLe())) {
            throw new ErreurMetier("RETRAITE_TROP_TOT", "La retraite n'est pas possible avant le "
                    + Textes.dateFr(e.anticipeeLe()) + " : il faut 55 ans et 60 mois cotisés (décret du 9 octobre 2015). "
                    + "Si l'agent a cotisé dans une autre institution, complétez « Paie et retraite ».");
        }
        if (demandeeLe == null) {
            throw new ErreurMetier("DEMANDE_AGENT_OBLIGATOIRE", "Avant le " + Textes.dateFr(e.normaleLe())
                    + ", la retraite est anticipée et c'est l'agent qui la choisit : indiquez la date de sa demande dans "
                    + "« Paie et retraite ».");
        }
    }

    private static void verifierMois(Integer mois) {
        if (mois != null && (mois < 0 || mois > 720)) {
            throw new ErreurMetier("MOIS_INVALIDES", "Le nombre de mois va de 0 à 720.");
        }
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
        if (s.retraiteAnticipeeDemandeeLe() != null
                && s.retraiteAnticipeeDemandeeLe().isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La demande de l'agent est datée dans le futur.");
        }
        verifierMois(s.moisCotisesAilleurs());
        verifierMois(s.moisSansCotisation());
        if (s.dateRetraitePrevue() != null) {
            verifierRetraite(echeances(a, s.moisCotisesAilleurs(), s.moisSansCotisation()), s.dateRetraitePrevue(),
                    s.retraiteAnticipeeDemandeeLe());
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
        p.setMoisCotisesAilleurs(s.moisCotisesAilleurs());
        p.setMoisSansCotisation(s.moisSansCotisation());
        p.setRetraiteAnticipeeDemandeeLe(s.retraiteAnticipeeDemandeeLe());
        p.setObservations(Textes.nettoyer(s.observations()));
    }

    public static Saisie saisieDe(ProtectionSociale p) {
        return new Saisie(p.getAssureur(), p.getNumeroAssurance(), p.getAssuranceDebut(), p.getAssuranceFin(),
                p.getNumeroPension(), p.getDateRetraitePrevue(), p.getMoisCotisesAilleurs(),
                p.getMoisSansCotisation(), p.getRetraiteAnticipeeDemandeeLe(), p.getObservations());
    }

    private void tracer(ActionAudit action, String resume, Agent a, ProtectionSociale p) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("protection_sociale", p.getId()).apres(Map.of("agent_id", a.getId())).construire());
    }
}
