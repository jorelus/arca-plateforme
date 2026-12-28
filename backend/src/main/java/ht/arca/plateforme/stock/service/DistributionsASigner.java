package ht.arca.plateforme.stock.service;

import ht.arca.plateforme.rh.service.RemisesASigner;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.stock.depot.DistributionDotationDepot;
import ht.arca.plateforme.stock.domaine.DistributionDotation;
import ht.arca.plateforme.stock.domaine.Dotation;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Dotations régulières remises à un service (l'eau, par exemple) : la personne qui vient les chercher signe. */
@Component
class DistributionsASigner implements RemisesASigner {

    private final DistributionDotationDepot distributions;
    private final DirectionDepot directions;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;

    DistributionsASigner(DistributionDotationDepot distributions, DirectionDepot directions, CloisonnementService cloisonnement,
                         DroitsService droits) {
        this.distributions = distributions;
        this.directions = directions;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
    }

    @Override
    public String objet() {
        return "distributions";
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Remise> trouver(Long id) {
        return distributions.findById(id).map(this::remise);
    }

    private Remise remise(DistributionDotation r) {
        Dotation d = r.getDotation();
        Long magasin = d.getMagasin().getDirectionId();
        return new Remise(Module.STOCK, directions.findById(d.getDirectionId()).map(Direction::getLibelle).orElse("?"),
                d.getArticle().getLibelle() + " : " + r.getQuantite() + " " + d.getArticle().getUnite() + " (dotation " + r.getPeriode() + ")",
                null, r.getCreePar(), true, cloisonnement.perimetre(PermissionsStock.GERER).couvre(magasin), false,
                cloisonnement.perimetre(PermissionsStock.CONSULTER).couvre(magasin),
                droits.titulaires(PermissionsStock.DEMANDE_VALIDER_DIRECTION, magasin));
    }
}
