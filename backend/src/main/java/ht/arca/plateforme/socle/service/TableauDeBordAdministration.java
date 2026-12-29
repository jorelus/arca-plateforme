package ht.arca.plateforme.socle.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accueil de l'administrateur système : l'état des comptes et des rôles, borné à sa portée (RG-05).
 * On n'y lit que des comptes du socle, jamais les dossiers du personnel (RG-20). Rien n'est tracé :
 * ce sont les mêmes informations que la liste des comptes.
 */
@Service
public class TableauDeBordAdministration {

    /** Au plus tant de lignes par liste ; le total est donné à part. */
    static final int LIGNES_MAX = 8;
    /** Sans connexion depuis tant de jours, un compte actif est signalé (comptes dormants). */
    static final int JOURS_DORMANT = 90;
    /** Horizon des rôles qui arrivent à échéance. */
    static final int JOURS_ECHEANCE = 30;

    private final JdbcClient jdbc;
    private final CloisonnementService cloisonnement;
    private final DroitsService droits;
    private final Clock horloge;
    private final PorteEntreeAgents porteEntree;

    public TableauDeBordAdministration(JdbcClient jdbc, CloisonnementService cloisonnement, DroitsService droits,
                                       Clock horloge, PorteEntreeAgents porteEntree) {
        this.jdbc = jdbc;
        this.cloisonnement = cloisonnement;
        this.droits = droits;
        this.horloge = horloge;
        this.porteEntree = porteEntree;
    }

    /** Un compte ou une attribution à regarder ; {@code utilisateurId} mène à la fiche du compte. */
    public record Ligne(Long utilisateurId, String nom, String detail) {
    }

    public record Liste(int total, List<Ligne> lignes) {
        static Liste de(List<Ligne> toutes) {
            return new Liste(toutes.size(), toutes.stream().limit(LIGNES_MAX).toList());
        }
    }

    public record Repartition(String cle, String libelle, int nombre) {
    }

    /** Titulaire d'un rôle qui exige la double authentification (D-18). */
    public record Administrateur(Long utilisateurId, String nom, String roles, boolean totpActif,
                                 Instant derniereConnexion) {
    }

    public record TableauDeBord(LocalDate date, int actifs, int suspendus, int desactives,
                                Liste verrouilles, Liste motsDePasseProvisoires, Liste jamaisConnectes,
                                Liste dormants, Liste sansRole, Liste rolesAEcheance, Liste rolesARevoir,
                                Liste sansDossier,
                                List<Administrateur> administrateurs, List<Repartition> titulairesParRole,
                                List<Repartition> parSource) {
    }

    private record Requete(String where, List<Object> params) {
    }

