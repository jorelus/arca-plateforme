package ht.arca.plateforme.socle.api;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.securite.Authentifications;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.ApercuService;
import ht.arca.plateforme.socle.service.CloisonnementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mode « Voir comme cet agent » : entrer dans l'aperçu (lecture seule) et en sortir. */
@RestController
public class ApercuControleur {

    private final ApercuService service;
    private final SecurityContextRepository depotContexte;
    private final int dureeInactiviteMax;

    public ApercuControleur(ApercuService service, SecurityContextRepository depotContexte,
                            @Value("${server.servlet.session.timeout:30m}") Duration dureeSession) {
        this.service = service;
        this.depotContexte = depotContexte;
        this.dureeInactiviteMax = (int) dureeSession.toSeconds();
    }

    @PostMapping("/api/utilisateurs/{id}/apercu")
    @PreAuthorize("hasAuthority('SOCLE_UTILISATEUR_GERER')")
    public AuthControleur.EtatSession commencer(@PathVariable Long id, HttpServletRequest requete,
                                                HttpServletResponse reponse) {
        UtilisateurConnecte vue = service.commencer(id);
        remplacer(vue, requete, reponse);
        return AuthControleur.EtatSession.connecte(vue, dureeInactiviteMax);
    }

    /**
     * Quitte l'aperçu et rend sa session à l'administrateur ; si elle ne peut pas être rendue, la session est fermée.
     */
    @PostMapping("/api/apercu/fin")
    public AuthControleur.EtatSession terminer(HttpServletRequest requete, HttpServletResponse reponse) {
        UtilisateurConnecte vue = CloisonnementService.utilisateurCourant();
        if (vue == null || !vue.enApercu()) {
            throw new ErreurMetier("PAS_D_APERCU", "Vous n'êtes pas en aperçu.", HttpStatus.CONFLICT);
        }
        Optional<UtilisateurConnecte> moi = service.terminer(vue);
        if (moi.isEmpty()) {
            SecurityContextHolder.clearContext();
            HttpSession session = requete.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            throw new ErreurMetier("SESSION_EXPIREE", "Votre compte n'est plus actif.", HttpStatus.UNAUTHORIZED);
        }
        remplacer(moi.get(), requete, reponse);
        return AuthControleur.EtatSession.connecte(moi.get(), dureeInactiviteMax);
    }

    private void remplacer(UtilisateurConnecte u, HttpServletRequest requete, HttpServletResponse reponse) {
        SecurityContext contexte = SecurityContextHolder.createEmptyContext();
        contexte.setAuthentication(Authentifications.pour(u));
        SecurityContextHolder.setContext(contexte);
        depotContexte.saveContext(contexte, requete, reponse);
    }
}
