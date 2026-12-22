package ht.arca.plateforme.evaluation.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Une question d'un questionnaire. */
@Entity
@Table(name = "question", schema = "evaluation")
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int ordre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rubrique rubrique;

    @Column(nullable = false, length = 500)
    private String libelle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TypeQuestion type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Repondant repondant;

    @Column(nullable = false)
    private boolean obligatoire;

    protected Question() {
    }

    public Question(int ordre, Rubrique rubrique, String libelle, TypeQuestion type, Repondant repondant,
                    boolean obligatoire) {
        this.ordre = ordre;
        this.rubrique = rubrique;
        this.libelle = libelle;
        this.type = type;
        this.repondant = repondant;
        this.obligatoire = obligatoire;
    }

    public Long getId() { return id; }
    public int getOrdre() { return ordre; }
    public Rubrique getRubrique() { return rubrique; }
    public String getLibelle() { return libelle; }
    public TypeQuestion getType() { return type; }
    public Repondant getRepondant() { return repondant; }
    public boolean isObligatoire() { return obligatoire; }
}
