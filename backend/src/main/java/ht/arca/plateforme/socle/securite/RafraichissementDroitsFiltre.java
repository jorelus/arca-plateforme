package ht.arca.plateforme.socle.securite;

import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.ParametresSecurite;
import ht.arca.plateforme.socle.service.Permissions;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Recalcule les droits gardés en session quand ils datent de plus de quelques minutes ou
 * d'un autre jour : un intérim échu (D-13), un rôle retiré ou un compte suspendu prennent effet
 * sans attendre la déconnexion. Un compte qui n'est plus actif perd sa session.
 */
@Component
public class RafraichissementDroitsFiltre extends OncePerRequestFilter {

    private final UtilisateurDepot utilisateurs;
    private final DroitsService droits;
    private final ParametresSecurite parametres;
    private final SecurityContextRepository depotContexte;
    private final Clock horloge;

    public RafraichissementDroitsFiltre(UtilisateurDepot utilisateurs, DroitsService droits,
                                        ParametresSecurite parametres, SecurityContextRepository depotContexte,
                                        Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.droits = droits;
        this.parametres = parametres;
        this.depotContexte = depotContexte;
        this.horloge = horloge;
    }

    /**
     * Relit le compte et ses droits à intervalle régulier et à chaque nouveau jour ; un compte désactivé perd sa
     * session.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u && aRafraichir(u)) {
            Optional<Utilisateur> compte = utilisateurs.findById(u.id());
            // En aperçu, le compte de l'administrateur qui regarde doit lui aussi rester actif.
            boolean administrateurActif = !u.enApercu() || utilisateurs.findById(u.apercu().administrateurId())
                    .filter(a -> a.getStatut() == StatutUtilisateur.ACTIF).isPresent();
            if (compte.isEmpty() || compte.get().getStatut() != StatutUtilisateur.ACTIF || !administrateurActif) {
                SecurityContextHolder.clearContext();
                HttpSession session = requete.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            } else {
                SecurityContext contexte = SecurityContextHolder.createEmptyContext();
                contexte.setAuthentication(Authentifications.pour(droits.charger(compte.get()).avecApercu(u.apercu())));
                SecurityContextHolder.setContext(contexte);
                depotContexte.saveContext(contexte, requete, reponse);
            }
        }
        chaine.doFilter(requete, reponse);
    }

    private boolean aRafraichir(UtilisateurConnecte u) {
        return u.chargeLe().plus(parametres.intervalleDroits()).isBefore(horloge.instant())
                || !u.jourDeCalcul().equals(droits.aujourdhui())
                // Une signature déléguée au DGA, ou retirée par le DG, vaut tout de suite, pas après quelques minutes.
                || u.attributions().stream().anyMatch(p -> Permissions.ROLE_DGA.equals(p.roleCode()));
    }
}