    /** Calcule les chiffres de l'accueil de l'administrateur, limités aux entités qu'il peut consulter. */
    @Transactional(readOnly = true)
    public TableauDeBord calculer() {
        Instant maintenant = horloge.instant();
        LocalDate aujourdhui = droits.aujourdhui();
        Perimetre perimetre = cloisonnement.perimetre(Permissions.UTILISATEUR_LIRE);
        if (perimetre.estVide()) {
            Liste vide = new Liste(0, List.of());
            return new TableauDeBord(aujourdhui, 0, 0, 0, vide, vide, vide, vide, vide, vide, vide, vide,
                    List.of(), List.of(), List.of());
        }
        Requete p = portee(perimetre);

        List<Repartition> statuts = repartition("SELECT u.statut AS cle, u.statut AS libelle, count(*) AS nombre"
                + " FROM socle.utilisateur u" + p.where + " GROUP BY u.statut", p.params);
        int actifs = nombre(statuts, "ACTIF");

        String actif = p.where + " AND u.statut = 'ACTIF'";
        Liste verrouilles = Liste.de(lignes("""
                SELECT u.id, u.prenom || ' ' || u.nom AS nom, u.identifiant AS detail
                FROM socle.utilisateur u""" + actif + " AND u.verrouille_jusqua > ? ORDER BY u.verrouille_jusqua DESC",
                avec(p.params, Timestamp.from(maintenant))));
        Liste provisoires = Liste.de(lignes("""
                SELECT u.id, u.prenom || ' ' || u.nom AS nom, u.identifiant AS detail
                FROM socle.utilisateur u""" + actif
                + " AND u.doit_changer_mdp AND u.source_auth = 'LOCAL' ORDER BY u.cree_le DESC", p.params));
        Liste jamais = Liste.de(lignes("""
                SELECT u.id, u.prenom || ' ' || u.nom AS nom, u.identifiant AS detail
                FROM socle.utilisateur u""" + actif + " AND u.derniere_connexion IS NULL ORDER BY u.cree_le DESC",
                p.params));
        Liste dormants = Liste.de(lignes("""
                SELECT u.id, u.prenom || ' ' || u.nom AS nom,
                       'dernière connexion le ' || to_char(u.derniere_connexion AT TIME ZONE 'America/Port-au-Prince', 'DD/MM/YYYY') AS detail
                FROM socle.utilisateur u""" + actif + " AND u.derniere_connexion < ? ORDER BY u.derniere_connexion",
                avec(p.params, Timestamp.from(maintenant.minus(JOURS_DORMANT, ChronoUnit.DAYS)))));
        Liste sansRole = Liste.de(lignes("""
                SELECT u.id, u.prenom || ' ' || u.nom AS nom, u.identifiant AS detail
                FROM socle.utilisateur u""" + actif + """
                 AND NOT EXISTS (SELECT 1 FROM socle.utilisateur_role a
                                 WHERE a.utilisateur_id = u.id AND a.retiree_le IS NULL
                                   AND a.date_debut <= ? AND (a.date_fin IS NULL OR a.date_fin >= ?))
                ORDER BY u.nom, u.prenom""", avec(p.params, aujourdhui, aujourdhui)));
        Liste echeances = Liste.de(lignes("""
                SELECT u.id, u.prenom || ' ' || u.nom AS nom,
                       r.libelle || ' jusqu''au ' || to_char(a.date_fin, 'DD/MM/YYYY') AS detail
                FROM socle.utilisateur_role a
                JOIN socle.utilisateur u ON u.id = a.utilisateur_id
                JOIN socle.role r ON r.id = a.role_id""" + actif + """
                 AND a.retiree_le IS NULL AND a.date_debut <= ? AND a.date_fin BETWEEN ? AND ?
                ORDER BY a.date_fin, u.nom""",
                avec(p.params, aujourdhui, aujourdhui, aujourdhui.plusDays(JOURS_ECHEANCE))));

        // Mutations dont les rôles ne sont pas encore vérifiés ; un compte sans rôle en vigueur ou à venir n'y est pas.
        Liste aRevoir = Liste.de(lignes("""
                SELECT u.id, u.prenom || ' ' || u.nom AS nom,
                       'de ' || coalesce(q.libelle, '?') || ' à ' || d.libelle || ', le '
                       || to_char(u.roles_a_revoir_depuis AT TIME ZONE 'America/Port-au-Prince', 'DD/MM/YYYY') AS detail
                FROM socle.utilisateur u
                JOIN socle.direction d ON d.id = u.direction_id
                LEFT JOIN socle.direction q ON q.id = u.ancienne_direction_id""" + p.where + """
                 AND u.statut <> 'DESACTIVE' AND u.roles_a_revoir_depuis IS NOT NULL
                 AND EXISTS (SELECT 1 FROM socle.utilisateur_role a
                             WHERE a.utilisateur_id = u.id AND a.retiree_le IS NULL
                               AND (a.date_fin IS NULL OR a.date_fin >= ?))
                ORDER BY u.roles_a_revoir_depuis""", avec(p.params, aujourdhui)));

        Liste sansDossier = Liste.de(porteEntree.comptesSansDossier(perimetre).stream()
                .map(u -> new Ligne(u.getId(), u.getNomComplet(), u.getIdentifiant())).toList());

        List<Object> pRoles = avec(p.params, aujourdhui, aujourdhui);
        String rolesDuJour = """
                 AND a.retiree_le IS NULL AND a.date_debut <= ? AND (a.date_fin IS NULL OR a.date_fin >= ?)""";
        List<Administrateur> admins = jdbc.sql("""
                SELECT u.id AS utilisateur_id, u.prenom || ' ' || u.nom AS nom,
                       string_agg(DISTINCT r.libelle, ', ') AS roles, u.totp_actif, u.derniere_connexion
                FROM socle.utilisateur_role a
                JOIN socle.utilisateur u ON u.id = a.utilisateur_id
                JOIN socle.role r ON r.id = a.role_id AND r.exige_2fa""" + actif + rolesDuJour + """

                GROUP BY u.id ORDER BY u.totp_actif, u.nom, u.prenom""")
                .params(pRoles).query(Administrateur.class).list();
        List<Repartition> parRole = repartition("""
                SELECT r.code AS cle, r.libelle, count(DISTINCT u.id) AS nombre
                FROM socle.utilisateur_role a
                JOIN socle.utilisateur u ON u.id = a.utilisateur_id
                JOIN socle.role r ON r.id = a.role_id""" + actif + rolesDuJour + """

                GROUP BY r.code, r.libelle ORDER BY nombre DESC, r.libelle""", pRoles);
        List<Repartition> parSource = repartition("""
                SELECT u.source_auth AS cle, u.source_auth AS libelle, count(*) AS nombre
                FROM socle.utilisateur u""" + actif + " GROUP BY u.source_auth ORDER BY u.source_auth", p.params);

        return new TableauDeBord(aujourdhui, actifs, nombre(statuts, "SUSPENDU"), nombre(statuts, "DESACTIVE"),
                verrouilles, provisoires, jamais, dormants, sansRole, echeances, aRevoir, sansDossier, admins, parRole, parSource);
    }

    /** Hors portée « toute l'ARCA », seuls les comptes rattachés aux directions couvertes. */
    private static Requete portee(Perimetre perimetre) {
        if (perimetre.touteLArca()) {
            return new Requete(" WHERE true", List.of());
        }
        String directions = perimetre.directions().stream().map(String::valueOf)
                .collect(Collectors.joining(",", "{", "}"));
        return new Requete(" WHERE u.direction_id = ANY (?::bigint[])", List.of(directions));
    }

    private static List<Object> avec(List<Object> params, Object... autres) {
        List<Object> tous = new ArrayList<>(params);
        tous.addAll(List.of(autres));
        return tous;
    }

    private List<Ligne> lignes(String sql, List<Object> params) {
        return jdbc.sql(sql).params(params).query((rs, i) ->
                new Ligne(rs.getLong("id"), rs.getString("nom"), rs.getString("detail"))).list();
    }

    private List<Repartition> repartition(String sql, List<Object> params) {
        return jdbc.sql(sql).params(params).query((rs, i) ->
                new Repartition(rs.getString("cle"), rs.getString("libelle"), rs.getInt("nombre"))).list();
    }

    private static int nombre(List<Repartition> repartition, String cle) {
        return repartition.stream().filter(r -> r.cle().equals(cle)).mapToInt(Repartition::nombre).sum();
    }
}
