package ht.arca.plateforme.socle.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Permission fine, fixée par le code (forme MODULE_RESSOURCE_ACTION), chargée par migration. */
@Entity
@Table(name = "permission", schema = "socle")
public class Permission {

    @Id
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Module module;

    @Column(nullable = false, length = 200)
    private String libelle;

    @Column(nullable = false)
    private boolean sensible;

    /** Nom montré au DG ; rempli : le DGA n'exerce cette permission que par délégation de signature du DG. */
    @Column(name = "signature_deleguee", length = 120)
    private String signatureDeleguee;

    protected Permission() {
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public Module getModule() { return module; }
    public String getLibelle() { return libelle; }
    public boolean isSensible() { return sensible; }
    public String getSignatureDeleguee() { return signatureDeleguee; }
}
