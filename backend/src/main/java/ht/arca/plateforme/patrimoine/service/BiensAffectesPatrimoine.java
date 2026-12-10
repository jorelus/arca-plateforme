package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.rh.service.BiensAffectes;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * RG-26 : le module RH ne clôture le départ d'un agent qu'une fois rendus les biens que le
 * Patrimoine lui a confiés. Les biens affectés à son service ou à un lieu ne comptent pas.
 */
@Component
public class BiensAffectesPatrimoine implements BiensAffectes {

    private final AffectationService affectations;

    public BiensAffectesPatrimoine(AffectationService affectations) {
        this.affectations = affectations;
    }

    @Override
    public List<Bien> aRestituer(Long agentId, Long utilisateurId) {
        return affectations.confiesA(agentId).stream()
                .map(c -> new Bien("PATRIMOINE", c.bien().getNumeroInventaire(), c.bien().getLibelle()))
                .toList();
    }
}
