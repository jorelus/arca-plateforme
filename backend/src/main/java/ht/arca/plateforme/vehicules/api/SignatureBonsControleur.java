package ht.arca.plateforme.vehicules.api;

import ht.arca.plateforme.rh.service.ImageSignature;
import ht.arca.plateforme.rh.service.SignatureAgentService;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.ConnexionService;
import ht.arca.plateforme.vehicules.domaine.SignatureBons;
import ht.arca.plateforme.vehicules.service.SignatureBonsService;
import ht.arca.plateforme.vehicules.service.SignatureBonsService.Genre;
import java.time.Instant;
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
 * Signature de la réception des bons (Orelus, 28 déc. 2026). Les mots de passe sont vérifiés dans une transaction à part,
 * pour que les échecs comptent ; ils ne sont ni gardés ni écrits au journal, et n'ouvrent aucune session.
 */
@RestController
@RequestMapping("/api/vehicules/{remises:dotations|bons}/{id}")
public class SignatureBonsControleur {

    private final SignatureBonsService service;
    private final ConnexionService connexion;

    public SignatureBonsControleur(SignatureBonsService service, ConnexionService connexion) {
        this.service = service;
        this.connexion = connexion;
    }

    @GetMapping("/signature")
    public SignatureVue lire(@PathVariable String remises, @PathVariable Long id) {
        return vue(service.lire(genre(remises), id));
    }

    /** Signature du dossier RH et photo de la personne, à comparer avant d'accepter sa signature à l'écran. */
    @GetMapping("/signature/modele")
    public SignatureAgentService.Modele modele(@PathVariable String remises, @PathVariable Long id, @RequestParam Long agentId) {
        return service.modele(genre(remises), id, agentId);
    }

    /** Signature tracée sur l'écran de la personne qui remet les bons. */
    @PostMapping("/signature")
    @ResponseStatus(HttpStatus.CREATED)
    public SignatureVue signer(@PathVariable String remises, @PathVariable Long id, @RequestBody SignatureBonsService.SaisieSignature s) {
        return vue(service.signerALEcran(genre(remises), id, s));
    }

    /** Même écran, mais la personne qui reçoit confirme avec son propre compte. */
    @PostMapping("/signature/compte")
    @ResponseStatus(HttpStatus.CREATED)
    public SignatureVue signerAvecSonCompte(@PathVariable String remises, @PathVariable Long id, @RequestBody SaisieCompte s) {
        service.exigerRemise(genre(remises), id, s.version());
        Long signataire = connexion.confirmerIdentite(s.identifiant(), s.motDePasse(), s.code());
        return vue(service.signerAvecSonCompte(genre(remises), id, s.version(), signataire));
    }

    /** La personne qui reçoit confirme depuis sa session, avec son mot de passe ou son code. */
    @PostMapping("/confirmation")
    @ResponseStatus(HttpStatus.CREATED)
    public SignatureVue confirmer(@PathVariable String remises, @PathVariable Long id, @RequestBody SaisieConfirmation s) {
        service.exigerReception(genre(remises), id, s.version());
        connexion.confirmerIdentite(CloisonnementService.utilisateurCourant().id(), s.signature());
        return vue(service.confirmer(genre(remises), id, s.version()));
    }

    private static Genre genre(String remises) {
        return remises.equals("bons") ? Genre.BON : Genre.DOTATION;
    }

    private SignatureVue vue(SignatureBons s) {
        return new SignatureVue(s.getSignataire(), s.getUtilisateurId() != null, s.getAgentId() == null && s.getUtilisateurId() == null,
                ImageSignature.enAdresse(s.getImage()), s.isAVerifier(), s.getMotifDoute(),
                ImageSignature.enAdresse(service.signatureDuDossier(s)),
                s.getBeneficiaire(), s.getBons(), s.getMontant(), s.getRemisPar(), s.getSigneLe());
    }

    /** {@code code} : code à 6 chiffres, demandé si le compte a la double authentification. */
    public record SaisieCompte(String identifiant, String motDePasse, String code, Integer version) {
    }

    /** {@code signature} : mot de passe ou code de l'agent connecté. */
    public record SaisieConfirmation(String signature, Integer version) {
    }

    /**
     * {@code image} : tracée à l'écran, ou celle du dossier RH apposée quand la personne a confirmé avec son compte.
     * {@code signatureDossier} : donnée en cas de doute, à ceux qui consultent le parc.
     */
    public record SignatureVue(String signataire, boolean avecCompte, boolean exterieur, String image, boolean aVerifier, String motifDoute,
                               String signatureDossier, String beneficiaire, String bons,
                               long montant, String remisPar, Instant signeLe) {
    }
}
