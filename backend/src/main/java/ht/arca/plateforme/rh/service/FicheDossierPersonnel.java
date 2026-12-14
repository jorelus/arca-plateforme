package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.service.FicheTenueAilleurs;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Le dossier du personnel tient la fiche du compte qui lui est relié (saisie unique, Orelus 14 déc.). */
@Component
public class FicheDossierPersonnel implements FicheTenueAilleurs {

    private final AgentDepot agents;

    public FicheDossierPersonnel(AgentDepot agents) {
        this.agents = agents;
    }

    @Override
    public Optional<String> referenceDe(Long utilisateurId) {
        return utilisateurId == null ? Optional.empty() : agents.findByUtilisateurId(utilisateurId).map(Agent::getMatricule);
    }
}
