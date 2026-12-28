package ht.arca.plateforme.patrimoine.depot;

import ht.arca.plateforme.patrimoine.domaine.Domaine;
import ht.arca.plateforme.patrimoine.domaine.ObjetFacture;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Achats et réparations du Patrimoine avec leur nombre de factures. Un bien sans date, valeur ni fournisseur
 * (inventaire repris) et une maintenance faite en interne sans coût n'attendent pas de facture.
 */
@Repository
public class AchatsRequetes {

    private final JdbcClient jdbc;

    public AchatsRequetes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** {@code bienId} : le bien acheté ou réparé, absent pour une licence. */
    public record Achat(ObjetFacture objet, Long id, Long bienId, String reference, String libelle, LocalDate date,
                        String fournisseur, BigDecimal montant, Domaine domaine, Long directionId, long factures) {
    }

    public record Page(List<Achat> elements, long total) {
    }

    /** Portée d'une permission : toute l'ARCA, ou une liste d'entités jamais vide. */
    public record Portee(boolean toutes, Collection<Long> directions) {
    }

    private static final String ACHATS = """
            WITH achat AS (
                SELECT 'BIEN' AS objet, b.id, b.id AS bien_id, b.numero_inventaire AS reference,
                       concat_ws(' ', b.designation, b.marque, b.modele) AS libelle, b.date_achat AS date_achat,
                       b.fournisseur, b.valeur_achat AS montant, c.domaine, b.direction_id,
                       (SELECT count(*) FROM patrimoine.facture f WHERE f.bien_id = b.id AND f.retiree_le IS NULL) AS factures,
                       (b.date_achat IS NOT NULL OR b.valeur_achat IS NOT NULL OR b.fournisseur IS NOT NULL) AS attendue
                FROM patrimoine.bien b JOIN patrimoine.categorie c ON c.id = b.categorie_id
                UNION ALL
                SELECT 'LICENCE', l.id, NULL, l.reference, g.nom, l.date_achat, l.fournisseur, l.cout, 'INFORMATIQUE',
                       l.direction_id,
                       (SELECT count(*) FROM patrimoine.facture f WHERE f.licence_id = l.id AND f.retiree_le IS NULL), true
                FROM patrimoine.licence l JOIN patrimoine.logiciel g ON g.id = l.logiciel_id
                UNION ALL
                SELECT 'MAINTENANCE', m.id, b.id, b.numero_inventaire, m.description, coalesce(m.date_fin, m.date_debut),
                       m.prestataire, m.cout, c.domaine, b.direction_id,
                       (SELECT count(*) FROM patrimoine.facture f WHERE f.maintenance_id = m.id AND f.retiree_le IS NULL),
                       (m.prestataire IS NOT NULL OR m.cout > 0)
                FROM patrimoine.maintenance m
                JOIN patrimoine.bien b ON b.id = m.bien_id
                JOIN patrimoine.categorie c ON c.id = b.categorie_id
            ), visible AS (
                SELECT * FROM achat
                WHERE (factures > 0 OR coalesce(attendue, false))
                  AND (NOT :sansFacture OR factures = 0)
                  AND ((domaine = 'INFORMATIQUE' AND (:infoToutes OR direction_id IN (:info)))
                       OR (domaine = 'LOGISTIQUE' AND (:logiToutes OR direction_id IN (:logi)))
                       OR :consultToutes OR direction_id IN (:consult))
            )
            """;

    /** Une page des achats visibles, du plus récent au plus ancien ; ceux sans date viennent à la fin. */
    public Page lister(Portee info, Portee logi, Portee consult, boolean sansFacture, int page, int taille) {
        long total = requete("SELECT count(*) FROM visible", info, logi, consult, sansFacture).query(Long.class).single();
        List<Achat> elements = requete("SELECT * FROM visible ORDER BY date_achat DESC NULLS LAST, objet, id DESC LIMIT :taille OFFSET :debut",
                info, logi, consult, sansFacture)
                .param("taille", taille).param("debut", (long) page * taille)
                .query((rs, i) -> new Achat(ObjetFacture.valueOf(rs.getString("objet")), rs.getLong("id"),
                        rs.getObject("bien_id", Long.class), rs.getString("reference"), rs.getString("libelle"),
                        rs.getObject("date_achat", LocalDate.class), rs.getString("fournisseur"), rs.getBigDecimal("montant"),
                        Domaine.valueOf(rs.getString("domaine")), rs.getLong("direction_id"), rs.getLong("factures")))
                .list();
        return new Page(elements, total);
    }

    /** Prépare la requête avec les directions que l'utilisateur peut voir pour chaque droit. */
    private JdbcClient.StatementSpec requete(String suite, Portee info, Portee logi, Portee consult, boolean sansFacture) {
        return jdbc.sql(ACHATS + suite).param("sansFacture", sansFacture)
                .param("infoToutes", info.toutes()).param("info", info.directions())
                .param("logiToutes", logi.toutes()).param("logi", logi.directions())
                .param("consultToutes", consult.toutes()).param("consult", consult.directions());
    }
}
