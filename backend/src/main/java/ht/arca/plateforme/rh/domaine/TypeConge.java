package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
}
