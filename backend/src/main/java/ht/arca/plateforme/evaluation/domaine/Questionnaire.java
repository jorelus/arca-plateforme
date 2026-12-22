package ht.arca.plateforme.evaluation.domaine;

import ht.arca.plateforme.socle.domaine.EntiteSuivie;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/** Modèle de questions préparé par la DRH ; chaque campagne en choisit un. */
@Entity
@Table(name = "questionnaire", schema = "evaluation")
public class Questionnaire extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String intitule;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private boolean actif = true;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "questionnaire_id", nullable = false, updatable = false)
    @OrderBy("ordre")
    private List<Question> questions = new ArrayList<>();

    public Long getId() { return id; }
    public String getIntitule() { return intitule; }
    public void setIntitule(String intitule) { this.intitule = intitule; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public List<Question> getQuestions() { return questions; }

    public void remplacerQuestions(List<Question> nouvelles) {
        questions.clear();
        questions.addAll(nouvelles);
    }
}
