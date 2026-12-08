package ht.arca.plateforme.socle.securite;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Construit le jeton Spring Security à partir de l'utilisateur connecté et de ses permissions. */
public final class Authentifications {

    private Authentifications() {
    }

    public static Authentication pour(UtilisateurConnecte u) {
        return UsernamePasswordAuthenticationToken.authenticated(u, null,
                u.permissions().stream().map(SimpleGrantedAuthority::new).toList());
    }
}
