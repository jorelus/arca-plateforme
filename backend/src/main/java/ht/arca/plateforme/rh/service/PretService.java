package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.depot.BanqueDepot;
import ht.arca.plateforme.rh.depot.PretDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.Banque;
import ht.arca.plateforme.rh.domaine.Pret;
import ht.arca.plateforme.rh.domaine.TypePret;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prêts de l'agent (Orelus, 22 déc.) : à une banque, en précisant laquelle, ou internes. Même confidentialité
 * que la rémunération ; le journal note l'opération, jamais la banque ni le montant.
 */
@Service
public class PretService {

    private final PretDepot prets;
    private final BanqueDepot banques;
    private final DossierService dossiers;
    private final JournalAudit audit;
    private final Clock horloge;

    public PretService(PretDepot prets, BanqueDepot banques, DossierService dossiers, JournalAudit audit,
                       Clock horloge) {
        this.prets = prets;
        this.banques = banques;
        this.dossiers = dossiers;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Saisie(TypePret type, String banqueCode, BigDecimal montant, LocalDate datePret,
                         BigDecimal mensualite, LocalDate dateFin, BigDecimal soldeReleve, LocalDate soldeAu,
                         LocalDate rembourseLe) {
    }

    @Transactional(readOnly = true)
    public List<Pret> lister(Long agentId) {
        return prets.findByAgentIdOrderByIdDesc(dossiers.visible(agentId).getId());
    }

    /** Solde du jour et fin du remboursement. */
    public ReglesPret.Suivi suivi(Pret p) {
        return ReglesPret.au(LocalDate.now(horloge), p);
    }

    @Transactional
    public Pret ajouter(Long agentId, Saisie s) {
        Agent a = dossiers.gerable(agentId);
        valider(s, null);
        Pret p = new Pret(a.getId());
        appliquer(p, s);
        prets.save(p);
        tracer(ActionAudit.CREATION, "Prêt ajouté au dossier ", a, p);
        return p;
    }

    @Transactional
    public Pret modifier(Long agentId, Long pretId, Saisie s, Integer version) {
        Agent a = dossiers.gerable(agentId);
        Pret p = duDossier(a.getId(), pretId);
        Textes.verifierVersion(Pret.class, p.getVersion(), version);
        valider(s, p);
        appliquer(p, s);
        prets.flush();
        tracer(ActionAudit.MODIFICATION, "Prêt modifié dans le dossier ", a, p);
        return p;
    }

    @Transactional
    public void supprimer(Long agentId, Long pretId) {
        Agent a = dossiers.gerable(agentId);
        Pret p = duDossier(a.getId(), pretId);
        prets.delete(p);
        tracer(ActionAudit.ANNULATION, "Prêt retiré du dossier ", a, p);
    }

    Pret duDossier(Long agentId, Long pretId) {
        return prets.findById(pretId).filter(x -> x.getAgentId().equals(agentId))
                .orElseThrow(() -> ErreurMetier.introuvable("Prêt introuvable."));
    }

    /** {@code actuel} : le prêt modifié ; sa banque reste acceptée même si elle n'est plus dans la liste. */
    void valider(Saisie s, Pret actuel) {
        if (s.type() == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Précisez s'il s'agit d'un prêt à la banque ou d'un prêt interne.");
        }
        if (s.type() == TypePret.BANQUE) {
            String banque = Textes.nettoyer(s.banqueCode());
            if (banque == null) {
                throw new ErreurMetier("BANQUE_OBLIGATOIRE", "Choisissez la banque du prêt.");
            }
            boolean inchangee = actuel != null && Objects.equals(actuel.getBanqueCode(), banque);
            if (!inchangee && !banques.findById(banque).map(Banque::isActif).orElse(false)) {
                throw new ErreurMetier("BANQUE_INCONNUE", "Banque inconnue.");
            }
        }
        if (s.montant() == null || DossierService.montant(s.montant()).signum() <= 0
                || s.montant().compareTo(DossierService.MONTANT_MAX) > 0) {
            throw new ErreurMetier("MONTANT_INVALIDE", "Montant du prêt : un montant positif, en gourdes.");
        }
        if (s.mensualite() != null && (DossierService.montant(s.mensualite()).signum() <= 0
                || s.mensualite().compareTo(s.montant()) > 0)) {
            throw new ErreurMetier("MENSUALITE_INVALIDE", "La mensualité est positive et ne dépasse pas le montant du prêt.");
        }
        if ((s.soldeReleve() == null) != (s.soldeAu() == null)) {
            throw new ErreurMetier("SOLDE_INCOMPLET", "Indiquez le solde relevé et la date de ce relevé.");
        }
        if (s.soldeReleve() != null && (s.soldeReleve().signum() < 0
                || s.soldeReleve().compareTo(DossierService.MONTANT_MAX) > 0)) {
            throw new ErreurMetier("MONTANT_INVALIDE", "Solde relevé : un montant positif ou nul, en gourdes.");
        }
        LocalDate jour = LocalDate.now(horloge);
        if (s.soldeAu() != null && (s.soldeAu().isAfter(jour)
                || s.datePret() != null && s.soldeAu().isBefore(s.datePret()))) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Le relevé se situe entre la date du prêt et aujourd'hui.");
        }
        if (s.dateFin() != null && s.datePret() != null && s.dateFin().isBefore(s.datePret())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "La fin prévue suit la date du prêt.");
        }
        if (s.datePret() != null && s.datePret().isAfter(jour) || s.rembourseLe() != null && s.rembourseLe().isAfter(jour)) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Les dates du prêt ne peuvent pas être dans le futur.");
        }
        if (s.datePret() != null && s.rembourseLe() != null && s.rembourseLe().isBefore(s.datePret())) {
            throw new ErreurMetier("DATES_INCOHERENTES", "Le remboursement suit la date du prêt.");
        }
    }

    private static void appliquer(Pret p, Saisie s) {
        p.setType(s.type());
        p.setBanqueCode(s.type() == TypePret.BANQUE ? s.banqueCode().trim() : null);
        p.setMontant(DossierService.montant(s.montant()));
        p.setDatePret(s.datePret());
        p.setMensualite(DossierService.montant(s.mensualite()));
        p.setDateFin(s.dateFin());
        p.setSoldeReleve(DossierService.montant(s.soldeReleve()));
        p.setSoldeAu(s.soldeAu());
        p.setRembourseLe(s.rembourseLe());
    }

    public static Saisie saisieDe(Pret p) {
        return new Saisie(p.getType(), p.getBanqueCode(), p.getMontant(), p.getDatePret(),
                p.getMensualite(), p.getDateFin(), p.getSoldeReleve(), p.getSoldeAu(), p.getRembourseLe());
    }

    private void tracer(ActionAudit action, String resume, Agent a, Pret p) {
        audit.enregistrer(EvenementAudit.de(Module.RH, action, resume + a.getMatricule())
                .entite("pret", p.getId()).apres(Map.of("agent_id", a.getId())).construire());
    }
}
