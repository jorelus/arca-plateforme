package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.DemandeVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.SignalementVehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.SignalementVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutDemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.TypeSignalement;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Problèmes signalés par ceux qui utilisent un véhicule (Orelus, 23 déc. 2026) : bruit, voyant, fuite. Le
 * véhicule passe tout de suite dans la liste à entretenir, sans attendre l'échéance.
 */
@Service
public class SignalementService {

    private final SignalementVehiculeDepot depot;
    private final VehiculeService vehicules;
    private final AffectationVehiculeDepot affectations;
    private final DemandeVehiculeDepot demandes;
    private final ParcService parc;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;

    public SignalementService(SignalementVehiculeDepot depot, VehiculeService vehicules, AffectationVehiculeDepot affectations,
                              DemandeVehiculeDepot demandes, ParcService parc, CloisonnementService cloisonnement,
                              DroitsService droits, NotificationService notifications, JournalAudit audit) {
        this.depot = depot;
        this.vehicules = vehicules;
        this.affectations = affectations;
        this.demandes = demandes;
        this.parc = parc;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
    }

    /** Signale un problème, par la logistique ou celui qui utilise le véhicule. */
    @Transactional
    public SignalementVehicule signaler(Long vehiculeId, TypeSignalement type, String description) {
        if (!parc.peutGerer() && !utilise(vehiculeId)) {
            throw ErreurMetier.introuvable("Véhicule introuvable.");
        }
        return inscrire(vehicules.enUsage(vehiculeId), Saisies.present(type, "Problème"),
                Saisies.obligatoire(description, 1000, "Description"));
    }

    /** L'appelant a contrôlé les droits. */
    SignalementVehicule inscrire(Vehicule v, TypeSignalement type, String description) {
        SignalementVehicule s = depot.save(new SignalementVehicule(v.getId(), type, description, droits.aujourdhui()));
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.CREATION, "Problème signalé sur le véhicule " + v.getLibelle())
                .entite("signalement_vehicule", s.getId()).construire());
        Set<Long> comptes = new LinkedHashSet<>(parc.gestionnaires());
        comptes.remove(CloisonnementService.utilisateurCourant().id());
        notifications.notifierTous(comptes, Module.VEHICULES, "PROBLEME_VEHICULE", "Problème signalé : " + v.getLibelle(),
                type.getLibelle() + ". " + description, "/vehicules/parc/" + v.getId());
        return s;
    }

    /** La logistique dit ce qu'elle a fait ; celui qui a signalé l'apprend. */
    @Transactional
    public SignalementVehicule traiter(Long id, String suite) {
        parc.exigerGestion();
        SignalementVehicule s = depot.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Signalement introuvable."));
        if (s.getTraiteLe() != null) {
            throw new ErreurMetier("DEJA_TRAITE", "Ce signalement est déjà traité.");
        }
        s.traiter(Saisies.obligatoire(suite, 500, "Suite donnée"), droits.aujourdhui());
        Vehicule v = vehicules.trouver(s.getVehiculeId());
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION, "Signalement traité sur le véhicule " + v.getLibelle())
                .entite("signalement_vehicule", id).construire());
        if (s.getCreePar() != null && !s.getCreePar().equals(CloisonnementService.utilisateurCourant().id())) {
            notifications.notifier(s.getCreePar(), Module.VEHICULES, "SIGNALEMENT_TRAITE", "Problème traité : " + v.getLibelle(),
                    s.getSuite(), "/vehicules/mes-missions");
        }
        return depot.saveAndFlush(s);
    }

    @Transactional(readOnly = true)
    public List<SignalementVehicule> duVehicule(Long vehiculeId) {
        parc.exigerConsultation();
        return depot.findByVehiculeIdOrderByDateDescIdDesc(vehiculeId);
    }

    /** Le véhicule est confié à l'agent, il le conduit en mission, ou il suit les véhicules de l'entité. */
    boolean utilise(Long vehiculeId) {
        Agent moi = vehicules.moi();
        Long agent = moi == null ? null : moi.getId();
        boolean confie = affectations.findByVehiculeIdAndDateFinIsNull(vehiculeId)
                .filter(a -> a.getDirectionId() != null
                        ? cloisonnement.perimetre(PermissionsVehicules.BONS_ENTITE).couvre(a.getDirectionId())
                        : Objects.equals(a.getAgentId(), agent)).isPresent();
        return confie || (agent != null && demandes.findByVehiculeIdAndStatut(vehiculeId, StatutDemandeVehicule.ATTRIBUEE).stream()
                .anyMatch(d -> agent.equals(d.getConducteurId())));
    }
}
