package ht.arca.plateforme.socle.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Notification affichée dans l'application (D-17, SOC-12) ; le courriel viendra plus tard. */
@Entity
@Table(name = "notification", schema = "socle")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "destinataire_id", nullable = false)
    private Long destinataireId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Module module;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 150)
    private String titre;

    @Column(length = 500)
    private String message;

    @Column(length = 255)
    private String lien;

    @Column(name = "lue_le")
    private Instant lueLe;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    protected Notification() {
    }

    public Notification(Long destinataireId, Module module, String type, String titre, String message, String lien,
                        Instant creeLe) {
        this.destinataireId = destinataireId;
        this.module = module;
        this.type = type;
        this.titre = titre;
        this.message = message;
        this.lien = lien;
        this.creeLe = creeLe;
    }

    public void marquerLue(Instant le) {
        if (lueLe == null) {
            lueLe = le;
        }
    }

    public Long getId() { return id; }
    public Long getDestinataireId() { return destinataireId; }
    public Module getModule() { return module; }
    public String getType() { return type; }
    public String getTitre() { return titre; }
    public String getMessage() { return message; }
    public String getLien() { return lien; }
    public Instant getLueLe() { return lueLe; }
    public Instant getCreeLe() { return creeLe; }
}
