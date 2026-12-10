package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Étape paramétrée du circuit des congés (formulaire : avis successifs, contrôle DRH, décision DG). */
@Entity
@Table(name = "etape_circuit_conge", schema = "rh")
public class EtapeCircuitConge extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private int ordre;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 150)
    private String libelle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NatureEtapeCircuit nature;

    @Column(nullable = false, length = 60)
    private String permission;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PorteeEtape portee;

    @Column(nullable = false)
    private boolean actif = true;

    protected EtapeCircuitConge() {
    }

    public Long getId() { return id; }
    public int getOrdre() { return ordre; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public NatureEtapeCircuit getNature() { return nature; }
    public String getPermission() { return permission; }
    public PorteeEtape getPortee() { return portee; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
