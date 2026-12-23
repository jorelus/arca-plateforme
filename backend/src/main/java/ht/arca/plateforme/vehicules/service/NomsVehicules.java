package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.DotationCarburant;
import ht.arca.plateforme.vehicules.domaine.TypeAffectataire;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Noms lisibles des agents, des entités et des comptes, pour les écrans et les messages. */
@Component
@Transactional(readOnly = true)
public class NomsVehicules {

    private final AgentDepot agents;
    private final DirectionDepot directions;
    private final UtilisateurDepot utilisateurs;

    public NomsVehicules(AgentDepot agents, DirectionDepot directions, UtilisateurDepot utilisateurs) {
        this.agents = agents;
        this.directions = directions;
        this.utilisateurs = utilisateurs;
    }

    public String agent(Long id) {
        return id == null ? null : agents.findById(id).map(a -> a.getNomComplet()).orElse("Agent");
    }

    public String direction(Long id) {
        return id == null ? null : directions.findById(id).map(d -> d.getLibelle()).orElse("Entité");
    }

    public String compte(Long id) {
        return id == null ? null : utilisateurs.findById(id).map(u -> u.getNomComplet()).orElse("Compte");
    }

    public String beneficiaire(DotationCarburant d) {
        return d.getDirectionId() != null ? direction(d.getDirectionId())
                : d.getAgentId() != null ? agent(d.getAgentId()) : d.getMembreConseil();
    }

    public String affectataire(AffectationVehicule a) {
        return a.getTypeBeneficiaire() == TypeAffectataire.AGENT ? agent(a.getAgentId()) : direction(a.getDirectionId());
    }
}
