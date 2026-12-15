package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.FicheTenueAilleurs;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Le dossier du personnel tient la fiche du compte qui lui est relié (saisie unique, Orelus 14 déc.). */
@Component
public class FicheDossierPersonnel implements FicheTenueAilleurs {

    private final AgentDepot agents;
    private final JournalAudit audit;

    public FicheDossierPersonnel(AgentDepot agents, JournalAudit audit) {
        this.agents = agents;
        this.audit = audit;
    }

    @Override
    public Optional<String> referenceDe(Long utilisateurId) {
        return utilisateurId == null ? Optional.empty() : agents.findByUtilisateurId(utilisateurId).map(Agent::getMatricule);
    }

    /**
     * Seule exception à la saisie unique : l'administrateur de la plateforme peut changer le poste depuis le compte
     * (Orelus, 15 déc.). Le poste est écrit dans le dossier, et le journal RH le trace.
     */
    @Override
    public void changerFonction(Long utilisateurId, String fonction) {
        if (utilisateurId == null) {
            return;
        }
        agents.findByUtilisateurId(utilisateurId).ifPresent(a -> {
            String nouveau = Textes.nettoyer(fonction);
            if (Objects.equals(nouveau, a.getPoste())) {
                return;
            }
            Map<String, Object> avant = new HashMap<>();
            avant.put("poste", a.getPoste());
            Map<String, Object> apres = new HashMap<>();
            apres.put("poste", nouveau);
            a.setPoste(nouveau);
            audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                            "Poste de l'agent " + a.getMatricule() + " changé par l'administrateur de la plateforme")
                    .entite("agent", a.getId())
                    .avant(avant)
                    .apres(apres)
                    .construire());
        });
    }
}
