package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.patrimoine.depot.LieuDepot;
import ht.arca.plateforme.patrimoine.domaine.Affectation;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Nom lisible du bénéficiaire d'une affectation, pour les écrans. */
@Component
public class Beneficiaires {

    private final AgentDepot agents;
    private final DirectionDepot directions;
    private final LieuDepot lieux;

    public Beneficiaires(AgentDepot agents, DirectionDepot directions, LieuDepot lieux) {
        this.agents = agents;
        this.directions = directions;
        this.lieux = lieux;
    }

    /** Nom du bénéficiaire : agent avec son matricule, entité ou lieu. */
    @Transactional(readOnly = true)
    public String libelle(Affectation a) {
        return switch (a.getTypeBeneficiaire()) {
            case AGENT -> agents.findById(a.getAgentId())
                    .map(ag -> ag.getNomComplet() + " (" + ag.getMatricule() + ")").orElse("Agent");
            case DIRECTION -> directions.findById(a.getDirectionId()).map(d -> d.getLibelle()).orElse("Entité");
            case LIEU -> lieux.findById(a.getLieuId()).map(l -> l.getLibelle()).orElse("Lieu");
        };
    }

    @Transactional(readOnly = true)
    public String agent(Long id) {
        return agents.findById(id).map(ag -> ag.getNomComplet() + " (" + ag.getMatricule() + ")").orElse("Agent");
    }

    @Transactional(readOnly = true)
    public String direction(Long id) {
        return id == null ? null : directions.findById(id).map(d -> d.getLibelle()).orElse(null);
    }

    @Transactional(readOnly = true)
    public String lieu(Long id) {
        return id == null ? null : lieux.findById(id).map(l -> l.getLibelle()).orElse(null);
    }
}
