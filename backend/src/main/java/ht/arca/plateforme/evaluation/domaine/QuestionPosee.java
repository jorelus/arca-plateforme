package ht.arca.plateforme.evaluation.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Question posée dans une évaluation, avec la réponse de l'agent et celle de son supérieur. */
@Entity
@Table(name = "evaluation_question", schema = "evaluation")
public class QuestionPosee {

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

    /** Ajoutée par le supérieur, hors du questionnaire de la DRH. */
    @Column(nullable = false)
    private boolean propre;

    @Column(name = "agent_valeur")
    private Short agentValeur;

    @Column(name = "agent_texte", length = 4000)
    private String agentTexte;

    @Column(name = "superieur_valeur")
    private Short superieurValeur;

    @Column(name = "superieur_texte", length = 4000)
    private String superieurTexte;

    protected QuestionPosee() {
    }

    public QuestionPosee(int ordre, Rubrique rubrique, String libelle, TypeQuestion type, Repondant repondant,
                         boolean obligatoire, boolean propre) {
        this.ordre = ordre;
        this.rubrique = rubrique;
        this.libelle = libelle;
        this.type = type;
        this.repondant = repondant;
        this.obligatoire = obligatoire;
        this.propre = propre;
    }

    public static QuestionPosee copie(Question q) {
        return new QuestionPosee(q.getOrdre(), q.getRubrique(), q.getLibelle(), q.getType(), q.getRepondant(),
                q.isObligatoire(), false);
    }

    public void repondreAgent(Short valeur, String texte) {
        this.agentValeur = valeur;
        this.agentTexte = texte;
    }

    public void repondreSuperieur(Short valeur, String texte) {
        this.superieurValeur = valeur;
        this.superieurTexte = texte;
    }

    public boolean sansReponseAgent() {
        return type == TypeQuestion.TEXTE ? agentTexte == null : agentValeur == null;
    }

    public boolean sansReponseSuperieur() {
        return type == TypeQuestion.TEXTE ? superieurTexte == null : superieurValeur == null;
    }

    public Long getId() { return id; }
    public int getOrdre() { return ordre; }
    public Rubrique getRubrique() { return rubrique; }
    public String getLibelle() { return libelle; }
    public TypeQuestion getType() { return type; }
    public Repondant getRepondant() { return repondant; }
    public boolean isObligatoire() { return obligatoire; }
    public boolean isPropre() { return propre; }
    public Short getAgentValeur() { return agentValeur; }
    public String getAgentTexte() { return agentTexte; }
    public Short getSuperieurValeur() { return superieurValeur; }
    public String getSuperieurTexte() { return superieurTexte; }
}
