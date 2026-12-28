package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.rh.service.BiensAffectes;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import java.util.List;
import org.springframework.stereotype.Component;

/** RG-26 : le départ d'un agent n'est clôturé qu'une fois rendu le véhicule qui lui est affecté. */
@Component
public class BiensAffectesVehicules implements BiensAffectes {

    private final AffectationVehiculeDepot affectations;
    private final VehiculeService vehicules;

    public BiensAffectesVehicules(AffectationVehiculeDepot affectations, VehiculeService vehicules) {
        this.affectations = affectations;
        this.vehicules = vehicules;
    }

    /** Véhicules encore affectés à l'agent, à rendre avant son départ. */
    @Override
    public List<Bien> aRestituer(Long agentId, Long utilisateurId) {
        return affectations.findByAgentIdAndDateFinIsNull(agentId).stream()
                .map(a -> vehicules.trouver(a.getVehiculeId()))
                .map(v -> new Bien("VEHICULES", v.getImmatriculation(), v.getMarque() + " " + v.getModele()))
                .toList();
    }
}
