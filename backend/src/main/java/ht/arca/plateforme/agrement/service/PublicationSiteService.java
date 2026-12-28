package ht.arca.plateforme.agrement.service;

import ht.arca.plateforme.agrement.depot.ParametresAgrementDepot;
import ht.arca.plateforme.agrement.domaine.ParametresAgrement;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Copie de nuit des noms vers le site web (CER-10, D-28). La liste contient, pour chaque compagnie qui
 * bloque un nom (toutes sauf les fiches annulées, D-26), la raison sociale, le sigle, le nom normalisé,
 * le type et le statut : aucune adresse, aucun identifiant légal, aucun représentant. Le site compare
 * lui-même le nom saisi par le public, avec les mêmes règles (docs/site-web-noms.md).
 */
@Service
public class PublicationSiteService {

    private static final Logger LOG = LoggerFactory.getLogger(PublicationSiteService.class);
    static final String NOTIF_ECHEC = "ECHEC_PUBLICATION_SITE";
    public static final int VERSION_FORMAT = 1;

    public record NomPublie(String nom, String sigle, String nomNormalise, String type, String statut) {
    }

    public record Liste(int versionFormat, Instant genereLe, double seuilSimilarite, int nombre, List<NomPublie> noms) {
    }

    public record Publication(Long id, Instant debut, Instant fin, String statut, String destination, int nombre,
                              String empreinteSha256, String message, Long lancePar) {
    }

    private final DestinationSite destination;
    private final ParametresAgrementDepot parametres;
    private final DroitsService droits;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final JdbcClient jdbc;
    private final Clock horloge;
    private final JsonMapper json = JsonMapper.builder().build();

    public PublicationSiteService(DestinationSite destination, ParametresAgrementDepot parametres, DroitsService droits,
                                  NotificationService notifications, JournalAudit audit, JdbcClient jdbc, Clock horloge) {
        this.destination = destination;
        this.parametres = parametres;
        this.droits = droits;
        this.notifications = notifications;
        this.audit = audit;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    public String destination() {
        return destination.description();
    }

    public boolean configuree() {
        return destination.configuree();
    }

    /** La liste telle qu'elle partirait maintenant. */
    public Liste liste() {
        List<NomPublie> noms = jdbc.sql("""
                        SELECT c.raison_sociale, c.sigle, c.nom_normalise, t.libelle, c.statut
                        FROM agrement.compagnie c JOIN agrement.type_compagnie t ON t.id = c.type_compagnie_id
                        WHERE c.statut <> 'ANNULEE'
                        ORDER BY c.nom_normalise, c.id""")
                .query((rs, i) -> new NomPublie(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5)))
                .list();
        double seuil = parametres.findById(ParametresAgrement.ID).orElseThrow().getSeuilSimilarite().doubleValue();
        return new Liste(VERSION_FORMAT, horloge.instant(), seuil, noms.size(), noms);
    }

    public byte[] contenu(Liste liste) {
        return json.writeValueAsBytes(liste);
    }

    /** Envoi de la nuit (3 h, heure d'Haïti, après l'import SYSADEC), sans utilisateur connecté. */
    @Scheduled(cron = "${arca.agrement.site.planification:0 0 3 * * *}", zone = "America/Port-au-Prince")
    public void envoiNocturne() {
        publier();
    }

    /**
     * Prépare la liste et l'envoie au site. Un échec (site injoignable, refus) est inscrit avec son
     * message, au journal et dans les notifications des agents qui gèrent le registre.
     */
    public Publication publier() {
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        Long lanceur = u == null ? null : u.id();
        Instant debut = horloge.instant();
        Liste liste = liste();
        byte[] contenu = contenu(liste);
        String empreinte = CertificatService.sha256(contenu);
        String statut;
        String message = null;
        if (!destination.configuree()) {
            statut = "NON_CONFIGUREE";
        } else {
            try {
                destination.envoyer(contenu, empreinte);
                statut = "REUSSIE";
            } catch (RuntimeException e) {
                LOG.warn("Envoi de la liste des noms au site en échec : {}", e.getMessage());
                statut = "ECHEC";
                message = tronquer("Le site n'a pas reçu la liste : " + e.getMessage());
            }
        }
        Long id = jdbc.sql("""
                        INSERT INTO agrement.publication_site
                            (debut, fin, statut, destination, nombre, empreinte_sha256, message, lance_par)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(java.sql.Timestamp.from(debut), java.sql.Timestamp.from(horloge.instant()), statut,
                        tronquer300(destination.description()), liste.nombre(), empreinte, message, lanceur)
                .query(Long.class).single();
        Map<String, Object> apres = new LinkedHashMap<>();
        apres.put("statut", statut);
        apres.put("nombre", liste.nombre());
        apres.put("empreinte_sha256", empreinte);
        EvenementAudit.Builder e = EvenementAudit.de(Module.AGREMENT, ActionAudit.EXPORT,
                        "Liste des noms pour le site web : " + liste.nombre() + " nom(s), " + statut.toLowerCase())
                .entite("publication_site", id).apres(apres);
        audit.enregistrer(("ECHEC".equals(statut) ? e.echec() : e).construire());
        if ("ECHEC".equals(statut)) {
            prevenir(message);
        }
        return publication(id);
    }

    public List<Publication> dernieres() {
        return jdbc.sql(SELECT + " ORDER BY debut DESC, id DESC LIMIT 20").query(PublicationSiteService::lire).list();
    }

    private Publication publication(Long id) {
        return jdbc.sql(SELECT + " WHERE id = ?").param(id).query(PublicationSiteService::lire).single();
    }

    private static final String SELECT = """
            SELECT id, debut, fin, statut, destination, nombre, empreinte_sha256, message, lance_par
            FROM agrement.publication_site""";

    /** Lit une publication dans une ligne de résultat. */
    private static Publication lire(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        java.sql.Timestamp fin = rs.getTimestamp("fin");
        return new Publication(rs.getLong("id"), rs.getTimestamp("debut").toInstant(),
                fin == null ? null : fin.toInstant(), rs.getString("statut"), rs.getString("destination"),
                rs.getInt("nombre"), rs.getString("empreinte_sha256"), rs.getString("message"),
                (Long) rs.getObject("lance_par"));
    }

    /** Prévient les gestionnaires des compagnies que le site web n'a pas été mis à jour. */
    private void prevenir(String message) {
        Set<Long> destinataires = new TreeSet<>();
        jdbc.sql("SELECT DISTINCT direction_id FROM agrement.compagnie").query(Long.class).list()
                .forEach(d -> destinataires.addAll(droits.titulaires(PermissionsAgrement.COMPAGNIE_GERER, d)));
        notifications.notifierTous(destinataires, Module.AGREMENT, NOTIF_ECHEC, "Site web non mis à jour",
                message.length() <= 500 ? message : message.substring(0, 500), "/agrement/site-web");
    }

    private static String tronquer(String s) {
        return s.length() <= 1000 ? s : s.substring(0, 1000);
    }

    private static String tronquer300(String s) {
        return s.length() <= 300 ? s : s.substring(0, 300);
    }
}
