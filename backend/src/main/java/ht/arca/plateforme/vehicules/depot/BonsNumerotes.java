package ht.arca.plateforme.vehicules.depot;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Bons achetés, un par numéro de série, et l'endroit où chacun se trouve. */
@Repository
public class BonsNumerotes {

    private static final String LIBRE = " and b.bon_id is null and b.perdu_le is null ";
    private static final String AU_STOCK = " and b.dotation_id is null " + LIBRE;

    private final JdbcClient jdbc;
    private final JdbcTemplate lots;

    public BonsNumerotes(JdbcClient jdbc, JdbcTemplate lots) {
        this.jdbc = jdbc;
        this.lots = lots;
    }

    public record Lot(Long id, int valeur, String premier, String dernier, int nombre, LocalDate dateAchat, String fournisseur,
                      String facture, String observations, int auStock) {
    }

    /** {@code remis} : chez une direction ou une personne ; {@code donnes} : donnés pour un véhicule. */
    public record Total(int valeur, long achetes, long auStock, long remis, long donnes, long perdus) {
    }

    /** Numéros qui se suivent. {@code cible} : la dotation ou le bon qui les porte. */
    public record Plage(Long cible, int valeur, String premier, String dernier, int nombre) {
    }

    public record Numero(Long id, int valeur, String numero, LocalDate dateAchat, String fournisseur, Long directionId, Long agentId,
                         String membreConseil, LocalDate dateRemise, String recuPar, String bon, LocalDate dateBon, Long vehiculeId,
                         String chauffeur, LocalDate perduLe, String motifPerte) {
    }

    // Achats ---------------------------------------------------------------------------------------

    /** Enregistre un achat et crée un bon par numéro. */
    public Long ajouterLot(int valeur, List<String> numeros, LocalDate achat, String fournisseur, String facture, String observations) {
        Long lot = jdbc.sql("""
                insert into vehicules.lot_bons (valeur, premier, dernier, nombre, date_achat, fournisseur, facture, observations)
                values (?, ?, ?, ?, ?, ?, ?, ?) returning id""")
                .params(java.util.Arrays.asList(valeur, numeros.getFirst(), numeros.getLast(), numeros.size(), achat, fournisseur, facture,
                        observations)).query(Long.class).single();
        List<Object[]> lignes = new java.util.ArrayList<>();
        for (int i = 0; i < numeros.size(); i++) {
            lignes.add(new Object[] {lot, i, valeur, numeros.get(i)});
        }
        lots.batchUpdate("insert into vehicules.bon_numerote (lot_id, rang, valeur, numero) values (?, ?, ?, ?)", lignes);
        return lot;
    }

    /** Achats de bons, du plus récent au plus ancien, avec ce qu'il en reste au stock. */
    public List<Lot> lots() {
        return jdbc.sql("""
                select l.id, l.valeur, l.premier, l.dernier, l.nombre, l.date_achat, l.fournisseur, l.facture, l.observations,
                       (select count(*) from vehicules.bon_numerote b where b.lot_id = l.id""" + AU_STOCK + """
                ) as au_stock
                from vehicules.lot_bons l order by l.date_achat desc, l.id desc""").query(Lot.class).list();
    }

    /** Faux si un bon du lot a déjà servi : le lot reste. */
    public boolean supprimerLot(Long id) {
        return jdbc.sql("delete from vehicules.lot_bons l where l.id = ? and not exists (select 1 from vehicules.bon_numerote b "
                + "where b.lot_id = l.id and (b.dotation_id is not null or b.bon_id is not null or b.perdu_le is not null))")
                .param(id).update() == 1;
    }

    // Situation ------------------------------------------------------------------------------------

