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
import java.math.BigDecimal;
import java.time.LocalDate;

/** Prêt d'un agent, à une banque ou interne. */
@Entity
@Table(name = "pret", schema = "rh")
public class Pret extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TypePret type;

    @Column(name = "banque_code", length = 20)
    private String banqueCode;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal montant;

    @Column(name = "date_pret")
    private LocalDate datePret;

    @Column(name = "rembourse_le")
    private LocalDate rembourseLe;

    protected Pret() {
    }

    public Pret(Long agentId) {
        this.agentId = agentId;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public TypePret getType() { return type; }
    public void setType(TypePret type) { this.type = type; }
    public String getBanqueCode() { return banqueCode; }
    public void setBanqueCode(String banqueCode) { this.banqueCode = banqueCode; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    public LocalDate getDatePret() { return datePret; }
    public void setDatePret(LocalDate datePret) { this.datePret = datePret; }
    public LocalDate getRembourseLe() { return rembourseLe; }
    public void setRembourseLe(LocalDate rembourseLe) { this.rembourseLe = rembourseLe; }
}
