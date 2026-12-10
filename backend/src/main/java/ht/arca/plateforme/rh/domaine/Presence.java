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
import java.time.LocalTime;

/** Présence ou absence d'un agent pour un jour (RH-03). */
@Entity
@Table(name = "presence", schema = "rh")
public class Presence extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false)
    private Long agentId;

    @Column(nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private StatutPresence statut;

    @Column(name = "heure_arrivee")
    private LocalTime heureArrivee;

    @Column(name = "heure_depart")
    private LocalTime heureDepart;

    @Column(length = 300)
    private String motif;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SourcePresence source;

    protected Presence() {
    }

    public Presence(Long agentId, LocalDate date) {
        this.agentId = agentId;
        this.date = date;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public LocalDate getDate() { return date; }
    public StatutPresence getStatut() { return statut; }
    public void setStatut(StatutPresence statut) { this.statut = statut; }
    public LocalTime getHeureArrivee() { return heureArrivee; }
    public void setHeureArrivee(LocalTime heureArrivee) { this.heureArrivee = heureArrivee; }
    public LocalTime getHeureDepart() { return heureDepart; }
    public void setHeureDepart(LocalTime heureDepart) { this.heureDepart = heureDepart; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public SourcePresence getSource() { return source; }
    public void setSource(SourcePresence source) { this.source = source; }
}
