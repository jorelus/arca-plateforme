package ht.arca.plateforme.vehicules.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Réponse pour un point, avec la remarque obligatoire quand il est à signaler. */
@Embeddable
public class ConstatControle {

    @Enumerated(EnumType.STRING)
    @Column(name = "point", nullable = false, length = 20)
    private PointControle point;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 15)
    private EtatPoint etat;

    @Column(name = "remarque", length = 300)
    private String remarque;

    /** Signalement à la logistique : le nouveau, ou celui d'avant s'il n'est pas encore traité. */
    @Column(name = "signalement_id")
    private Long signalementId;

    protected ConstatControle() {
    }

    public ConstatControle(PointControle point, EtatPoint etat, String remarque, Long signalementId) {
        this.point = point;
        this.etat = etat;
        this.remarque = remarque;
        this.signalementId = signalementId;
    }

    public PointControle getPoint() { return point; }
    public EtatPoint getEtat() { return etat; }
    public String getRemarque() { return remarque; }
    public Long getSignalementId() { return signalementId; }
}
