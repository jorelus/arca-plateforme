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
import java.time.LocalDate;

/** Proche d'un agent : conjoint, enfant, parent, à charge ou non. */
@Entity
@Table(name = "proche", schema = "rh")
public class Proche extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LienProche lien;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(length = 1)
    private String sexe;

    @Column(name = "date_naissance")
    private LocalDate dateNaissance;

    @Column(length = 30)
    private String telephone;

    @Column(name = "a_charge", nullable = false)
    private boolean aCharge;

    /** Reçoit la pension au décès de l'agent ; le partage relève d'une autre direction. */
    @Column(name = "beneficiaire_pension", nullable = false)
    private boolean beneficiairePension;

    /** Enfant majeur frappé d'une incapacité absolue de travailler (décret du 9 octobre 2015, art. 12). */
    @Column(nullable = false)
    private boolean incapacite;

    @Column(length = 300)
    private String observations;

    protected Proche() {
    }

    public Proche(Long agentId) {
        this.agentId = agentId;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public LienProche getLien() { return lien; }
    public void setLien(LienProche lien) { this.lien = lien; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getPrenom() { return prenom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }
    public String getSexe() { return sexe; }
    public void setSexe(String sexe) { this.sexe = sexe; }
    public LocalDate getDateNaissance() { return dateNaissance; }
    public void setDateNaissance(LocalDate dateNaissance) { this.dateNaissance = dateNaissance; }
    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }
    public boolean isACharge() { return aCharge; }
    public void setACharge(boolean aCharge) { this.aCharge = aCharge; }
    public boolean isBeneficiairePension() { return beneficiairePension; }
    public void setBeneficiairePension(boolean beneficiairePension) { this.beneficiairePension = beneficiairePension; }
    public boolean isIncapacite() { return incapacite; }
    public void setIncapacite(boolean incapacite) { this.incapacite = incapacite; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
