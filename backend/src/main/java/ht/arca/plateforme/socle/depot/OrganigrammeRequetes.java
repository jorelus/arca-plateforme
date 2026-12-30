package ht.arca.plateforme.socle.depot;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Requêtes récursives sur l'arbre de l'organigramme. */
@Repository
public class OrganigrammeRequetes {

    private final JdbcClient jdbc;

    public OrganigrammeRequetes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Les directions données et toutes leurs descendantes, actives ou retirées. */
    public Set<Long> avecDescendantes(Collection<Long> racines) {
        if (racines.isEmpty()) {
            return Set.of();
        }
        List<Long> ids = jdbc.sql("""
                WITH RECURSIVE arbre(id) AS (
                    SELECT id FROM socle.direction WHERE id IN (:racines)
                    UNION
                    SELECT d.id FROM socle.direction d JOIN arbre a ON d.parent_id = a.id
                )
                SELECT id FROM arbre""")
                .param("racines", racines)
                .query(Long.class).list();
        return new HashSet<>(ids);
    }

    /**
     * Comptes actifs qui ont, ce jour, la permission donnée par un rôle dont la portée couvre la
     * direction (la direction elle-même ou une ascendante, si l'attribution inclut les
     * sous-directions). Les rôles valables pour toute l'ARCA sont exclus : ils servent à la
     * consultation, pas aux circuits de validation ni aux alertes.
     */
    public List<Long> titulaires(String permission, Long directionId, LocalDate jour) {
        return jdbc.sql("""
                WITH RECURSIVE ascendantes(id, profondeur) AS (
                    SELECT id, 0 FROM socle.direction WHERE id = :direction
                    UNION ALL
                    SELECT d.parent_id, a.profondeur + 1
                    FROM socle.direction d JOIN ascendantes a ON d.id = a.id
                    WHERE d.parent_id IS NOT NULL
                )
                SELECT DISTINCT ur.utilisateur_id
                FROM socle.utilisateur_role ur
                JOIN socle.role r ON r.id = ur.role_id AND r.actif
                JOIN socle.role_permission rp ON rp.role_id = r.id
                JOIN socle.permission p ON p.id = rp.permission_id AND p.code = :permission
                    AND socle.role_exerce(r.code, p.id, ur.utilisateur_id, :jour)
                JOIN socle.utilisateur u ON u.id = ur.utilisateur_id AND u.statut = 'ACTIF'
                JOIN ascendantes a ON a.id = ur.direction_id AND (a.profondeur = 0 OR ur.inclut_sous_directions)
                WHERE ur.retiree_le IS NULL
                  AND ur.date_debut <= :jour
                  AND (ur.date_fin IS NULL OR ur.date_fin >= :jour)
                ORDER BY ur.utilisateur_id""")
                .param("direction", directionId)
                .param("permission", permission)
                .param("jour", jour)
                .query(Long.class).list();
    }
}
