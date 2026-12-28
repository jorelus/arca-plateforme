package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.securite.Chiffreur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * « Se souvenir de cet appareil » : après un code de double authentification correct, un jeton
 * chiffré et authentifié (AES-GCM, clé ARCA_CLE_CHIFFREMENT) est posé dans un cookie. Tant qu'il
 * est valable, le code n'est plus demandé sur ce navigateur ; le mot de passe, toujours.
 *
 * <p>Désactivé par défaut ({@code arca.securite.appareil-confiance} = 0). Le profil {@code demo}
 * l'active pour 7 jours. Le jeton est lié au compte, à son secret de double authentification et
 * à son mot de passe : une réinitialisation de l'un ou de l'autre le rend caduc.
 */
@Component
public class AppareilsDeConfiance {

    public static final String COOKIE = "ARCA_APPAREIL";

    private final Chiffreur chiffreur;
    private final Duration duree;
    private final Clock horloge;

    public AppareilsDeConfiance(Chiffreur chiffreur, ParametresSecurite parametres, Clock horloge) {
        this.chiffreur = chiffreur;
        this.duree = parametres.appareilConfiance() == null ? Duration.ZERO : parametres.appareilConfiance();
        this.horloge = horloge;
    }

    public boolean actif() {
        return duree.isPositive();
    }

    public Duration duree() {
        return duree;
    }

    /** Jours affichés dans l'interface ; vide si la fonction est désactivée. */
    public Integer jours() {
        return actif() ? (int) Math.max(1, duree.toDays()) : null;
    }

    public String emettre(Utilisateur u) {
        Instant fin = horloge.instant().plus(duree);
        return chiffreur.chiffrer(u.getId() + ":" + fin.getEpochSecond() + ":" + empreinte(u));
    }

    /** Vrai si le jeton est authentique, non échu, et correspond à l'état actuel du compte. */
    public boolean reconnait(String jeton, Utilisateur u) {
        if (!actif() || jeton == null || jeton.isBlank() || !u.isTotpActif()) {
            return false;
        }
        try {
            String[] parties = chiffreur.dechiffrer(jeton).split(":");
            return parties.length == 3
                    && parties[0].equals(String.valueOf(u.getId()))
                    && Instant.ofEpochSecond(Long.parseLong(parties[1])).isAfter(horloge.instant())
                    && MessageDigest.isEqual(parties[2].getBytes(StandardCharsets.UTF_8),
                            empreinte(u).getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            return false; // jeton altéré, ancienne clé ou format inconnu
        }
    }

    /**
     * Empreinte du secret TOTP et du mot de passe : si l'un des deux change, les appareils mémorisés ne sont plus
     * reconnus.
     */
    private static String empreinte(Utilisateur u) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(String.valueOf(u.getTotpSecretChiffre()).getBytes(StandardCharsets.UTF_8));
            sha.update((byte) 0);
            sha.update(String.valueOf(u.getMotDePasseHash()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha.digest(), 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
