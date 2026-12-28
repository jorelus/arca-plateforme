package ht.arca.plateforme.socle.service;

import java.io.Serializable;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;

/**
 * Connexion commencée (mot de passe vérifié) mais pas encore complète. Gardée en session ;
 * tant qu'elle existe, l'utilisateur n'a accès à rien d'autre que ces étapes.
 */
public class ConnexionEnCours implements Serializable {

    private final Long utilisateurId;
    private final String identifiant;
    private final Deque<EtapeConnexion> etapes;
    private String secretTotpProvisoire;
    private boolean appareilDeConfiance;

    public ConnexionEnCours(Long utilisateurId, String identifiant, Collection<EtapeConnexion> etapes) {
        this.utilisateurId = utilisateurId;
        this.identifiant = identifiant;
        this.etapes = new ArrayDeque<>(etapes);
    }

    public Long utilisateurId() { return utilisateurId; }
    public String identifiant() { return identifiant; }

    /** Étape à franchir maintenant, ou {@code null} si la connexion peut être finalisée. */
    public EtapeConnexion etapeCourante() { return etapes.peekFirst(); }

    public boolean estComplete() { return etapes.isEmpty(); }

    /** Valide l'étape courante ; les étapes se franchissent dans l'ordre, sans en sauter. */
    public void franchir(EtapeConnexion etape) {
        if (etapes.peekFirst() != etape) {
            throw new IllegalStateException("Étape inattendue : " + etape);
        }
        etapes.removeFirst();
    }

    /** Le code de double authentification n'a pas été demandé : navigateur reconnu. */
    public boolean appareilDeConfiance() { return appareilDeConfiance; }
    public void setAppareilDeConfiance(boolean v) { this.appareilDeConfiance = v; }

    public String secretTotpProvisoire() { return secretTotpProvisoire; }
    public void setSecretTotpProvisoire(String secret) { this.secretTotpProvisoire = secret; }
}
