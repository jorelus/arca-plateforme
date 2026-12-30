package ht.arca.plateforme.rh.depot;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Titulaires d'une permission sur une entité, rôles « toute l'ARCA » compris (le DGA, la DRH, la DG),
 * contrairement à {@code DroitsService.titulaires} qui ne retient que les rôles limités à une direction.
 */
@Repository
public class TitulairesRequetes {

    private final JdbcClient jdbc;

    public TitulairesRequetes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Comptes actifs qui détiennent la permission sur l'entité, directement ou par une entité au-dessus. */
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
                WHERE ur.retiree_le IS NULL
                  AND ur.date_debut <= :jour
                  AND (ur.date_fin IS NULL OR ur.date_fin >= :jour)
                  AND (ur.direction_id IS NULL
                       OR EXISTS (SELECT 1 FROM ascendantes a
                                  WHERE a.id = ur.direction_id AND (a.profondeur = 0 OR ur.inclut_sous_directions)))
                ORDER BY ur.utilisateur_id""")
                .param("direction", directionId)
                .param("permission", permission)
                .param("jour", jour)
                .query(Long.class).list();
    }

    /** Vrai si au moins un compte actif détient la permission ce jour-là, quelle que soit sa portée. */
    public boolean existe(String permission, LocalDate jour) {
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1
                    FROM socle.utilisateur_role ur
                    JOIN socle.role r ON r.id = ur.role_id AND r.actif
                    JOIN socle.role_permission rp ON rp.role_id = r.id
                    JOIN socle.permission p ON p.id = rp.permission_id AND p.code = :permission
                        AND socle.role_exerce(r.code, p.id, ur.utilisateur_id, :jour)
                    JOIN socle.utilisateur u ON u.id = ur.utilisateur_id AND u.statut = 'ACTIF'
                    WHERE ur.retiree_le IS NULL
                      AND ur.date_debut <= :jour
                      AND (ur.date_fin IS NULL OR ur.date_fin >= :jour))""")
                .param("permission", permission)
                .param("jour", jour)
                .query(Boolean.class).single();
    }
}
