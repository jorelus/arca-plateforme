package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.web.CorrelationFiltre;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

/**
 * Écrit le journal d'audit (annexe A.7). L'écriture se fait dans la transaction de l'action
 * (ENF-05) : si l'action est annulée, la ligne d'audit l'est aussi, et inversement.
 * La table refuse toute modification ou suppression (RG-07).
 */
@Service
public class JournalAudit {

    private static final String SYSTEME = "systeme";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public JournalAudit(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * Ajoute une ligne au journal. Sans auteur indiqué, c'est l'agent connecté ; en aperçu, c'est l'administrateur.
     */
    @Transactional
    public void enregistrer(EvenementAudit e) {
        Long utilisateurId = e.utilisateurId();
        String identifiant = e.identifiantSaisi();
        if (utilisateurId == null && identifiant == null) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u && u.enApercu()) {
                // En aperçu, l'auteur est l'administrateur qui regarde, jamais l'agent.
                utilisateurId = u.apercu().administrateurId();
                identifiant = u.apercu().administrateurIdentifiant();
                e = e.avecResume(e.resume() + " [aperçu comme « " + u.identifiant() + " »]");
            } else if (auth != null && auth.getPrincipal() instanceof UtilisateurConnecte u) {
                utilisateurId = u.id();
                identifiant = u.identifiant();
            } else {
                identifiant = SYSTEME;
            }
        }

        HttpServletRequest requete = requeteCourante();
        String ip = requete == null ? null : requete.getRemoteAddr();
        String navigateur = requete == null ? null : tronquer(requete.getHeader("User-Agent"), 255);
        UUID correlation = requete == null ? null : (UUID) requete.getAttribute(CorrelationFiltre.ATTRIBUT);

        jdbc.sql("""
                INSERT INTO socle.journal_audit
                  (utilisateur_id, identifiant_saisi, adresse_ip, agent_navigateur, module, action,
                   entite_type, entite_id, resume, valeurs_avant, valeurs_apres, resultat, id_correlation)
                VALUES (?, ?, ?::inet, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?)
                """)
                .params(utilisateurId, tronquer(identifiant, 50), ip, navigateur,
                        e.module().name(), e.action().name(), e.entiteType(), e.entiteId(),
                        tronquer(e.resume(), 500), versJson(e.valeursAvant()), versJson(e.valeursApres()),
                        e.succes() ? "SUCCES" : "ECHEC", correlation)
                .update();
    }

    /**
     * Trace la consultation d'une donnée sensible (SOC-11, D-16) : dossiers RH et registre des
     * certificats en V1. À appeler par le module, à chaque ouverture de la fiche.
     */
    @Transactional
    public void tracerConsultation(ht.arca.plateforme.socle.domaine.Module module, String entiteType, Object entiteId,
                                   String resume) {
        enregistrer(EvenementAudit.de(module, ht.arca.plateforme.socle.domaine.ActionAudit.CONSULTATION_SENSIBLE, resume)
                .entite(entiteType, entiteId)
                .construire());
    }

    private String versJson(Map<String, Object> valeurs) {
        return valeurs == null ? null : json.writeValueAsString(valeurs);
    }

    private static HttpServletRequest requeteCourante() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a
                ? a.getRequest() : null;
    }

    private static String tronquer(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
