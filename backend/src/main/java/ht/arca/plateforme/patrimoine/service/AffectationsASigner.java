package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.patrimoine.depot.AffectationDepot;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.domaine.Affectation;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.TypeBeneficiaire;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.service.RemisesASigner;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.stock.service.PermissionsStock;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Biens confiés à un agent, à un service ou à une direction ; un bien posé dans un lieu n'est reçu par personne. */
@Component
class AffectationsASigner implements RemisesASigner {

    private final AffectationDepot affectations;
    private final BienDepot biens;
    private final BienService service;
    private final Beneficiaires beneficiaires;
    private final AgentDepot agents;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;

    AffectationsASigner(AffectationDepot affectations, BienDepot biens, BienService service, Beneficiaires beneficiaires,
                        AgentDepot agents, CloisonnementService cloisonnement, DroitsService droits) {
        this.affectations = affectations;
        this.biens = biens;
        this.service = service;
        this.beneficiaires = beneficiaires;
        this.agents = agents;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
    }

    @Override
    public String objet() {
        return "affectations";
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Remise> trouver(Long id) {
        return affectations.findById(id).filter(a -> a.getTypeBeneficiaire() != TypeBeneficiaire.LIEU).map(this::remise);
    }

    private Remise remise(Affectation a) {
        Bien b = biens.findById(a.getBienId()).orElseThrow();
        Long moi = CloisonnementService.utilisateurCourant().id();
        boolean pourMoi = a.getAgentId() != null && agents.findById(a.getAgentId()).filter(x -> moi.equals(x.getUtilisateurId())).isPresent();
        String serie = b.getNumeroSerie() == null ? "" : ", n° de série " + b.getNumeroSerie();
        return new Remise(Module.PATRIMOINE, beneficiaires.libelle(a), b.getNumeroInventaire() + " · " + b.getLibelle() + serie,
                a.getAgentId(), a.getCreePar(), a.estEnCours(), service.peutGerer(b), pourMoi,
                cloisonnement.perimetre(PermissionsPatrimoine.CONSULTER).couvre(b.getDirectionId()),
                // Le directeur dont relève le service qui gère le bien.
                b.getDirectionId() == null ? List.of() : droits.titulaires(PermissionsStock.DEMANDE_VALIDER_DIRECTION, b.getDirectionId()));
    }
}
