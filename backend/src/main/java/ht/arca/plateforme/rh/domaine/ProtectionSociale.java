package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Assurance santé et retraite d'un agent : une fiche au plus par dossier. */
@Entity
@Table(name = "protection_sociale", schema = "rh")
public class ProtectionSociale extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Column(length = 150)
    private String assureur;

    @Column(name = "numero_assurance", length = 50)
    private String numeroAssurance;

    @Column(name = "assurance_debut")
    private LocalDate assuranceDebut;

    @Column(name = "assurance_fin")
    private LocalDate assuranceFin;

    @Column(name = "numero_pension", length = 50)
    private String numeroPension;

    @Column(name = "date_retraite_prevue")
    private LocalDate dateRetraitePrevue;

    @Column(length = 500)
    private String observations;

    protected ProtectionSociale() {
    }

    public ProtectionSociale(Long agentId) {
        this.agentId = agentId;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public String getAssureur() { return assureur; }
    public void setAssureur(String assureur) { this.assureur = assureur; }
    public String getNumeroAssurance() { return numeroAssurance; }
    public void setNumeroAssurance(String numeroAssurance) { this.numeroAssurance = numeroAssurance; }
    public LocalDate getAssuranceDebut() { return assuranceDebut; }
    public void setAssuranceDebut(LocalDate assuranceDebut) { this.assuranceDebut = assuranceDebut; }
    public LocalDate getAssuranceFin() { return assuranceFin; }
    public void setAssuranceFin(LocalDate assuranceFin) { this.assuranceFin = assuranceFin; }
    public String getNumeroPension() { return numeroPension; }
    public void setNumeroPension(String numeroPension) { this.numeroPension = numeroPension; }
    public LocalDate getDateRetraitePrevue() { return dateRetraitePrevue; }
    public void setDateRetraitePrevue(LocalDate dateRetraitePrevue) { this.dateRetraitePrevue = dateRetraitePrevue; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
