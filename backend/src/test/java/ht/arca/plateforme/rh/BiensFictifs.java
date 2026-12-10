package ht.arca.plateforme.rh;

import ht.arca.plateforme.rh.service.BiensAffectes;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Biens affectés fictifs, en attendant les modules Patrimoine et Véhicules (RG-26) : un test
 * déclare les biens d'un agent, la clôture du départ doit attendre qu'ils soient rendus.
 */
@Component
public class BiensFictifs implements BiensAffectes {

    static final Map<Long, List<Bien>> PAR_AGENT = new ConcurrentHashMap<>();

    @Override
    public List<Bien> aRestituer(Long agentId, Long utilisateurId) {
        return PAR_AGENT.getOrDefault(agentId, List.of());
    }
}