    /** Pour chaque valeur : bons achetés, au stock, remis, donnés et perdus. */
    public List<Total> totaux() {
        return jdbc.sql("""
                select valeur, count(*) as achetes,
                       count(*) filter (where perdu_le is null and bon_id is null and dotation_id is null) as au_stock,
                       count(*) filter (where perdu_le is null and bon_id is null and dotation_id is not null) as remis,
                       count(*) filter (where perdu_le is null and bon_id is not null) as donnes,
                       count(*) filter (where perdu_le is not null) as perdus
                from vehicules.bon_numerote group by valeur order by valeur""").query(Total.class).list();
    }

    /** Bons d'une entité déclarés perdus avant d'être donnés : ils ne lui restent plus. */
    public List<TotalBons> perdusDesEntites() {
        return jdbc.sql("""
                select d.direction_id, b.valeur, count(*) as nombre
                from vehicules.bon_numerote b join vehicules.dotation_carburant d on d.id = b.dotation_id
                where d.direction_id is not null and b.perdu_le is not null and b.bon_id is null
                group by d.direction_id, b.valeur""").query(TotalBons.class).list();
    }

    public List<Plage> plagesDesDotations(Collection<Long> ids) {
        return plages("b.dotation_id", "b.dotation_id in (:ids)", ids);
    }

    public List<Plage> plagesDesBons(Collection<Long> ids) {
        return plages("b.bon_id", "b.bon_id in (:ids)", ids);
    }

    /** Bons encore entre les mains des directions et des personnes, par dotation. */
    public List<Plage> plagesRemises() {
        return plages("b.dotation_id", "b.dotation_id is not null" + LIBRE, null);
    }

    public List<Plage> plagesAuStock() {
        return plages("null::bigint", "true" + AU_STOCK, null);
    }

