package ht.arca.plateforme.socle.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Une personne qui se connecte à la plateforme (annexe A.3). */
@Entity
@Table(name = "utilisateur", schema = "socle")
public class Utilisateur extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String identifiant;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_auth", nullable = false, length = 10)
    private SourceAuth sourceAuth = SourceAuth.LOCAL;

    @Column(length = 150)
    private String courriel;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(length = 30)
    private String telephone;

    @Column(length = 150)
    private String fonction;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "direction_id")
    private Direction direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutUtilisateur statut = StatutUtilisateur.ACTIF;

    @Column(name = "mot_de_passe_hash")
    private String motDePasseHash;

    @Column(name = "doit_changer_mdp", nullable = false)
    private boolean doitChangerMotDePasse = true;

    @Column(name = "tentatives_echouees", nullable = false)
    private short tentativesEchouees;

    @Column(name = "verrouille_jusqua")
    private Instant verrouilleJusqua;

    @Column(name = "ad_guid")
    private UUID adGuid;

    @Column(name = "totp_secret")
    private String totpSecretChiffre;

    @Column(name = "totp_actif", nullable = false)
    private boolean totpActif;

    @Column(name = "totp_dernier_pas")
    private Long totpDernierPas;

    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;

    /** Mutation dont les rôles n'ont pas encore été vérifiés par un administrateur ; vide sinon. */
    @Column(name = "roles_a_revoir_depuis")
    private Instant rolesARevoirDepuis;

    /** Entité quittée lors de cette mutation. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ancienne_direction_id")
    private Direction ancienneDirection;

    protected Utilisateur() {
    }

    public Utilisateur(String identifiant, String nom, String prenom) {
        this.identifiant = identifiant;
        this.nom = nom;
        this.prenom = prenom;
    }

    public boolean estVerrouille(Instant maintenant) {
        return verrouilleJusqua != null && verrouilleJusqua.isAfter(maintenant);
    }

    public String getNomComplet() {
        return prenom + " " + nom;
    }

    /** Mutation : les rôles sont à revoir. Une deuxième mutation avant la revue garde la première entité quittée. */
    public void demanderRevueDesRoles(Instant le, Direction quittee) {
        if (rolesARevoirDepuis == null) {
            this.rolesARevoirDepuis = le;
            this.ancienneDirection = quittee;
        }
    }

    /** Les rôles ont été vérifiés, ou il n'en reste aucun. */
    public void rolesRevus() {
        this.rolesARevoirDepuis = null;
        this.ancienneDirection = null;
    }

    public Instant getRolesARevoirDepuis() { return rolesARevoirDepuis; }
    public Direction getAncienneDirection() { return ancienneDirection; }
    public Long getId() { return id; }
    public String getIdentifiant() { return identifiant; }
    public void setIdentifiant(String identifiant) { this.identifiant = identifiant; }
    public SourceAuth getSourceAuth() { return sourceAuth; }
    public void setSourceAuth(SourceAuth sourceAuth) { this.sourceAuth = sourceAuth; }
    public String getCourriel() { return courriel; }
    public void setCourriel(String courriel) { this.courriel = courriel; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getPrenom() { return prenom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }
    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }
    public String getFonction() { return fonction; }
    public void setFonction(String fonction) { this.fonction = fonction; }
    public Direction getDirection() { return direction; }
    public void setDirection(Direction direction) { this.direction = direction; }
    public StatutUtilisateur getStatut() { return statut; }
    public void setStatut(StatutUtilisateur statut) { this.statut = statut; }
    public String getMotDePasseHash() { return motDePasseHash; }
    public void setMotDePasseHash(String motDePasseHash) { this.motDePasseHash = motDePasseHash; }
    public boolean isDoitChangerMotDePasse() { return doitChangerMotDePasse; }
    public void setDoitChangerMotDePasse(boolean doitChangerMotDePasse) { this.doitChangerMotDePasse = doitChangerMotDePasse; }
    public int getTentativesEchouees() { return tentativesEchouees; }
    public void setTentativesEchouees(int tentativesEchouees) { this.tentativesEchouees = (short) tentativesEchouees; }
    public Instant getVerrouilleJusqua() { return verrouilleJusqua; }
    public void setVerrouilleJusqua(Instant verrouilleJusqua) { this.verrouilleJusqua = verrouilleJusqua; }
    public UUID getAdGuid() { return adGuid; }
    public void setAdGuid(UUID adGuid) { this.adGuid = adGuid; }
    public String getTotpSecretChiffre() { return totpSecretChiffre; }
    public void setTotpSecretChiffre(String totpSecretChiffre) { this.totpSecretChiffre = totpSecretChiffre; }
    public boolean isTotpActif() { return totpActif; }
    public void setTotpActif(boolean totpActif) { this.totpActif = totpActif; }
    public Long getTotpDernierPas() { return totpDernierPas; }
    public void setTotpDernierPas(Long totpDernierPas) { this.totpDernierPas = totpDernierPas; }
    public Instant getDerniereConnexion() { return derniereConnexion; }
    public void setDerniereConnexion(Instant derniereConnexion) { this.derniereConnexion = derniereConnexion; }
}
