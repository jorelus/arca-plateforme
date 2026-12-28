package ht.arca.plateforme.socle.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;

/**
 * Facture scannée ou photographiée (Orelus, 28 déc. 2026). Chaque module garde celles de ses achats, dans sa
 * propre table ; le fichier est sur le volume des pièces. Retirée, elle reste en base et sur le volume.
 */
@MappedSuperclass
public abstract class FichierFacture extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private String nom;

    @Column(name = "type_mime", nullable = false, updatable = false, length = 100)
    private String typeMime;

    @Column(nullable = false, updatable = false)
    private long taille;

    @Column(nullable = false, updatable = false, length = 64)
    private String empreinte;

    @Column(nullable = false, updatable = false, length = 500)
    private String chemin;

    @Column(name = "retiree_le")
    private Instant retireeLe;

    protected FichierFacture() {
    }

    protected FichierFacture(String nom, String typeMime, long taille, String empreinte, String chemin) {
        this.nom = nom;
        this.typeMime = typeMime;
        this.taille = taille;
        this.empreinte = empreinte;
        this.chemin = chemin;
    }

    public void retirer(Instant quand) {
        this.retireeLe = quand;
    }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public String getTypeMime() { return typeMime; }
    public long getTaille() { return taille; }
    public String getEmpreinte() { return empreinte; }
    public String getChemin() { return chemin; }
    public Instant getRetireeLe() { return retireeLe; }
}
