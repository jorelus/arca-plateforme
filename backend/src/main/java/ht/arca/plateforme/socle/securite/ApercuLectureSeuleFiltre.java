package ht.arca.plateforme.socle.securite;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Pendant un aperçu (« Voir comme cet agent »), seules les lectures passent : toute autre requête
 * est refusée avant d'atteindre un contrôleur, quel que soit le module. Restent permises la sortie
 * de l'aperçu et la déconnexion.
 */
@Component
public class ApercuLectureSeuleFiltre extends OncePerRequestFilter {

    static final Set<String> LECTURES = Set.of("GET", "HEAD", "OPTIONS");
    static final Set<String> SORTIES = Set.of("/api/apercu/fin", "/api/auth/deconnexion");

    /** En aperçu, refuse (403) toute requête qui n'est pas une lecture, sauf celles qui permettent d'en sortir. */
    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u && u.enApercu()
                && !LECTURES.contains(requete.getMethod())
                && !SORTIES.contains(requete.getRequestURI().substring(requete.getContextPath().length()))) {
            reponse.setStatus(HttpServletResponse.SC_FORBIDDEN);
            reponse.setContentType("application/problem+json");
            reponse.setCharacterEncoding(StandardCharsets.UTF_8.name());
            reponse.getWriter().write("""
                    {"status":403,"code":"APERCU_LECTURE_SEULE","title":"Lecture seule",\
                    "detail":"Vous voyez la plateforme comme un autre agent : aucune modification n'est possible. \
                    Revenez à votre compte pour agir."}""");
            return;
        }
        chaine.doFilter(requete, reponse);
    }
}
