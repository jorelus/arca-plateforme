package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.domaine.StatutCompagnie;
import ht.arca.plateforme.agrement.depot.ParametresAgrementDepot;
import ht.arca.plateforme.agrement.domaine.ParametresAgrement;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Disponibilité d'un nom (CER-02, D-27) : le nom saisi est normalisé puis comparé à toutes les
 * fiches qui bloquent encore un nom, quelle que soit leur direction (un nom pris l'est pour toute
 * l'ARCA). Résultat : disponible, indisponible (même nom normalisé) ou à vérifier (noms proches,
 * au-dessus du seuil réglable).
 */
@Service
public class DisponibiliteService {

    /** Nombre de noms proches renvoyés au plus. */
    static final int MAX_SIMILAIRES = 10;

    private final JdbcClient jdbc;
    private final ParametresAgrementDepot parametres;

    public DisponibiliteService(JdbcClient jdbc, ParametresAgrementDepot parametres) {
        this.jdbc = jdbc;
        this.parametres = parametres;
    }

    public enum Resultat { DISPONIBLE, INDISPONIBLE, A_VERIFIER }

    public record Correspondance(Long id, String raisonSociale, String sigle, String typeLibelle,
                                 StatutCompagnie statut, double ressemblance) {
    }

    public record Reponse(String nom, String nomNormalise, Resultat resultat, double seuil,
                          List<Correspondance> identiques, List<Correspondance> similaires) {
    }

    private record Fiche(Long id, String raisonSociale, String sigle, String nomNormalise, String typeLibelle,
                         String statut) {
    }

    /**
     * Compare le nom demandé à toutes les fiches non annulées : nom identique ou ressemblant, selon le seuil réglé.
     */
    @Transactional(readOnly = true)
    public Reponse verifier(String nom) {
        String normalise = NormalisationNom.normaliser(nom);
        if (normalise.isEmpty()) {
            throw new ErreurMetier("NOM_VIDE", "Saisissez un nom contenant des lettres ou des chiffres.");
        }
        double seuil = parametres.findById(ParametresAgrement.ID).orElseThrow().getSeuilSimilarite().doubleValue();
        List<Fiche> fiches = jdbc.sql("""
                        SELECT c.id, c.raison_sociale, c.sigle, c.nom_normalise, t.libelle, c.statut
                        FROM agrement.compagnie c JOIN agrement.type_compagnie t ON t.id = c.type_compagnie_id
                        WHERE c.statut <> 'ANNULEE'""")
                .query((rs, i) -> new Fiche(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6)))
                .list();
        List<Correspondance> identiques = new ArrayList<>();
        List<Correspondance> similaires = new ArrayList<>();
        for (Fiche f : fiches) {
            if (f.nomNormalise().equals(normalise)) {
                identiques.add(correspondance(f, 1));
                continue;
            }
            double r = Similarite.entre(normalise, f.nomNormalise());
            if (r >= seuil) {
                similaires.add(correspondance(f, r));
            }
        }
        similaires.sort(Comparator.comparingDouble(Correspondance::ressemblance).reversed()
                .thenComparing(Correspondance::raisonSociale));
        Resultat resultat = !identiques.isEmpty() ? Resultat.INDISPONIBLE
                : !similaires.isEmpty() ? Resultat.A_VERIFIER : Resultat.DISPONIBLE;
        return new Reponse(nom.trim(), normalise, resultat, seuil, identiques,
                similaires.subList(0, Math.min(MAX_SIMILAIRES, similaires.size())));
    }

    private static Correspondance correspondance(Fiche f, double ressemblance) {
        return new Correspondance(f.id(), f.raisonSociale(), f.sigle(), f.typeLibelle(),
                StatutCompagnie.valueOf(f.statut()), Math.round(ressemblance * 100) / 100.0);
    }
}
