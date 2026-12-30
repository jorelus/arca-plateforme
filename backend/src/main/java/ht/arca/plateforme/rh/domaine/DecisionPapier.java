package ht.arca.plateforme.rh.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Décision signée sur papier par l'intérimaire extérieur du DG, ou par le ministre pour un prêt du DG, enregistrée par le service concerné avec le document signé.
 * Elle ne se modifie pas.
 */
@Entity
@Table(name = "decision_papier", schema = "rh")
public class DecisionPapier {

    /** Ce qui a été décidé ; {@code objetId} est la demande dans la table de son module. */
    public enum Objet { CONGE, PRET, POSTE, PLAN_FORMATION, REPARATION }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private Objet objet;

    @Column(name = "objet_id", nullable = false, updatable = false)
    private Long objetId;

    /** Vide quand le ministre a signé. */
    @Column(name = "interim_id", updatable = false)
    private Long interimId;

    @Column(name = "signataire_nom", nullable = false, updatable = false, length = 150)
    private String signataireNom;

    @Column(name = "signataire_fonction", nullable = false, updatable = false, length = 200)
    private String signataireFonction;

    @Column(name = "signee_le", nullable = false, updatable = false)
    private LocalDate signeeLe;

    @Column(name = "nom_fichier", nullable = false, updatable = false, length = 255)
    private String nomFichier;

    @Column(name = "type_mime", nullable = false, updatable = false, length = 100)
    private String typeMime;

    @Column(nullable = false, updatable = false)
    private long taille;

    @Column(name = "empreinte_sha256", nullable = false, updatable = false, length = 64)
    private String empreinteSha256;

    @Column(nullable = false, updatable = false, unique = true, length = 300)
    private String chemin;

    @Column(name = "enregistree_par", nullable = false, updatable = false)
    private Long enregistreePar;

    @Column(name = "enregistree_le", nullable = false, updatable = false)
    private Instant enregistreeLe;

    protected DecisionPapier() {
    }

    public DecisionPapier(Objet objet, Long objetId, Interim interim, String nom, String fonction, LocalDate signeeLe, Long par, Instant le) {
        this.objet = objet;
        this.objetId = objetId;
        this.interimId = interim == null ? null : interim.getId();
        this.signataireNom = nom;
        this.signataireFonction = fonction;
        this.signeeLe = signeeLe;
        this.enregistreePar = par;
        this.enregistreeLe = le;
    }

    /** Le document signé, déjà écrit sur le volume des fichiers. */
    public void joindre(String nom, String typeMime, long taille, String empreinte, String chemin) {
        this.nomFichier = nom;
        this.typeMime = typeMime;
        this.taille = taille;
        this.empreinteSha256 = empreinte;
        this.chemin = chemin;
    }

    /** Nom et fonction de celui qui a signé. */
    public String getSignataire() { return signataireNom + ", " + signataireFonction; }

    public Long getId() { return id; }
    public Objet getObjet() { return objet; }
    public Long getObjetId() { return objetId; }
    public LocalDate getSigneeLe() { return signeeLe; }
    public String getNomFichier() { return nomFichier; }
    public String getTypeMime() { return typeMime; }
    public long getTaille() { return taille; }
    public String getEmpreinteSha256() { return empreinteSha256; }
    public String getChemin() { return chemin; }
    public Long getEnregistreePar() { return enregistreePar; }
    public Instant getEnregistreeLe() { return enregistreeLe; }
}
