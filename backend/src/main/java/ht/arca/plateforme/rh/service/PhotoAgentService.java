package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.socle.service.PhotoService;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Photo du dossier du personnel (demande d'Orelus, 10 déc.) : aussi pour les agents sans compte. Vue par
 * l'agent lui-même et les gestionnaires RH de son entité ; posée ou retirée par un gestionnaire RH.
 */
@Service
public class PhotoAgentService {

    private final JdbcClient jdbc;
    private final DossierService dossiers;
    private final JournalAudit audit;

    private final PhotoService photosComptes;

    public PhotoAgentService(JdbcClient jdbc, DossierService dossiers, JournalAudit audit, PhotoService photosComptes) {
        this.photosComptes = photosComptes;
        this.jdbc = jdbc;
        this.dossiers = dossiers;
        this.audit = audit;
    }

    public record Photo(byte[] contenu, String typeMime) {
    }

    /** La photo d'un agent, pour qui peut voir son dossier. */
    @Transactional(readOnly = true)
    public Optional<Photo> lire(Long agentId) {
        Agent a = dossiers.visible(agentId);
        return jdbc.sql("SELECT contenu, type_mime FROM rh.agent_photo WHERE agent_id = :id")
                .param("id", a.getId())
                .query((rs, n) -> new Photo(rs.getBytes("contenu"), rs.getString("type_mime")))
                .optional();
    }

    /** Version (horodatage) de la photo, pour que l'adresse de l'image change avec elle ; null sans photo. */
    @Transactional(readOnly = true)
    public Long version(Long agentId) {
        return jdbc.sql("SELECT extract(epoch FROM modifiee_le)::bigint FROM rh.agent_photo WHERE agent_id = :id")
                .param("id", agentId).query(Long.class).optional().orElse(null);
    }

    /** Contrôle la photo (taille, vrai format de l'image) puis la crée ou la remplace. */
    @Transactional
    public void poser(Long agentId, byte[] contenu) {
        Agent a = dossiers.gerable(agentId);
        if (contenu == null || contenu.length == 0) {
            throw new ErreurMetier("PHOTO_VIDE", "Choisissez une photo.");
        }
        if (contenu.length > PhotoService.TAILLE_MAX) {
            throw new ErreurMetier("PHOTO_TROP_GRANDE", "La photo dépasse 1 Mo.");
        }
        String type = PhotoService.typeMime(contenu);
        if (type == null) {
            throw new ErreurMetier("PHOTO_FORMAT", "La photo doit être une image JPEG, PNG ou WebP.");
        }
        jdbc.sql("""
                        INSERT INTO rh.agent_photo (agent_id, contenu, type_mime, modifiee_le, modifiee_par)
                        VALUES (:id, :contenu, :type, clock_timestamp(), :auteur)
                        ON CONFLICT (agent_id) DO UPDATE
                        SET contenu = EXCLUDED.contenu, type_mime = EXCLUDED.type_mime,
                            modifiee_le = EXCLUDED.modifiee_le, modifiee_par = EXCLUDED.modifiee_par""")
                .param("id", a.getId()).param("contenu", contenu).param("type", type)
                .param("auteur", DossierService.connecte().id())
                .update();
        audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                        "Photo du dossier de l'agent " + a.getMatricule() + " mise à jour")
                .entite("agent", a.getId())
                .construire());
        recopierVersCompte(a);
    }

    /** Le compte relié au dossier montre la même photo (saisie unique, Orelus 14 déc.). */
    @Transactional
    public void recopierVersCompte(Long agentId) {
        dossiers.agentRelie(agentId).ifPresent(this::recopierVersCompte);
    }

    /** Recopie la photo du dossier sur le compte relié, pour que les deux restent identiques. */
    private void recopierVersCompte(Agent a) {
        if (a.getUtilisateurId() == null) {
            return;
        }
        byte[] contenu = jdbc.sql("SELECT contenu FROM rh.agent_photo WHERE agent_id = :id")
                .param("id", a.getId()).query(byte[].class).optional().orElse(null);
        photosComptes.recopier(a.getUtilisateurId(), contenu);
    }

    /** Retire la photo du dossier et celle du compte relié. */
    @Transactional
    public void retirer(Long agentId) {
        Agent a = dossiers.gerable(agentId);
        int n = jdbc.sql("DELETE FROM rh.agent_photo WHERE agent_id = :id").param("id", a.getId()).update();
        if (n > 0) {
            audit.enregistrer(EvenementAudit.de(Module.RH, ActionAudit.MODIFICATION,
                            "Photo du dossier de l'agent " + a.getMatricule() + " retirée")
                    .entite("agent", a.getId())
                    .construire());
            recopierVersCompte(a);
        }
    }
}
