package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/**
 * Poste prévu dans une entité et nombre de places (décret du 17 mai 2005, art. 87 et 88). Les places occupées ne sont
 * pas enregistrées : elles se comptent dans les dossiers du personnel.
 */
@Entity
@Table(name = "poste_prevu", schema = "rh")
public class PostePrevu extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "direction_id", nullable = false, updatable = false)
    private Long directionId;

    @Column(nullable = false, length = 150)
    private String intitule;

    /** Catégorie d'emploi A, B, C ou D (art. 89), facultative. */
    @Column(length = 1)
    private String categorie;

    @Column(length = 1000)
    private String profil;

    @Column(nullable = false)
    private int nombre;

    /** Toutes les façons d'écrire ce poste dans les dossiers, l'intitulé officiel compris. */
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "poste_intitule", schema = "rh", joinColumns = @JoinColumn(name = "poste_prevu_id"))
    private List<IntitulePoste> intitules = new ArrayList<>();

    protected PostePrevu() {
    }

    public PostePrevu(Long directionId) {
        this.directionId = directionId;
    }

    /** Remplace les intitulés, seulement s'ils ont changé (évite une modification inutile en base). */
    public void nommer(String officiel, List<IntitulePoste> tous) {
        this.intitule = officiel;
        if (!intitules.equals(tous)) {
            intitules.clear();
            intitules.addAll(tous);
        }
    }

    public Long getId() { return id; }
    public Long getDirectionId() { return directionId; }
    public String getIntitule() { return intitule; }
    public List<IntitulePoste> getIntitules() { return List.copyOf(intitules); }
    public String getCategorie() { return categorie; }
    public void setCategorie(String categorie) { this.categorie = categorie; }
    public String getProfil() { return profil; }
    public void setProfil(String profil) { this.profil = profil; }
    public int getNombre() { return nombre; }
    public void setNombre(int nombre) { this.nombre = nombre; }
}
