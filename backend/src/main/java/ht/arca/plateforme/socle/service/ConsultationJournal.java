package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recherche et export du journal d'audit (SOC-10) par l'administrateur et l'auditeur interne.
 * L'export est lui-même inscrit au journal (SOC-09).
 */
@Service
public class ConsultationJournal {

    /** Au-delà, l'export demande de resserrer les critères. */
    public static final int EXPORT_MAX = 50_000;

    private final JdbcClient jdbc;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final ZoneId fuseau;

    public ConsultationJournal(JdbcClient jdbc, CloisonnementService cloisonnement, JournalAudit audit,
                               @Value("${arca.fuseau-affichage}") String fuseau) {
        this.jdbc = jdbc;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.fuseau = ZoneId.of(fuseau);
    }

    /**
     * Critères de recherche ; tous facultatifs. Les dates sont des jours à l'heure d'Haïti, bornes incluses.
     */
    public record Criteres(String identifiant, Module module, ActionAudit action, String entiteType, String entiteId,
                           LocalDate du, LocalDate au, Boolean echecsSeulement) {
    }

    public record Ligne(Long id, Instant horodatage, Long utilisateurId, String identifiant, String adresseIp,
                        String module, String action, String entiteType, String entiteId, String resume,
                        String valeursAvant, String valeursApres, String resultat) {
    }

    public record Page(List<Ligne> lignes, long total, int page, int taille) {
    }

    /** Une page du journal, la plus récente d'abord ; vide si l'agent connecté n'a accès à aucune ligne. */
    @Transactional(readOnly = true)
    public Page rechercher(Criteres c, int page, int taille) {
        Requete r = requete(c, Permissions.AUDIT_LIRE);
        long total = r == null ? 0 : jdbc.sql("SELECT count(*) FROM socle.journal_audit j" + r.where)
                .params(r.params).query(Long.class).single();
        List<Ligne> lignes = r == null ? List.of() : jdbc.sql(SELECT + r.where
                        + " ORDER BY j.horodatage DESC, j.id DESC LIMIT " + taille + " OFFSET " + ((long) page * taille))
                .params(r.params).query(Ligne.class).list();
        return new Page(lignes, total, page, taille);
    }

    /** Export CSV (séparateur « ; », UTF-8 avec BOM pour Excel). */
    @Transactional
    public int exporter(Criteres c, Writer sortie) throws IOException {
        Requete r = requete(c, Permissions.AUDIT_EXPORTER);
        List<Ligne> lignes = r == null ? List.of() : jdbc.sql(SELECT + r.where
                        + " ORDER BY j.horodatage DESC, j.id DESC LIMIT " + (EXPORT_MAX + 1))
                .params(r.params).query(Ligne.class).list();
        if (lignes.size() > EXPORT_MAX) {
            throw new ht.arca.plateforme.commun.erreur.ErreurMetier("EXPORT_TROP_GRAND",
                    "Plus de " + EXPORT_MAX + " lignes : resserrez la période ou les critères.");
        }
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.EXPORT,
                        "Export du journal d'audit (" + lignes.size() + " lignes)")
                .entite("journal_audit", null)
                .apres(criteresPourAudit(c))
                .construire());
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(fuseau);
        sortie.write('﻿');
        sortie.write("Date et heure;Identifiant;Adresse IP;Module;Action;Objet;N° objet;Résumé;Résultat;Valeurs avant;Valeurs après\r\n");
        for (Ligne l : lignes) {
            sortie.write(String.join(";", csv(format.format(l.horodatage())), csv(l.identifiant()), csv(l.adresseIp()),
                    csv(l.module()), csv(l.action()), csv(l.entiteType()), csv(l.entiteId()), csv(l.resume()),
                    csv(l.resultat()), csv(l.valeursAvant()), csv(l.valeursApres())));
            sortie.write("\r\n");
        }
        return lignes.size();
    }

    private static final String SELECT = """
            SELECT j.id, j.horodatage, j.utilisateur_id, j.identifiant_saisi AS identifiant,
                   host(j.adresse_ip) AS adresse_ip, j.module, j.action, j.entite_type, j.entite_id, j.resume,
                   j.valeurs_avant::text AS valeurs_avant, j.valeurs_apres::text AS valeurs_apres, j.resultat
            FROM socle.journal_audit j""";

    private record Requete(String where, Object[] params) {
    }

    /**
     * Construit la clause WHERE. Hors portée « toute l'ARCA », seules les lignes des agents
     * rattachés aux directions couvertes sont visibles. Renvoie {@code null} si rien n'est visible.
     */
    private Requete requete(Criteres c, String permission) {
        Perimetre perimetre = cloisonnement.perimetre(permission);
        if (perimetre.estVide()) {
            return null;
        }
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (!perimetre.touteLArca()) {
            conditions.add("j.utilisateur_id IN (SELECT u.id FROM socle.utilisateur u WHERE u.direction_id = ANY (?::bigint[]))");
            params.add(perimetre.directions().stream().map(String::valueOf)
                    .collect(java.util.stream.Collectors.joining(",", "{", "}")));
        }
        if (c.identifiant() != null && !c.identifiant().isBlank()) {
            conditions.add("lower(j.identifiant_saisi) = lower(?)");
            params.add(c.identifiant().trim());
        }
        if (c.module() != null) {
            conditions.add("j.module = ?");
            params.add(c.module().name());
        }
        if (c.action() != null) {
            conditions.add("j.action = ?");
            params.add(c.action().name());
        }
        if (c.entiteType() != null && !c.entiteType().isBlank()) {
            conditions.add("j.entite_type = ?");
            params.add(c.entiteType().trim());
        }
        if (c.entiteId() != null && !c.entiteId().isBlank()) {
            conditions.add("j.entite_id = ?");
            params.add(c.entiteId().trim());
        }
        if (c.du() != null) {
            conditions.add("j.horodatage >= ?");
            params.add(java.sql.Timestamp.from(c.du().atStartOfDay(fuseau).toInstant()));
        }
        if (c.au() != null) {
            conditions.add("j.horodatage < ?");
            params.add(java.sql.Timestamp.from(c.au().plusDays(1).atStartOfDay(fuseau).toInstant()));
        }
        if (Boolean.TRUE.equals(c.echecsSeulement())) {
            conditions.add("j.resultat = 'ECHEC'");
        }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        return new Requete(where, params.toArray());
    }

    /** Les filtres utilisés, sous la forme gardée dans le journal d'audit. */
    private static Map<String, Object> criteresPourAudit(Criteres c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("identifiant", c.identifiant());
        m.put("module", c.module() == null ? null : c.module().name());
        m.put("action", c.action() == null ? null : c.action().name());
        m.put("entite_type", c.entiteType());
        m.put("entite_id", c.entiteId());
        m.put("du", c.du() == null ? null : c.du().toString());
        m.put("au", c.au() == null ? null : c.au().toString());
        return m;
    }

    /** Champ CSV : guillemets si besoin ; neutralise les formules (=, +, -, @) à l'ouverture dans Excel. */
    static String csv(String valeur) {
        if (valeur == null) {
            return "";
        }
        String v = valeur;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
