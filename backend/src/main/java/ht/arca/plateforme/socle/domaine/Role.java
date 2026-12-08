package ht.arca.plateforme.socle.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

/** Un rôle regroupe des permissions (annexe A.4). */
@Entity
@Table(name = "role", schema = "socle")
public class Role extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 150)
    private String libelle;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Module module;

    @Column(nullable = false)
    private boolean systeme;

    @Column(name = "exige_2fa", nullable = false)
    private boolean exige2fa;

    @Column(nullable = false)
    private boolean actif = true;

    @ManyToMany
    @JoinTable(name = "role_permission", schema = "socle",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    protected Role() {
    }

    public void setModule(Module module) { this.module = module; }

    public Role(String code, String libelle, Module module) {
        this.code = code;
        this.libelle = libelle;
        this.module = module;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Module getModule() { return module; }
    public boolean isSysteme() { return systeme; }
    public boolean isExige2fa() { return exige2fa; }
    public void setExige2fa(boolean exige2fa) { this.exige2fa = exige2fa; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public Set<Permission> getPermissions() { return permissions; }
}
