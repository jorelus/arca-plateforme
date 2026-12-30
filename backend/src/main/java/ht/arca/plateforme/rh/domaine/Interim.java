package ht.arca.plateforme.rh.domaine;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Décision d'intérim pour un congé accordé à un responsable (décret du 17 mai 2005 sur l'organisation, art. 172). */
@Entity
@Table(name = "interim", schema = "rh")
public class Interim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "demande_conge_id", nullable = false, updatable = false)
    private Long demandeCongeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private EtatInterim etat;

    /** Compte du remplaçant. */
    @Column(name = "remplacant_id")
    private Long remplacantId;

    /** Intérimaire du DG venu d'une autre institution : sans compte, donc sans accès à SIGA. */
    @Column(name = "exterieur_nom", length = 150)
    private String exterieurNom;

    @Column(name = "exterieur_fonction", length = 200)
    private String exterieurFonction;

    @Column(name = "exterieur_acte", length = 200)
    private String exterieurActe;

    @Column(length = 500)
    private String motif;

    @Column(name = "decide_par", nullable = false)
    private Long decidePar;

    @Column(name = "decide_le", nullable = false)
    private Instant decideLe;

    @Column(name = "active_par")
    private Long activePar;

    @Column(name = "active_le")
    private Instant activeLe;

    /** Rôles ouverts pour cet intérim : les seuls à retirer s'il s'arrête. */
    @ElementCollection
    @CollectionTable(name = "interim_role", schema = "rh", joinColumns = @JoinColumn(name = "interim_id"))
    @Column(name = "attribution_id", nullable = false)
    private Set<Long> attributions = new HashSet<>();

    @Version
    @Column(nullable = false)
    private int version;

    protected Interim() {
    }

    public Interim(Long demandeCongeId) {
        this.demandeCongeId = demandeCongeId;
    }

    /** Le DG désigne un remplaçant, ou décide qu'il n'en faut pas ({@code remplacantId} vide). */
    public void decider(Long remplacantId, String motif, Long par, Instant le) {
        this.etat = remplacantId == null ? EtatInterim.SANS_INTERIM : EtatInterim.DESIGNE;
        this.remplacantId = remplacantId;
        this.exterieurNom = null;
        this.exterieurFonction = null;
        this.exterieurActe = null;
        this.motif = motif;
        this.decidePar = par;
        this.decideLe = le;
        this.activePar = null;
        this.activeLe = null;
        this.attributions.clear();
    }

    /** Le DG se fait remplacer par quelqu'un d'une autre institution : aucun accès à ouvrir, l'intérim est réglé. */
    public void confierA(String nom, String fonction, String acte, Long par, Instant le) {
        decider(null, null, par, le);
        this.etat = EtatInterim.ACTIF;
        this.exterieurNom = nom;
        this.exterieurFonction = fonction;
        this.exterieurActe = acte;
    }

    public void activer(Collection<Long> attributions, Long par, Instant le) {
        this.etat = EtatInterim.ACTIF;
        this.attributions.addAll(attributions);
        this.activePar = par;
        this.activeLe = le;
    }

    /** TERMINE ou ANNULE : les rôles ont été retirés par l'appelant. */
    public void clore(EtatInterim fin) {
        this.etat = fin;
    }

    public Long getId() { return id; }
    public Long getDemandeCongeId() { return demandeCongeId; }
    public EtatInterim getEtat() { return etat; }
    public Long getRemplacantId() { return remplacantId; }
    public String getExterieurNom() { return exterieurNom; }
    public String getExterieurFonction() { return exterieurFonction; }
    public String getExterieurActe() { return exterieurActe; }
    public String getMotif() { return motif; }
    public Long getDecidePar() { return decidePar; }
    public Instant getDecideLe() { return decideLe; }
    public Long getActivePar() { return activePar; }
    public Instant getActiveLe() { return activeLe; }
    public Set<Long> getAttributions() { return attributions; }
}
