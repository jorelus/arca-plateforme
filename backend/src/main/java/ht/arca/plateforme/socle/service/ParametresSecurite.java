package ht.arca.plateforme.socle.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Paramètres de sécurité (préfixe {@code arca.securite}).
 *
 * @param tentativesMax       échecs consécutifs avant verrouillage temporaire (SOC-03)
 * @param dureeVerrouillage   durée du verrouillage
 * @param cleChiffrement      clé AES-256 en Base64 pour les secrets TOTP (variable ARCA_CLE_CHIFFREMENT)
 * @param emetteurTotp        nom affiché dans l'application d'authentification
 * @param intervalleDroits    délai après lequel les droits en session sont recalculés
 * @param appareilConfiance   durée pendant laquelle un navigateur reconnu n'a plus à saisir le code
 *                            de double authentification ; 0 = fonction désactivée (production)
 */
@ConfigurationProperties(prefix = "arca.securite")
public record ParametresSecurite(
        int tentativesMax,
        Duration dureeVerrouillage,
        String cleChiffrement,
        String emetteurTotp,
        Duration intervalleDroits,
        Duration appareilConfiance) {
}
