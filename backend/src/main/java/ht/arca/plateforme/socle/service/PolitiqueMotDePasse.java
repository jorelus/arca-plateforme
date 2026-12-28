package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/** Règles des mots de passe locaux et génération des mots de passe provisoires (SOC-02). */
@Component
public class PolitiqueMotDePasse {

    public static final int LONGUEUR_MIN = 8;  // validé par Orelus le 8 déc. 2026
    /** Sans caractères ambigus (0/O, 1/l/I) pour être recopié facilement depuis un papier. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final SecureRandom ALEATOIRE = new SecureRandom();

    /** Refuse un mot de passe trop court, trop long, sans lettre ou sans chiffre, ou qui contient l'identifiant. */
    public void verifier(String motDePasse, String identifiant) {
        if (motDePasse == null || motDePasse.length() < LONGUEUR_MIN) {
            throw new ErreurMetier("MDP_TROP_COURT",
                    "Le mot de passe doit contenir au moins " + LONGUEUR_MIN + " caractères.");
        }
        if (motDePasse.length() > 128) {
            throw new ErreurMetier("MDP_TROP_LONG", "Le mot de passe ne peut pas dépasser 128 caractères.");
        }
        if (!motDePasse.matches(".*\\p{L}.*") || !motDePasse.matches(".*\\d.*")) {
            throw new ErreurMetier("MDP_TROP_SIMPLE",
                    "Le mot de passe doit contenir au moins une lettre et un chiffre.");
        }
        if (identifiant != null && motDePasse.toLowerCase().contains(identifiant.toLowerCase())) {
            throw new ErreurMetier("MDP_CONTIENT_IDENTIFIANT",
                    "Le mot de passe ne doit pas contenir l'identifiant.");
        }
    }

    /** Mot de passe provisoire de 12 caractères, contenant au moins une lettre et un chiffre. */
    public String genererProvisoire() {
        while (true) {
            StringBuilder sb = new StringBuilder(12);
            for (int i = 0; i < 12; i++) {
                sb.append(ALPHABET.charAt(ALEATOIRE.nextInt(ALPHABET.length())));
            }
            String mdp = sb.toString();
            if (mdp.matches(".*\\p{L}.*") && mdp.matches(".*\\d.*")) {
                return mdp;
            }
        }
    }
}
