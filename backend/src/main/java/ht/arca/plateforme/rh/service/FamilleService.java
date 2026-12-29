package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.ProcheDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.EtatCivil;
import ht.arca.plateforme.rh.domaine.LienProche;
import ht.arca.plateforme.rh.domaine.Proche;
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
 * Famille de l'agent (Orelus, 22 déc.) ; le contact d'urgence reste dans la fiche d'identité. Mêmes règles
 * d'accès que le dossier ;
 * le journal note l'opération et le lien, jamais le nom du proche.
 */
@Service
public class FamilleService {

    /** Un enfant majeur y a droit jusqu'à cet âge s'il étudie (art. 12). */
    private static final int AGE_LIMITE_ENFANT = 25;

    private final ProcheDepot proches;
    private final DossierService dossiers;
    private final JournalAudit audit;
    private final Clock horloge;

    public FamilleService(ProcheDepot proches, DossierService dossiers, JournalAudit audit, Clock horloge) {
        this.proches = proches;
        this.dossiers = dossiers;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(LienProche lien, String nom, String prenom, String sexe, LocalDate dateNaissance,
                         String telephone, boolean aCharge, boolean beneficiairePension, boolean incapacite,
                         String observations) {
    }

    @Transactional(readOnly = true)
    public List<Proche> lister(Long agentId) {
        return proches.findByAgentIdOrderByIdAsc(dossiers.visible(agentId).getId());
    }

    /** Ajoute un proche au dossier. */
    @Transactional
    public Proche ajouter(Long agentId, Saisie s) {
        Agent a = dossiers.gerable(agentId);
        valider(a, s);
        Proche p = new Proche(a.getId());
        appliquer(p, s);
        proches.save(p);
        tracer(ActionAudit.CREATION, "Proche ajouté au dossier ", a, p);
        return p;
    }

    /** Modifie un proche du dossier. */
    @Transactional
    public Proche modifier(Long agentId, Long procheId, Saisie s, Integer version) {
        Agent a = dossiers.gerable(agentId);
        Proche p = duDossier(a.getId(), procheId);
        Textes.verifierVersion(Proche.class, p.getVersion(), version);
        valider(a, s);
        appliquer(p, s);
        proches.flush();
        tracer(ActionAudit.MODIFICATION, "Proche modifié dans le dossier ", a, p);
        return p;
    }

    /** Retire un proche du dossier ; le retrait reste au journal d'audit. */
    @Transactional
    public void supprimer(Long agentId, Long procheId) {
        Agent a = dossiers.gerable(agentId);
        Proche p = duDossier(a.getId(), procheId);
        proches.delete(p);
        tracer(ActionAudit.ANNULATION, "Proche retiré du dossier ", a, p);
    }

    Proche duDossier(Long agentId, Long procheId) {
        return proches.findById(procheId).filter(x -> x.getAgentId().equals(agentId))
                .orElseThrow(() -> ErreurMetier.introuvable("Proche introuvable."));
    }

    /** Contrôle la saisie d'un proche. */
    void valider(Agent a, Saisie s) {
        if (s.lien() == null || Textes.nettoyer(s.nom()) == null || Textes.nettoyer(s.prenom()) == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Le lien, le nom et le prénom sont obligatoires.");
        }
        String sexe = Textes.nettoyer(s.sexe());
        if (sexe != null && !sexe.equals("F") && !sexe.equals("M")) {
            throw new ErreurMetier("SEXE_INVALIDE", "Sexe : F ou M.");
        }
        if (s.dateNaissance() != null && s.dateNaissance().isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La date de naissance est dans le futur.");
        }
        DossierService.controlerTelephone(s.telephone(), "Téléphone");
        if (s.beneficiairePension()) {
            verifierBeneficiaire(a, s);
        }
    }

    /** Ayants droit de la réversion : conjoint marié, enfants (décret du 9 octobre 2015, art. 2, 17 et art. 12). */
    private void verifierBeneficiaire(Agent a, Saisie s) {
        switch (s.lien()) {
            case CONJOINT -> {
                if (a.getEtatCivil() != null && a.getEtatCivil() != EtatCivil.MARIE) {
                    throw new ErreurMetier("BENEFICIAIRE_NON_PREVU", "Seul le conjoint marié reçoit la pension : "
                            + "l'état civil du dossier n'est pas « marié(e) » (décret du 9 octobre 2015, art. 2 et 12).");
                }
            }
            case ENFANT -> {
                if (s.dateNaissance() == null) {
                    throw new ErreurMetier("NAISSANCE_MANQUANTE",
                            "Indiquez la date de naissance de l'enfant : son droit à la pension en dépend.");
                }
                if (!s.incapacite() && !s.dateNaissance().plusYears(AGE_LIMITE_ENFANT).isAfter(LocalDate.now(horloge))) {
                    throw new ErreurMetier("BENEFICIAIRE_NON_PREVU", "Un enfant reçoit la pension jusqu'à 25 ans, sauf "
                            + "incapacité absolue de travailler (décret du 9 octobre 2015, art. 12).");
                }
            }
            default -> throw new ErreurMetier("BENEFICIAIRE_NON_PREVU", "La pension ne peut aller qu'au conjoint marié et "
                    + "aux enfants (décret du 9 octobre 2015, art. 12).");
        }
    }

    /** Reporte la saisie sur le proche. */
    private static void appliquer(Proche p, Saisie s) {
        p.setLien(s.lien());
        p.setNom(s.nom().trim());
        p.setPrenom(s.prenom().trim());
        p.setSexe(Textes.nettoyer(s.sexe()));
        p.setDateNaissance(s.dateNaissance());
        p.setTelephone(Textes.nettoyer(s.telephone()));
        p.setACharge(s.aCharge());
        p.setBeneficiairePension(s.beneficiairePension());
        p.setIncapacite(s.lien() == LienProche.ENFANT && s.incapacite());
        p.setObservations(Textes.nettoyer(s.observations()));
    }

    public static Saisie saisieDe(Proche p) {
        return new Saisie(p.getLien(), p.getNom(), p.getPrenom(), p.getSexe(), p.getDateNaissance(),
                p.getTelephone(), p.isACharge(), p.isBeneficiairePension(), p.isIncapacite(), p.getObservations());
    }

    /** Trace l'action dans le journal d'audit. */
    private void tracer(ActionAudit action, String resume, Agent a, Proche p) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("proche", p.getId())
                .apres(Map.of("agent_id", a.getId(), "lien", p.getLien().name(),
                        "beneficiaire_pension", p.isBeneficiairePension()))
                .construire());
    }
}
