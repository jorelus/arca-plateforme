package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/**
 * Dossier d'un employé de l'ARCA (RH-01). Tout employé en a un, qu'il ait ou non un compte sur la
 * plateforme ; le compte, s'il existe, y est relié (RH-05).
 */
@Entity
@Table(name = "agent", schema = "rh")
public class Agent extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String matricule;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(length = 1)
    private String sexe;

    @Column(name = "date_naissance")
    private LocalDate dateNaissance;

    @Column(name = "lieu_naissance", length = 100)
    private String lieuNaissance;

    @Column(length = 20)
    private String nif;

    /** Numéro d'identification nationale unique (carte d'identification nationale). */
    @Column(length = 20)
    private String ninu;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat_civil", length = 20)
    private EtatCivil etatCivil;

    /** Commune de naissance en Haïti ; lieuNaissance garde une naissance à l'étranger. */
    @Column(name = "commune_naissance_id")
    private Long communeNaissanceId;

    @Column(name = "banque_code", length = 20)
    private String banqueCode;

    @Column(name = "numero_compte", length = 34)
    private String numeroCompte;

    /** Chèque ou virement ; null si la RH ne l'a pas précisé. */
    @Enumerated(EnumType.STRING)
    @Column(name = "mode_paiement", length = 20)
    private ModePaiement modePaiement;

    /** Salaire mensuel brut, en gourdes. */
    @Column(name = "salaire_mensuel", precision = 14, scale = 2)
    private BigDecimal salaireMensuel;

    @Convert(converter = NumeroCarteChiffre.class)
    @Column(name = "carte_numero_chiffre", length = 200)
    private String carteNumero;

    @Column(name = "carte_banque_code", length = 20)
    private String carteBanqueCode;

    /** Somme versée chaque mois sur la carte de débit, en plus du salaire, en gourdes. */
    @Column(name = "carte_montant", precision = 14, scale = 2)
    private BigDecimal carteMontant;

    /** Chargées avec le dossier, en une seule requête pour toute une liste d'agents. */
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "agent_prime", schema = "rh", joinColumns = @JoinColumn(name = "agent_id"))
    @OrderColumn(name = "position")
    private List<Prime> primes = new ArrayList<>();

    @Column(length = 30)
    private String telephone;

    @Column(length = 150)
    private String courriel;

    @Column(length = 300)
    private String adresse;

    @Column(name = "personne_a_prevenir", length = 200)
    private String personneAPrevenir;

    @Column(name = "telephone_urgence", length = 30)
    private String telephoneUrgence;

    @Column(length = 150)
    private String poste;

    @Enumerated(EnumType.STRING)
    @Column(name = "niveau_etude", length = 20)
    private NiveauEtude niveauEtude;

    @Column(length = 200)
    private String diplome;

    /** Jours de congé annuel par exercice prévus au contrat d'un consultant. */
    /** Date de signature du contrat en cours d'un contractuel (son congé s'ouvre 3 mois après). */
    @Column(name = "date_contrat")
    private LocalDate dateContrat;

    /** Dernier jour du contrat en cours : contractuel ou consultant seulement. */
    @Column(name = "date_fin_contrat")
    private LocalDate dateFinContrat;

    @Column(name = "conge_annuel_contrat")
    private Integer congeAnnuelContrat;

    /** Entité d'affectation : borne le cloisonnement (RG-05). */
    @Column(name = "direction_id", nullable = false)
    private Long directionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut_emploi", nullable = false, length = 20)
    private StatutEmploi statutEmploi;

    @Column(name = "date_entree", nullable = false)
    private LocalDate dateEntree;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutAgent statut = StatutAgent.ACTIF;

    @Column(name = "date_depart")
    private LocalDate dateDepart;

    @Enumerated(EnumType.STRING)
    @Column(name = "motif_depart", length = 30)
    private MotifDepart motifDepart;

    @Column(name = "observations_depart", length = 500)
    private String observationsDepart;

    @Column(name = "depart_cloture_le")
    private Instant departClotureLe;

    @Column(name = "depart_cloture_par")
    private Long departCloturePar;

    @Column(name = "utilisateur_id", unique = true)
    private Long utilisateurId;

    protected Agent() {
    }

    public Agent(String matricule, String nom, String prenom, Long directionId, StatutEmploi statutEmploi,
                 LocalDate dateEntree) {
        this.matricule = matricule;
        this.nom = nom;
        this.prenom = prenom;
        this.directionId = directionId;
        this.statutEmploi = statutEmploi;
        this.dateEntree = dateEntree;
    }

    public String getNomComplet() {
        return prenom + " " + nom;
    }

    public Long getId() { return id; }
    public String getMatricule() { return matricule; }
    public void setMatricule(String matricule) { this.matricule = matricule; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getPrenom() { return prenom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }
    public String getSexe() { return sexe; }
    public void setSexe(String sexe) { this.sexe = sexe; }
    public LocalDate getDateNaissance() { return dateNaissance; }
    public void setDateNaissance(LocalDate dateNaissance) { this.dateNaissance = dateNaissance; }
    public String getLieuNaissance() { return lieuNaissance; }
    public void setLieuNaissance(String lieuNaissance) { this.lieuNaissance = lieuNaissance; }
    public String getNif() { return nif; }
    public void setNif(String nif) { this.nif = nif; }
    public String getNinu() { return ninu; }
    public void setNinu(String ninu) { this.ninu = ninu; }
    public EtatCivil getEtatCivil() { return etatCivil; }
    public void setEtatCivil(EtatCivil etatCivil) { this.etatCivil = etatCivil; }
    public Long getCommuneNaissanceId() { return communeNaissanceId; }
    public void setCommuneNaissanceId(Long communeNaissanceId) { this.communeNaissanceId = communeNaissanceId; }
    public String getBanqueCode() { return banqueCode; }
    public void setBanqueCode(String banqueCode) { this.banqueCode = banqueCode; }
    public ModePaiement getModePaiement() { return modePaiement; }
    public void setModePaiement(ModePaiement modePaiement) { this.modePaiement = modePaiement; }
    public String getNumeroCompte() { return numeroCompte; }
    public void setNumeroCompte(String numeroCompte) { this.numeroCompte = numeroCompte; }
    public BigDecimal getSalaireMensuel() { return salaireMensuel; }
    public void setSalaireMensuel(BigDecimal salaireMensuel) { this.salaireMensuel = salaireMensuel; }
    public String getCarteNumero() { return carteNumero; }
    public void setCarteNumero(String carteNumero) { this.carteNumero = carteNumero; }
    public String getCarteBanqueCode() { return carteBanqueCode; }
    public void setCarteBanqueCode(String carteBanqueCode) { this.carteBanqueCode = carteBanqueCode; }
    public BigDecimal getCarteMontant() { return carteMontant; }
    public void setCarteMontant(BigDecimal carteMontant) { this.carteMontant = carteMontant; }
    public List<Prime> getPrimes() { return List.copyOf(primes); }
    /** Remplace les primes, seulement si elles ont changé (évite une modification inutile en base). */
    public void setPrimes(List<Prime> nouvelles) {
        if (!getPrimes().equals(nouvelles)) {
            primes.clear();
            primes.addAll(nouvelles);
        }
    }
    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }
    public String getCourriel() { return courriel; }
    public void setCourriel(String courriel) { this.courriel = courriel; }
    public String getAdresse() { return adresse; }
    public void setAdresse(String adresse) { this.adresse = adresse; }
    public String getPersonneAPrevenir() { return personneAPrevenir; }
    public void setPersonneAPrevenir(String personneAPrevenir) { this.personneAPrevenir = personneAPrevenir; }
    public String getTelephoneUrgence() { return telephoneUrgence; }
    public void setTelephoneUrgence(String telephoneUrgence) { this.telephoneUrgence = telephoneUrgence; }
    public String getPoste() { return poste; }
    public void setPoste(String poste) { this.poste = poste; }
    public NiveauEtude getNiveauEtude() { return niveauEtude; }
    public void setNiveauEtude(NiveauEtude niveauEtude) { this.niveauEtude = niveauEtude; }
    public String getDiplome() { return diplome; }
    public void setDiplome(String diplome) { this.diplome = diplome; }
    public LocalDate getDateContrat() { return dateContrat; }
    public void setDateContrat(LocalDate dateContrat) { this.dateContrat = dateContrat; }
    public LocalDate getDateFinContrat() { return dateFinContrat; }
    public void setDateFinContrat(LocalDate dateFinContrat) { this.dateFinContrat = dateFinContrat; }
    public Integer getCongeAnnuelContrat() { return congeAnnuelContrat; }
    public void setCongeAnnuelContrat(Integer congeAnnuelContrat) { this.congeAnnuelContrat = congeAnnuelContrat; }
    public Long getDirectionId() { return directionId; }
    public void setDirectionId(Long directionId) { this.directionId = directionId; }
    public StatutEmploi getStatutEmploi() { return statutEmploi; }
    public void setStatutEmploi(StatutEmploi statutEmploi) { this.statutEmploi = statutEmploi; }
    public LocalDate getDateEntree() { return dateEntree; }
    public void setDateEntree(LocalDate dateEntree) { this.dateEntree = dateEntree; }
    public StatutAgent getStatut() { return statut; }
    public void setStatut(StatutAgent statut) { this.statut = statut; }
    public LocalDate getDateDepart() { return dateDepart; }
    public void setDateDepart(LocalDate dateDepart) { this.dateDepart = dateDepart; }
    public MotifDepart getMotifDepart() { return motifDepart; }
    public void setMotifDepart(MotifDepart motifDepart) { this.motifDepart = motifDepart; }
    public String getObservationsDepart() { return observationsDepart; }
    public void setObservationsDepart(String observationsDepart) { this.observationsDepart = observationsDepart; }
    public Instant getDepartClotureLe() { return departClotureLe; }
    public Long getDepartCloturePar() { return departCloturePar; }
    public void cloturerDepart(Instant le, Long par) {
        this.statut = StatutAgent.SORTI;
        this.departClotureLe = le;
        this.departCloturePar = par;
    }
    public Long getUtilisateurId() { return utilisateurId; }
    public void setUtilisateurId(Long utilisateurId) { this.utilisateurId = utilisateurId; }
}
