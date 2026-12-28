package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.service.RemisesASigner;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.stock.depot.EtapeDemandeDepot;
import ht.arca.plateforme.stock.domaine.Demande;
import ht.arca.plateforme.stock.domaine.EtapeDemande;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Articles remis pour une demande de fournitures : chaque service, même partiel, se signe. */
@Component
class ServicesASigner implements RemisesASigner {

    private final EtapeDemandeDepot etapes;
    private final DirectionDepot directions;
    private final AgentDepot agents;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;

    ServicesASigner(EtapeDemandeDepot etapes, DirectionDepot directions, AgentDepot agents, CloisonnementService cloisonnement,
                    DroitsService droits) {
        this.etapes = etapes;
        this.directions = directions;
        this.agents = agents;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
    }

    @Override
    public String objet() {
        return "services";
    }

    /** Un service d'avant V3_08 ne dit pas ce qu'il a remis : il ne se signe pas. */
    @Override
    @Transactional(readOnly = true)
    public Optional<Remise> trouver(Long id) {
        return etapes.findById(id).filter(e -> e.getArticlesRemis() != null).map(this::remise);
    }

    private Remise remise(EtapeDemande e) {
        Demande d = e.getDemande();
        Long magasin = d.getMagasin().getDirectionId();
        String service = directions.findById(d.getDirectionId()).map(Direction::getLibelle).orElse("?");
        return new Remise(Module.STOCK, service + ", demande n° " + d.getId(), e.getArticlesRemis(),
                agents.findByUtilisateurId(d.getDemandeurId()).map(Agent::getId).orElse(null), e.getAuteurId(), true,
                cloisonnement.perimetre(PermissionsStock.GERER).couvre(magasin),
                d.getDemandeurId().equals(CloisonnementService.utilisateurCourant().id()),
                cloisonnement.perimetre(PermissionsStock.CONSULTER).couvre(magasin),
                droits.titulaires(PermissionsStock.DEMANDE_VALIDER_DIRECTION, magasin));
    }
}
