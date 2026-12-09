package ht.arca.plateforme.agrement.domaine;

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

/**
 * Modèle de certificat d'un type de compagnie (CER-05). Le texte contient des champs entre
 * accolades, remplacés à la génération ({@code {raison_sociale}}, {@code {numero}}…).
 * Un seul modèle actif par type.
 */
@Entity
@Table(name = "modele_certificat", schema = "agrement")
public class ModeleCertificat extends EntiteSuivie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "type_compagnie_id", nullable = false)
    private TypeCompagnie type;

    @Column(nullable = false, length = 200)
    private String titre;

    @Column(nullable = false, length = 4000)
    private String texte;

    @Column(name = "mention_bas", length = 500)
    private String mentionBas;

    @Column(nullable = false)
    private boolean actif = true;

    protected ModeleCertificat() {
    }

    public ModeleCertificat(TypeCompagnie type, String titre, String texte, String mentionBas) {
        this.type = type;
        this.titre = titre;
        this.texte = texte;
        this.mentionBas = mentionBas;
    }

    public Long getId() { return id; }
    public TypeCompagnie getType() { return type; }
    public String getTitre() { return titre; }
    public void setTitre(String titre) { this.titre = titre; }
    public String getTexte() { return texte; }
    public void setTexte(String texte) { this.texte = texte; }
    public String getMentionBas() { return mentionBas; }
    public void setMentionBas(String mentionBas) { this.mentionBas = mentionBas; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
