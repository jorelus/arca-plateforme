package ht.arca.plateforme.vehicules.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.util.Map;

/** Remise de bons : à une direction, un service ou une personne, ou pour un véhicule. Celui qui les reçoit signe. */
@MappedSuperclass
public abstract class EntiteBons extends EntiteSuivie {

    /** Réception signée : les bons remis ne changent plus. */
    @Column(nullable = false)
    private boolean signee;

    public boolean isSignee() { return signee; }

    /** Celui qui a remis les bons doutait de la signature : le directeur administratif vérifie. */
    @Column(name = "signature_a_verifier", nullable = false)
    private boolean signatureAVerifier;

    public boolean isSignatureAVerifier() { return signatureAVerifier; }

    /** La réception est signée par cette personne. */
    public void signer(String signataire, boolean aVerifier) {
        signee = true;
        signatureAVerifier = aVerifier;
    }

    /** Des bons ont été remis et leur réception n'est pas encore signée. */
    public abstract boolean isASigner();

    /** Entité qui reçoit les bons, ou dont les bons sont donnés. */
    public abstract Long getDirectionId();

    /** Nombre de bons par valeur, en gourdes. */
    public abstract Map<Integer, Integer> getCoupures();
}
