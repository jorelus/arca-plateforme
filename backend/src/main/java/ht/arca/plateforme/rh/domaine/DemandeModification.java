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
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Modification de dossier demandée par un gestionnaire RH (Orelus, 11 déc.) : elle ne s'applique
 * qu'après l'accord du DRH ou d'un chef de service RH.
 */
@Entity
@Table(name = "demande_modification", schema = "rh")
public class DemandeModification {

    public enum Nature { DOSSIER, PERIODE, PROCHE, EVENEMENT, SANCTION, FORMATION, PROTECTION, PRET }

    public enum Statut { EN_ATTENTE, ACCEPTEE, REFUSEE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false, updatable = false)
    private Long agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Nature nature;

    @Column(name = "periode_id", updatable = false)
    private Long periodeId;

    @Column(name = "proche_id", updatable = false)
    private Long procheId;

    @Column(name = "evenement_id", updatable = false)
    private Long evenementId;

    @Column(name = "sanction_id", updatable = false)
    private Long sanctionId;

    @Column(name = "formation_id", updatable = false)
    private Long formationId;

    @Column(name = "pret_id", updatable = false)
    private Long pretId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb", updatable = false)
    private Map<String, Object> contenu;

    @Column(length = 500, updatable = false)
    private String motif;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut = Statut.EN_ATTENTE;

    @Column(name = "demandee_par", nullable = false, updatable = false)
    private Long demandeePar;

    @Column(name = "demandee_le", nullable = false, updatable = false)
    private Instant demandeeLe;

    @Column(name = "decidee_par")
    private Long decideePar;

    @Column(name = "decidee_le")
    private Instant decideeLe;

    @Column(name = "motif_refus", length = 500)
    private String motifRefus;

    protected DemandeModification() {
    }

    /** {@code objetId} : la ligne visée ; null pour la fiche d'identité, l'assurance et la retraite. */
    public DemandeModification(Long agentId, Nature nature, Long objetId, Map<String, Object> contenu, String motif,
                               Long demandeePar, Instant demandeeLe) {
        this.agentId = agentId;
        this.nature = nature;
        this.periodeId = nature == Nature.PERIODE ? objetId : null;
        this.procheId = nature == Nature.PROCHE ? objetId : null;
        this.evenementId = nature == Nature.EVENEMENT ? objetId : null;
        this.sanctionId = nature == Nature.SANCTION ? objetId : null;
        this.formationId = nature == Nature.FORMATION ? objetId : null;
        this.pretId = nature == Nature.PRET ? objetId : null;
        this.contenu = contenu;
        this.motif = motif;
        this.demandeePar = demandeePar;
        this.demandeeLe = demandeeLe;
    }

    /** Enregistre la décision ; le motif n'est gardé que pour un refus. */
    public void decider(boolean acceptee, Long par, Instant le, String motifRefus) {
        this.statut = acceptee ? Statut.ACCEPTEE : Statut.REFUSEE;
        this.decideePar = par;
        this.decideeLe = le;
        this.motifRefus = acceptee ? null : motifRefus;
    }

    public Long getId() { return id; }
    public Long getAgentId() { return agentId; }
    public Nature getNature() { return nature; }
    public Long getPeriodeId() { return periodeId; }
    public Long getProcheId() { return procheId; }
    public Long getEvenementId() { return evenementId; }
    public Long getSanctionId() { return sanctionId; }
    public Long getFormationId() { return formationId; }
    public Long getPretId() { return pretId; }
    public Map<String, Object> getContenu() { return contenu; }
    public String getMotif() { return motif; }
    public Statut getStatut() { return statut; }
    public Long getDemandeePar() { return demandeePar; }
    public Instant getDemandeeLe() { return demandeeLe; }
    public Long getDecideePar() { return decideePar; }
    public Instant getDecideeLe() { return decideeLe; }
    public String getMotifRefus() { return motifRefus; }
}