    /** Regroupe les numéros qui se suivent en plages (premier, dernier), dans l'ordre de l'achat. */
    private List<Plage> plages(String cible, String filtre, Collection<Long> ids) {
        if (ids != null && ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("select cible, valeur, (array_agg(numero order by rang))[1] as premier, "
                + "(array_agg(numero order by rang desc))[1] as dernier, count(*) as nombre from ("
                + "select " + cible + " as cible, b.valeur, b.numero, b.rang, b.lot_id, "
                + "b.rang - row_number() over (partition by " + cible + ", b.lot_id order by b.rang) as suite "
                + "from vehicules.bon_numerote b where " + filtre + ") x group by cible, valeur, lot_id, suite "
                + "order by valeur, lot_id, min(rang)").param("ids", ids).query(Plage.class).list();
    }

    // Mouvements -----------------------------------------------------------------------------------

    public boolean estSuivie(int valeur) {
        return jdbc.sql("select exists (select 1 from vehicules.bon_numerote where valeur = ?)").param(valeur).query(Boolean.class).single();
    }

    /** Les plus anciens bons du stock. */
    public List<Long> prochainsAuStock(int valeur, int nombre) {
        return jdbc.sql("select b.id from vehicules.bon_numerote b join vehicules.lot_bons l on l.id = b.lot_id where b.valeur = ?" + AU_STOCK
                + "order by l.date_achat, l.id, b.rang limit ?").params(valeur, nombre).query(Long.class).list();
    }

    /** Les plus anciens bons qui restent à l'entité. */
    public List<Long> prochainsDeLEntite(Long directionId, int valeur, int nombre) {
        return jdbc.sql("select b.id from vehicules.bon_numerote b join vehicules.dotation_carburant d on d.id = b.dotation_id "
                + "where b.valeur = ? and d.direction_id = ?" + LIBRE + "order by d.mois, d.id, b.lot_id, b.rang limit ?")
                .params(valeur, directionId, nombre).query(Long.class).list();
    }

    /** Vide si ce numéro n'est pas libre au stock ({@code directionId} vide) ou chez l'entité. */
    public Optional<Long> libre(int valeur, String numero, Long directionId) {
        return directionId == null
                ? jdbc.sql("select b.id from vehicules.bon_numerote b where b.valeur = ? and b.numero = ?" + AU_STOCK)
                        .params(valeur, numero).query(Long.class).optional()
                : jdbc.sql("select b.id from vehicules.bon_numerote b join vehicules.dotation_carburant d on d.id = b.dotation_id "
                        + "where b.valeur = ? and b.numero = ? and d.direction_id = ?" + LIBRE)
                        .params(valeur, numero, directionId).query(Long.class).optional();
    }

    public void remettre(List<Long> ids, Long dotationId) {
        attacher("dotation_id", ids, dotationId);
    }

    public void donner(List<Long> ids, Long bonId) {
        attacher("bon_id", ids, bonId);
    }

    /** Rattache des bons à une dotation ou à un bon remis, selon la colonne. */
    private void attacher(String colonne, List<Long> ids, Long cible) {
        if (!ids.isEmpty()) {
            jdbc.sql("update vehicules.bon_numerote set " + colonne + " = :cible where id in (:ids)")
                    .param("cible", cible).param("ids", ids).update();
        }
    }

    public int nombreRemis(Long dotationId, int valeur) {
        return jdbc.sql("select count(*) from vehicules.bon_numerote where dotation_id = ? and valeur = ?")
                .params(dotationId, valeur).query(Integer.class).single();
    }

    /** Retour au stock des derniers bons d'une dotation ; donne le nombre de bons vraiment repris. */
    public int reprendreDotation(Long dotationId, int valeur, int nombre) {
        return jdbc.sql("update vehicules.bon_numerote set dotation_id = null where id in (select b.id from vehicules.bon_numerote b "
                + "where b.dotation_id = ? and b.valeur = ?" + LIBRE + "order by b.lot_id desc, b.rang desc limit ?)")
                .params(dotationId, valeur, nombre).update();
    }

    /** Les bons reviennent à l'entité ou au stock, d'où ils venaient. */
    public void reprendreBon(Long bonId, int valeur, int nombre) {
        jdbc.sql("update vehicules.bon_numerote set bon_id = null where id in (select b.id from vehicules.bon_numerote b "
                + "where b.bon_id = ? and b.valeur = ? order by b.lot_id desc, b.rang desc limit ?)")
                .params(bonId, valeur, nombre).update();
    }

    public void noterPerte(Long id, LocalDate date, String motif) {
        jdbc.sql("update vehicules.bon_numerote set perdu_le = ?, motif_perte = ? where id = ?")
                .params(java.util.Arrays.asList(date, motif, id)).update();
    }

    // Recherche ------------------------------------------------------------------------------------

    private static final String NUMERO = """
            select b.id, b.valeur, b.numero, l.date_achat, l.fournisseur, coalesce(d.direction_id, c.direction_id) as direction_id,
                   d.agent_id, d.membre_conseil, d.date_remise, d.recu_par, c.numero as bon, c.date_bon, c.vehicule_id,
                   c.retire_par as chauffeur, b.perdu_le, b.motif_perte
            from vehicules.bon_numerote b join vehicules.lot_bons l on l.id = b.lot_id
            left join vehicules.dotation_carburant d on d.id = b.dotation_id
            left join vehicules.bon_carburant c on c.id = b.bon_id
            """;

    public Optional<Numero> trouver(Long id) {
        return jdbc.sql(NUMERO + "where b.id = ?").param(id).query(Numero.class).optional();
    }

    public List<Numero> chercher(String numero) {
        return jdbc.sql(NUMERO + "where upper(b.numero) = upper(?) or ltrim(b.numero, '0') = ltrim(?, '0') order by b.valeur, b.numero")
                .params(numero, numero).query(Numero.class).list();
    }

    public List<Numero> perdus() {
        return jdbc.sql(NUMERO + "where b.perdu_le is not null order by b.perdu_le desc, b.valeur, b.numero").query(Numero.class).list();
    }

    public List<Numero> auStock(int valeur) {
        return jdbc.sql(NUMERO + "where b.valeur = ?" + AU_STOCK + "order by l.date_achat, l.id, b.rang")
                .param(valeur).query(Numero.class).list();
    }
}
