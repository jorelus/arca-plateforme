package ht.arca.plateforme.commun.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Attribue un identifiant de corrélation à chaque requête. Il relie, dans le journal d'audit
 * et dans les journaux techniques, les événements d'une même requête.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationFiltre extends OncePerRequestFilter {

    public static final String ATTRIBUT = "arca.correlation";
    public static final String ENTETE = "X-Correlation-Id";

    /**
     * Donne un identifiant à la requête, le renvoie dans l'en-tête de la réponse et l'ajoute à chaque ligne du
     * journal.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        UUID id = UUID.randomUUID();
        requete.setAttribute(ATTRIBUT, id);
        reponse.setHeader(ENTETE, id.toString());
        MDC.put("correlation", id.toString());
        try {
            chaine.doFilter(requete, reponse);
        } finally {
            MDC.remove("correlation");
        }
    }
}
