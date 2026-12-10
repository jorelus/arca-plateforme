package ht.arca.plateforme.patrimoine.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Poste utilisé d'une licence : sur un bien informatique ou au nom d'un agent. */
@Entity
@Table(name = "attribution_licence", schema = "patrimoine")
public class AttributionLicence extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "licence_id", nullable = false) private Long licenceId;
    @Column(name = "bien_id") private Long bienId;
    @Column(name = "agent_id") private Long agentId;
    @Column(name = "date_debut", nullable = false) private LocalDate dateDebut;
    @Column(name = "date_fin") private LocalDate dateFin;

    protected AttributionLicence() {
    }

    public AttributionLicence(Long licenceId, Long bienId, Long agentId, LocalDate dateDebut) {
        this.licenceId = licenceId;
        this.bienId = bienId;
        this.agentId = agentId;
        this.dateDebut = dateDebut;
    }

    public void liberer(LocalDate date) {
        this.dateFin = date;
    }

    public Long getId() { return id; }
    public Long getLicenceId() { return licenceId; }
    public Long getBienId() { return bienId; }
    public Long getAgentId() { return agentId; }
    public LocalDate getDateDebut() { return dateDebut; }
    public LocalDate getDateFin() { return dateFin; }
}
