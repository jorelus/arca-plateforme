package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Type de congé paramétrable (Q18, D-35). */
@Entity
@Table(name = "type_conge", schema = "rh")
public class TypeConge extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String libelle;

    @Column(name = "decompte_solde", nullable = false)
    private boolean decompteSolde;

    @Column(name = "jours_par_exercice")
    private Integer joursParExercice;

    @Column(name = "justificatif_requis", nullable = false)
    private boolean justificatifRequis;

    @Column(nullable = false)
    private boolean actif = true;

    /** Type dont le solde est débité (autorisation d'absence imputée sur le congé annuel, art. 109). */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "impute_sur_id")
    private TypeConge imputeSur;

    @Column(name = "plafond_jours")
    private Integer plafondJours;

    @Column(name = "plafond_par_exercice", nullable = false)
    private boolean plafondParExercice;

    protected TypeConge() {
    }

    public TypeConge(String code, String libelle) {
        this.code = code;
        this.libelle = libelle;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public boolean isDecompteSolde() { return decompteSolde; }
    public void setDecompteSolde(boolean decompteSolde) { this.decompteSolde = decompteSolde; }
    public Integer getJoursParExercice() { return joursParExercice; }
    public void setJoursParExercice(Integer joursParExercice) { this.joursParExercice = joursParExercice; }
    public boolean isJustificatifRequis() { return justificatifRequis; }
    public void setJustificatifRequis(boolean justificatifRequis) { this.justificatifRequis = justificatifRequis; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public TypeConge getImputeSur() { return imputeSur; }
    public void setImputeSur(TypeConge imputeSur) { this.imputeSur = imputeSur; }
    public Integer getPlafondJours() { return plafondJours; }
    public void setPlafondJours(Integer plafondJours) { this.plafondJours = plafondJours; }
    public boolean isPlafondParExercice() { return plafondParExercice; }
    public void setPlafondParExercice(boolean plafondParExercice) { this.plafondParExercice = plafondParExercice; }

    /** Le type dont le solde porte ce congé : lui-même s'il est à solde, celui qu'il débite, sinon aucun. */
    public TypeConge typeSolde() {
        return decompteSolde ? this : imputeSur;
    }
}
