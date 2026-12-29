package ht.arca.plateforme.rh.api;

import ht.arca.plateforme.rh.service.ImageSignature;
import ht.arca.plateforme.rh.service.ReceptionService;
import ht.arca.plateforme.rh.service.SignatureAgentService;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.ConnexionService;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Réceptions signées du Stock et du Patrimoine (Orelus, 28 déc. 2026). Chaque module donne ses remises et ses droits
 * ({@code RemisesASigner}). Les mots de passe sont vérifiés dans une transaction à part, pour que les échecs comptent.
 */
@RestController
@RequestMapping("/api/receptions/{objet}")
public class ReceptionControleur {

    private final ReceptionService service;
    private final ConnexionService connexion;
    private final DirectionDepot directions;

    public ReceptionControleur(ReceptionService service, ConnexionService connexion, DirectionDepot directions) {
        this.service = service;
        this.connexion = connexion;
        this.directions = directions;
    }

    @GetMapping
    public List<ReceptionService.Etat> etats(@PathVariable String objet, @RequestParam List<Long> ids) {
        return service.etats(objet, ids);
    }

    @GetMapping("/{id}/signature")
    public RecuVue lire(@PathVariable String objet, @PathVariable Long id) {
        ReceptionService.Recu r = service.lire(objet, id);
        return new RecuVue(r.signataire(), r.avecCompte(), r.exterieur(), ImageSignature.enAdresse(r.image()), r.aVerifier(), r.motifDoute(),
                ImageSignature.enAdresse(r.signatureDossier()), r.beneficiaire(), r.contenu(), r.remisPar(), r.signeLe());
    }

    @GetMapping("/{id}/agents")
    public List<AgentChoix> agents(@PathVariable String objet, @PathVariable Long id, @RequestParam(required = false) String q) {
        return service.agents(objet, id, q).stream().map(a -> new AgentChoix(a.getId(), a.getMatricule(), a.getNomComplet(),
                a.getDirectionId() == null ? null : directions.findById(a.getDirectionId()).map(Direction::getLibelle).orElse(null))).toList();
    }

    @GetMapping("/{id}/signature/modele")
    public SignatureAgentService.Modele modele(@PathVariable String objet, @PathVariable Long id, @RequestParam Long agentId) {
        return service.modele(objet, id, agentId);
    }

    /** Signature tracée sur l'écran de la personne qui remet. */
    @PostMapping("/{id}/signature")
    @ResponseStatus(HttpStatus.CREATED)
    public RecuVue signer(@PathVariable String objet, @PathVariable Long id, @RequestBody ReceptionService.Saisie s) {
        service.signerALEcran(objet, id, s);
        return lire(objet, id);
    }

    /** Même écran, mais la personne qui reçoit confirme avec son propre compte. */
    @PostMapping("/{id}/signature/compte")
    @ResponseStatus(HttpStatus.CREATED)
    public RecuVue signerAvecSonCompte(@PathVariable String objet, @PathVariable Long id, @RequestBody SaisieCompte s) {
        service.exigerRemise(objet, id);
        service.signerAvecSonCompte(objet, id, connexion.confirmerIdentite(s.identifiant(), s.motDePasse(), s.code()));
        return lire(objet, id);
    }

    /** La personne qui reçoit confirme depuis sa session, avec son mot de passe ou son code. */
    @PostMapping("/{id}/confirmation")
    @ResponseStatus(HttpStatus.CREATED)
    public RecuVue confirmer(@PathVariable String objet, @PathVariable Long id, @RequestBody SaisieConfirmation s) {
        service.exigerReception(objet, id);
        connexion.confirmerIdentite(CloisonnementService.utilisateurCourant().id(), s.signature());
        service.confirmer(objet, id);
        return lire(objet, id);
    }

    public record SaisieCompte(String identifiant, String motDePasse, String code) {
    }

    public record SaisieConfirmation(String signature) {
    }

    public record AgentChoix(Long id, String matricule, String nomComplet, String direction) {
    }

    public record RecuVue(String signataire, boolean avecCompte, boolean exterieur, String image, boolean aVerifier, String motifDoute,
                          String signatureDossier, String beneficiaire, String contenu, String remisPar, Instant signeLe) {
    }
}
