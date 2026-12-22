package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Formation suivie par un agent, avec le certificat obtenu s'il y en a un. */
@Entity
@Table(name = "formation_suivie", schema = "rh")
public class FormationSuivie extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Column(nullable = false, length = 200)
    private String intitule;

    @Column(length = 200)
    private String organisme;

    @Column(length = 150)
    private String lieu;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(name = "certificat_obtenu", nullable = false)
    private boolean certificatObtenu;

    @Column(length = 200)
    private String certificat;

    @Column(length = 500)
    private String observations;

    protected FormationSuivie() {
    }

    public FormationSuivie(Long agentId) {
        this.agentId = agentId;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public String getIntitule() { return intitule; }
    public void setIntitule(String intitule) { this.intitule = intitule; }
    public String getOrganisme() { return organisme; }
    public void setOrganisme(String organisme) { this.organisme = organisme; }
    public String getLieu() { return lieu; }
    public void setLieu(String lieu) { this.lieu = lieu; }
    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
    public boolean isCertificatObtenu() { return certificatObtenu; }
    public void setCertificatObtenu(boolean certificatObtenu) { this.certificatObtenu = certificatObtenu; }
    public String getCertificat() { return certificat; }
    public void setCertificat(String certificat) { this.certificat = certificat; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}
