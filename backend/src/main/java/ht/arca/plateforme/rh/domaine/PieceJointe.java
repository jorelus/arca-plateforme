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

/** Pièce du dossier du personnel. Le fichier est hors base (section 8.2). */
@Entity
@Table(name = "piece_jointe", schema = "rh")
public class PieceJointe extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CategoriePiece categorie;

    @Column(name = "date_document")
    private java.time.LocalDate dateDocument;

    @Column(length = 100)
    private String reference;

    @Column(nullable = false, length = 200)
    private String libelle;

    @Column(name = "nom_fichier", nullable = false, length = 255)
    private String nomFichier;

    @Column(name = "type_mime", nullable = false, length = 100)
    private String typeMime;

    @Column(nullable = false)
    private long taille;

    @Column(name = "empreinte_sha256", nullable = false, length = 64)
    private String empreinteSha256;

    @Column(nullable = false, unique = true, length = 300)
    private String chemin;

    @Column(nullable = false)
    private boolean retiree;

    @Column(name = "motif_retrait", length = 500)
    private String motifRetrait;

    protected PieceJointe() {
    }

    public PieceJointe(Long agentId, CategoriePiece categorie, String libelle, String nomFichier, String typeMime,
                       long taille, String empreinteSha256, String chemin) {
        this.agentId = agentId;
        this.categorie = categorie;
        this.libelle = libelle;
        this.nomFichier = nomFichier;
        this.typeMime = typeMime;
        this.taille = taille;
        this.empreinteSha256 = empreinteSha256;
        this.chemin = chemin;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public CategoriePiece getCategorie() { return categorie; }
    public String getLibelle() { return libelle; }
    public String getNomFichier() { return nomFichier; }
    public String getTypeMime() { return typeMime; }
    public long getTaille() { return taille; }
    public String getEmpreinteSha256() { return empreinteSha256; }
    public String getChemin() { return chemin; }
    public java.time.LocalDate getDateDocument() { return dateDocument; }
    public String getReference() { return reference; }
    public void decrire(java.time.LocalDate dateDocument, String reference) {
        this.dateDocument = dateDocument;
        this.reference = reference;
    }
    public boolean isRetiree() { return retiree; }
    public String getMotifRetrait() { return motifRetrait; }
    public void retirer(String motif) {
        this.retiree = true;
        this.motifRetrait = motif;
    }
}
