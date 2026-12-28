package ht.arca.plateforme.socle.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Photo d'un agent (D-56) : posée par l'agent lui-même ou par un administrateur qui gère son compte,
 * visible de tous les agents connectés (page « Organigramme de l'ARCA »). JPEG, PNG ou WebP, 1 Mo au
 * plus ; le type est vérifié sur le contenu, pas sur l'extension.
 */
@Service
public class PhotoService {

    public static final int TAILLE_MAX = 1024 * 1024;

    private final JdbcClient jdbc;
    private final UtilisateurDepot utilisateurs;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;

    public PhotoService(JdbcClient jdbc, UtilisateurDepot utilisateurs, CloisonnementService cloisonnement,
                        JournalAudit audit) {
        this.jdbc = jdbc;
        this.utilisateurs = utilisateurs;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
    }

    public record Photo(byte[] contenu, String typeMime, long version) {
    }

    /** La photo d'un compte ; sa version (date de modification) sert à renouveler le cache du navigateur. */
    @Transactional(readOnly = true)
    public Optional<Photo> lire(Long utilisateurId) {
        return jdbc.sql("""
                        SELECT contenu, type_mime, extract(epoch FROM modifiee_le)::bigint AS version
                        FROM socle.utilisateur_photo WHERE utilisateur_id = :id""")
                .param("id", utilisateurId)
                .query((rs, n) -> new Photo(rs.getBytes("contenu"), rs.getString("type_mime"), rs.getLong("version")))
                .optional();
    }

    /** Version (horodatage) de la photo de chacun des agents donnés qui en ont une. */
    @Transactional(readOnly = true)
    public java.util.Map<Long, Long> versions(java.util.Collection<Long> ids) {
        if (ids.isEmpty()) {
            return java.util.Map.of();
        }
        java.util.Map<Long, Long> v = new java.util.HashMap<>();
        jdbc.sql("""
                        SELECT utilisateur_id, extract(epoch FROM modifiee_le)::bigint AS version
                        FROM socle.utilisateur_photo WHERE utilisateur_id IN (:ids)""")
                .param("ids", ids)
                .query(rs -> { v.put(rs.getLong("utilisateur_id"), rs.getLong("version")); });
        return v;
    }

    /** L'agent connecté pose ou remplace sa propre photo. */
    @Transactional
    public void poserLaMienne(byte[] contenu) {
        enregistrer(charger(moi().id()), contenu);
    }

    @Transactional
    public void retirerLaMienne() {
        retirer(charger(moi().id()));
    }

    /** Un administrateur pose la photo d'un agent de son périmètre. */
    @Transactional
    public void poser(Long utilisateurId, byte[] contenu) {
        enregistrer(chargerGere(utilisateurId), contenu);
    }

    @Transactional
    public void retirer(Long utilisateurId) {
        retirer(chargerGere(utilisateurId));
    }

    /**
     * Photo recopiée depuis la fiche tenue par un module (dossier du personnel), après les contrôles de ce module :
     * c'est la même photo partout (saisie unique, Orelus 14 déc.). {@code contenu} null retire la photo.
     */
    @Transactional
    public void recopier(Long utilisateurId, byte[] contenu) {
        Utilisateur u = charger(utilisateurId);
        if (contenu == null) {
            retirer(u);
        } else {
            enregistrer(u, contenu);
        }
    }

    /** Contrôle la photo (taille, vrai format de l'image) puis la crée ou la remplace. */
    private void enregistrer(Utilisateur u, byte[] contenu) {
        if (contenu == null || contenu.length == 0) {
            throw new ErreurMetier("PHOTO_VIDE", "Choisissez une photo.");
        }
        if (contenu.length > TAILLE_MAX) {
            throw new ErreurMetier("PHOTO_TROP_GRANDE", "La photo dépasse 1 Mo.");
        }
        String type = typeMime(contenu);
        if (type == null) {
            throw new ErreurMetier("PHOTO_FORMAT", "La photo doit être une image JPEG, PNG ou WebP.");
        }
        UtilisateurConnecte auteur = moi();
        jdbc.sql("""
                        INSERT INTO socle.utilisateur_photo (utilisateur_id, contenu, type_mime, modifiee_le, modifiee_par)
                        VALUES (:id, :contenu, :type, clock_timestamp(), :auteur)
                        ON CONFLICT (utilisateur_id) DO UPDATE
                        SET contenu = EXCLUDED.contenu, type_mime = EXCLUDED.type_mime,
                            modifiee_le = EXCLUDED.modifiee_le, modifiee_par = EXCLUDED.modifiee_par""")
                .param("id", u.getId()).param("contenu", contenu).param("type", type).param("auteur", auteur.id())
                .update();
        audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                        "Photo de « " + u.getIdentifiant() + " » mise à jour")
                .entite("utilisateur", u.getId())
                .construire());
    }

    /** Retire la photo ; rien n'est tracé s'il n'y en avait pas. */
    private void retirer(Utilisateur u) {
        int n = jdbc.sql("DELETE FROM socle.utilisateur_photo WHERE utilisateur_id = :id").param("id", u.getId()).update();
        if (n > 0) {
            audit.enregistrer(EvenementAudit.de(Module.SOCLE, ActionAudit.MODIFICATION,
                            "Photo de « " + u.getIdentifiant() + " » retirée")
                    .entite("utilisateur", u.getId())
                    .construire());
        }
    }

    private Utilisateur chargerGere(Long utilisateurId) {
        Utilisateur u = charger(utilisateurId);
        cloisonnement.exigerAcces(Permissions.UTILISATEUR_GERER, u.getDirection() == null ? null : u.getDirection().getId());
        return u;
    }

    private Utilisateur charger(Long id) {
        return utilisateurs.findById(id).orElseThrow(() -> ErreurMetier.introuvable("Compte introuvable."));
    }

    /** L'agent connecté, ou une erreur 401. */
    private static UtilisateurConnecte moi() {
        UtilisateurConnecte u = CloisonnementService.utilisateurCourant();
        if (u == null) {
            throw new ErreurMetier("NON_CONNECTE", "Connexion requise.", HttpStatus.UNAUTHORIZED);
        }
        return u;
    }

    /** Type reconnu d'après les premiers octets ; null si ce n'est ni du JPEG, ni du PNG, ni du WebP. */
    public static String typeMime(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }
}
