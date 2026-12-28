package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.securite.Authentifications;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.ConnexionEnCours;
import ht.arca.plateforme.socle.service.ConnexionService;
import ht.arca.plateforme.socle.service.ConnexionService.ConfigurationTotp;
import ht.arca.plateforme.socle.service.EtapeConnexion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import ht.arca.plateforme.socle.service.AppareilsDeConfiance;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Connexion en plusieurs étapes : mot de passe, puis selon le compte code à 6 chiffres,
 * remplacement du mot de passe provisoire et enregistrement de l'application d'authentification.
 * Chaque réponse indique l'étape suivante ; l'utilisateur n'est connecté qu'à la fin.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthControleur {

    static final String ATTRIBUT_CONNEXION = "arca.connexion-en-cours";

    private final ConnexionService connexions;
    private final ht.arca.plateforme.socle.service.ApercuService apercus;
    private final AppareilsDeConfiance appareils;
    private final boolean cookieSecurise;
    private final SecurityContextRepository depotContexte;

    private final int dureeInactiviteMax;

    public AuthControleur(ConnexionService connexions, ht.arca.plateforme.socle.service.ApercuService apercus,
                          AppareilsDeConfiance appareils, SecurityContextRepository depotContexte,
                          @Value("${server.servlet.session.timeout:30m}") Duration dureeSession,
                          @Value("${server.servlet.session.cookie.secure:true}") boolean cookieSecurise) {
        this.connexions = connexions;
        this.apercus = apercus;
        this.appareils = appareils;
        this.cookieSecurise = cookieSecurise;
        this.depotContexte = depotContexte;
        this.dureeInactiviteMax = (int) dureeSession.toSeconds();
    }

    /** État de la session ; sert aussi à obtenir le jeton CSRF au chargement de l'interface. */
    @GetMapping("/session")
    public EtatSession session(HttpServletRequest requete) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u) {
            return EtatSession.connecte(u, dureeInactiviteMax);
        }
        HttpSession session = requete.getSession(false);
        ConnexionEnCours enCours = session == null ? null : (ConnexionEnCours) session.getAttribute(ATTRIBUT_CONNEXION);
        return enCours == null ? EtatSession.deconnecte() : EtatSession.etape(enCours.etapeCourante(), appareils.jours());
    }

    /** Première étape de la connexion : identifiant et mot de passe. La réponse dit quelle étape reste à franchir. */
    @PostMapping("/connexion")
    public EtatSession connexion(@Valid @RequestBody DemandeConnexion demande,
                                 @CookieValue(name = AppareilsDeConfiance.COOKIE, required = false) String jetonAppareil,
                                 HttpServletRequest requete, HttpServletResponse reponse) {
        ConnexionEnCours enCours = connexions.verifierMotDePasse(demande.identifiant(), demande.motDePasse(),
                jetonAppareil);
        // Toute connexion antérieure dans ce navigateur est abandonnée, et l'identifiant de
        // session change après la vérification du mot de passe (fixation de session).
        SecurityContextHolder.clearContext();
        HttpSession session = requete.getSession(true);
        session.removeAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        requete.changeSessionId();
        session.setAttribute(ATTRIBUT_CONNEXION, enCours);
        return avancer(enCours, requete, reponse);
    }

    /** Vérifie le code à 6 chiffres et, si l'agent le demande, mémorise l'appareil dans un cookie protégé. */
    @PostMapping("/totp/verification")
    public EtatSession verifierTotp(@Valid @RequestBody DemandeCode demande,
                                    HttpServletRequest requete, HttpServletResponse reponse) {
        ConnexionEnCours enCours = connexionEnCours(requete);
        connexions.verifierCodeTotp(enCours, demande.code());
        if (Boolean.TRUE.equals(demande.seSouvenir())) {
            connexions.jetonAppareil(enCours).ifPresent(jeton -> reponse.addHeader(HttpHeaders.SET_COOKIE,
                    ResponseCookie.from(AppareilsDeConfiance.COOKIE, jeton)
                            .httpOnly(true).secure(cookieSecurise).sameSite("Strict").path("/api/auth")
                            .maxAge(appareils.duree()).build().toString()));
        }
        return avancer(enCours, requete, reponse);
    }

    @PostMapping("/totp/configuration")
    public ConfigurationTotp preparerTotp(HttpServletRequest requete) {
        ConnexionEnCours enCours = connexionEnCours(requete);
        ConfigurationTotp config = connexions.preparerTotp(enCours);
        requete.getSession().setAttribute(ATTRIBUT_CONNEXION, enCours);
        return config;
    }

    @PostMapping("/totp/activation")
    public EtatSession activerTotp(@Valid @RequestBody DemandeCode demande,
                                   HttpServletRequest requete, HttpServletResponse reponse) {
        ConnexionEnCours enCours = connexionEnCours(requete);
        connexions.activerTotp(enCours, demande.code());
        return avancer(enCours, requete, reponse);
    }

    /**
     * Pendant la connexion : remplace le mot de passe provisoire. Une fois connecté :
     * changement volontaire, avec l'ancien mot de passe (SOC-13).
     */
    @PostMapping("/mot-de-passe")
    public EtatSession changerMotDePasse(@Valid @RequestBody DemandeChangementMotDePasse demande,
                                         HttpServletRequest requete, HttpServletResponse reponse) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u) {
            connexions.changerMotDePasse(u.id(), demande.ancien(), demande.nouveau());
            return EtatSession.connecte(u, dureeInactiviteMax);
        }
        ConnexionEnCours enCours = connexionEnCours(requete);
        connexions.remplacerMotDePasseProvisoire(enCours, demande.nouveau());
        return avancer(enCours, requete, reponse);
    }

    /** Ferme la session. En aperçu, c'est la fin de l'aperçu qui est tracée, au nom de l'administrateur. */
    @PostMapping("/deconnexion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deconnexion(HttpServletRequest requete) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u && u.enApercu()) {
            apercus.terminerParDeconnexion(u);
        } else if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u) {
            connexions.tracerDeconnexion(u);
        }
        SecurityContextHolder.clearContext();
        HttpSession session = requete.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    /** Fait avancer la connexion : étape suivante s'il en reste une, sinon ouverture de la session. */
    private EtatSession avancer(ConnexionEnCours enCours, HttpServletRequest requete, HttpServletResponse reponse) {
        HttpSession session = requete.getSession();
        if (!enCours.estComplete()) {
            session.setAttribute(ATTRIBUT_CONNEXION, enCours);
            return EtatSession.etape(enCours.etapeCourante(), appareils.jours());
        }
        UtilisateurConnecte u = connexions.finaliser(enCours);
        session.removeAttribute(ATTRIBUT_CONNEXION);
        requete.changeSessionId();
        SecurityContext contexte = SecurityContextHolder.createEmptyContext();
        contexte.setAuthentication(Authentifications.pour(u));
        SecurityContextHolder.setContext(contexte);
        depotContexte.saveContext(contexte, requete, reponse);
        return EtatSession.connecte(u, dureeInactiviteMax);
    }

    /** La connexion commencée dans cette session, ou une erreur « session expirée ». */
    private static ConnexionEnCours connexionEnCours(HttpServletRequest requete) {
        HttpSession session = requete.getSession(false);
        Object enCours = session == null ? null : session.getAttribute(ATTRIBUT_CONNEXION);
        if (enCours == null) {
            throw new ErreurMetier("SESSION_EXPIREE", "La connexion a expiré. Recommencez.", HttpStatus.UNAUTHORIZED);
        }
        return (ConnexionEnCours) enCours;
    }

    public record DemandeConnexion(
            @NotBlank(message = "L'identifiant est obligatoire.") String identifiant,
            @NotBlank(message = "Le mot de passe est obligatoire.") String motDePasse) {
    }

    /** @param seSouvenir « Se souvenir de cet appareil » (pris en compte seulement à la saisie du code) */
    public record DemandeCode(@NotBlank(message = "Le code est obligatoire.") String code, Boolean seSouvenir) {
    }

    public record DemandeChangementMotDePasse(
            String ancien,
            @NotBlank(message = "Le nouveau mot de passe est obligatoire.") String nouveau) {
    }

    /**
     * État renvoyé à l'interface.
     *
     * @param etape                étape à franchir, si la connexion est commencée mais pas finie
     * @param dureeInactiviteMax   en secondes : l'interface prévient avant l'expiration (ENF-03)
     * @param apercuPar            identifiant de l'administrateur qui voit la plateforme comme cet
     *                             agent (lecture seule) ; vide hors aperçu
     * @param appareilConfianceJours à l'étape du code : durée proposée pour « Se souvenir de cet
     *                             appareil » ; vide si la fonction est désactivée
     */
    public record EtatSession(
            boolean connecte,
            EtapeConnexion etape,
            Utilisateur utilisateur,
            Integer dureeInactiviteMax,
            String apercuPar,
            Integer appareilConfianceJours) {

        static EtatSession deconnecte() {
            return new EtatSession(false, null, null, null, null, null);
        }

        static EtatSession etape(EtapeConnexion etape, Integer appareilConfianceJours) {
            return new EtatSession(false, etape, null, null, null,
                    etape == EtapeConnexion.TOTP_A_SAISIR ? appareilConfianceJours : null);
        }

        public static EtatSession connecte(UtilisateurConnecte u, int dureeInactiviteMax) {
            return new EtatSession(true, null, new Utilisateur(u.id(), u.identifiant(), u.nomComplet(),
                    u.directionId(), u.attributions().stream().map(UtilisateurConnecte.Portee::roleCode).distinct().toList(),
                    u.permissions()), dureeInactiviteMax,
                    u.enApercu() ? u.apercu().administrateurIdentifiant() : null, null);
        }

        public record Utilisateur(Long id, String identifiant, String nomComplet, Long directionId,
                                  List<String> roles, Set<String> permissions) {
        }
    }
}
