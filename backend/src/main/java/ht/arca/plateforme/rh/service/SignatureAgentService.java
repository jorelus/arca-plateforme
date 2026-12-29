package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.ComparaisonSignature;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.NotificationService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Signature de l'agent, gardée dans son dossier (Orelus, 28 déc. 2026) : tracée une fois, le jour de la photo de badge,
 * puis reprise par les autres modules à la réception des bons, des biens et des articles. Une nouvelle signature
 * remplace l'ancienne, qui reste avec ses dates pour les remises déjà signées.
 */
@Service
public class SignatureAgentService {

    private static final String COLONNES = "SELECT id, image, motif, enregistree_le, remplacee_le FROM rh.signature_agent ";

    private final JdbcClient jdbc;
    private final DossierService dossiers;
    private final CloisonnementService cloisonnement;
    private final NotificationService notifications;
    private final JournalAudit audit;
    private final Clock horloge;

    public SignatureAgentService(JdbcClient jdbc, DossierService dossiers, CloisonnementService cloisonnement,
                                 NotificationService notifications, JournalAudit audit, Clock horloge) {
        this.jdbc = jdbc;
        this.dossiers = dossiers;
        this.cloisonnement = cloisonnement;
        this.notifications = notifications;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** {@code remplaceeLe} : vide pour la signature en cours. */
    public record Signature(Long id, byte[] image, String motif, Instant enregistreeLe, Instant remplaceeLe) {
    }

    /** Ce que voit celui qui remet pour comparer : la signature du dossier et la photo ; vides si la RH ne les a pas. */
    public record Modele(Long agentId, Long signatureId, String signature, Instant enregistreeLe, String photo) {
    }

    /** Résultat de la comparaison, à garder avec la remise ; tout est vide si l'agent n'a pas de signature au dossier. */
    public record Verdict(Long signatureId, ComparaisonSignature comparaison, String motif) {

        public boolean aVerifier() {
            return comparaison == ComparaisonSignature.A_VERIFIER;
        }
    }

    /** Toutes les signatures d'un agent, la plus récente d'abord, pour qui peut voir son dossier. */
    @Transactional(readOnly = true)
    public List<Signature> historique(Long agentId) {
        Agent a = dossiers.visible(agentId);
        return jdbc.sql(COLONNES + "WHERE agent_id = ? ORDER BY id DESC").param(a.getId()).query(SignatureAgentService::lire).list();
    }

    /**
     * Enregistre la signature tracée devant la RH. Tout gestionnaire RH enregistre la première ; la remplacer est une
     * modification du dossier, réservée au DRH et aux chefs de service RH, avec une raison.
     */
    @Transactional
    public void enregistrer(Long agentId, String image, String motif) {
        Agent a = dossiers.gerable(agentId);
        byte[] png = ImageSignature.lire(image, "L'agent doit signer dans le cadre.");
        boolean remplace = courante(a.getId()).isPresent();
        String raison = motif == null || motif.isBlank() ? null : motif.strip();
        if (remplace) {
            if (!cloisonnement.perimetre(PermissionsRh.DOSSIER_MODIFIER).couvre(a.getDirectionId())) {
                throw ErreurMetier.interdit("Seuls le DRH et les chefs de service RH remplacent une signature.");
            }
            if (raison == null) {
                throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Indiquez pourquoi la signature change.");
            }
        }
        if (raison != null && raison.length() > 300) {
            throw new ErreurMetier("TEXTE_TROP_LONG", "La raison dépasse 300 caractères.");
        }
        Timestamp maintenant = Timestamp.from(horloge.instant());
        jdbc.sql("UPDATE rh.signature_agent SET remplacee_le = ? WHERE agent_id = ? AND remplacee_le IS NULL")
                .params(maintenant, a.getId()).update();
        jdbc.sql("INSERT INTO rh.signature_agent (agent_id, image, motif, enregistree_le, enregistree_par) VALUES (?, ?, ?, ?, ?)")
                .params(a.getId(), png, remplace ? raison : null, maintenant, DossierService.connecte().id()).update();
        audit.enregistrer(EvenementAudit.de(Module.RH, remplace ? ActionAudit.MODIFICATION : ActionAudit.CREATION,
                        "Signature de l'agent " + a.getMatricule() + (remplace ? " remplacée : " + raison : " enregistrée"))
                .entite("agent", a.getId()).construire());
        // L'agent réagit si la signature n'est pas la sienne.
        if (a.getUtilisateurId() != null) {
            notifications.notifier(a.getUtilisateurId(), Module.RH, "SIGNATURE_ENREGISTREE", "Votre signature est enregistrée",
                    "Elle servira quand vous confirmerez une réception. Si ce n'est pas la vôtre, prévenez la RH.", "/rh/mon-dossier");
        }
    }

    // Pour les autres modules --------------------------------------------------------------------

    /** Signature en cours d'un agent ; l'appelant a vérifié que l'agent signe lui-même ou qu'on lui remet quelque chose. */
    @Transactional(readOnly = true)
    public Optional<Signature> courante(Long agentId) {
        return agentId == null ? Optional.empty() : jdbc.sql(COLONNES + "WHERE agent_id = ? AND remplacee_le IS NULL")
                .param(agentId).query(SignatureAgentService::lire).optional();
    }

    /** Signature précise, même remplacée depuis : celle d'une remise déjà signée. */
    @Transactional(readOnly = true)
    public Optional<Signature> parId(Long id) {
        return id == null ? Optional.empty() : jdbc.sql(COLONNES + "WHERE id = ?").param(id).query(SignatureAgentService::lire).optional();
    }

    /** Signature et photo montrées à celui qui remet ; l'appelant a vérifié son droit. La consultation est tracée. */
    @Transactional
    public Modele modele(Agent a, Module module) {
        Signature s = courante(a.getId()).orElse(null);
        String photo = jdbc.sql("SELECT contenu, type_mime FROM rh.agent_photo WHERE agent_id = ?").param(a.getId())
                .query((r, n) -> "data:" + r.getString("type_mime") + ";base64," + Base64.getEncoder().encodeToString(r.getBytes("contenu")))
                .optional().orElse(null);
        audit.tracerConsultation(module, "agent", a.getId(), "Signature de l'agent " + a.getMatricule() + " affichée pour une remise");
        return s == null ? new Modele(a.getId(), null, null, null, photo)
                : new Modele(a.getId(), s.id(), ImageSignature.enAdresse(s.image()), s.enregistreeLe(), photo);
    }

    /**
     * Contrôle l'avis de celui qui remet. {@code vueId} est la signature qu'il avait sous les yeux : si la RH l'a changée
     * entre-temps, il compare de nouveau.
     */
    @Transactional(readOnly = true)
    public Verdict verdict(Long agentId, Long vueId, ComparaisonSignature avis, String motif) {
        Long courante = courante(agentId).map(Signature::id).orElse(null);
        if (courante == null) {
            return new Verdict(null, null, null);
        }
        if (avis == null || !Objects.equals(courante, vueId)) {
            throw new ErreurMetier("COMPARAISON_OBLIGATOIRE", "Comparez la signature avec celle du dossier, puis donnez votre avis.");
        }
        if (avis == ComparaisonSignature.CONFORME) {
            return new Verdict(courante, avis, null);
        }
        if (motif == null || motif.isBlank()) {
            throw new ErreurMetier("MOTIF_OBLIGATOIRE", "Écrivez pourquoi vous remettez malgré le doute sur la signature.");
        }
        if (motif.strip().length() > 500) {
            throw new ErreurMetier("TEXTE_TROP_LONG", "La raison dépasse 500 caractères.");
        }
        return new Verdict(courante, avis, motif.strip());
    }

    private static Signature lire(ResultSet r, int ligne) throws SQLException {
        Timestamp fin = r.getTimestamp("remplacee_le");
        return new Signature(r.getLong("id"), r.getBytes("image"), r.getString("motif"), r.getTimestamp("enregistree_le").toInstant(),
                fin == null ? null : fin.toInstant());
    }
}
