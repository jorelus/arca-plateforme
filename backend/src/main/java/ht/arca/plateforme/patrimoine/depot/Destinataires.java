package ht.arca.plateforme.patrimoine.depot;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Comptes qui ont une permission pour toute l'ARCA (attribution sans direction), pour les alertes. */
@Repository
public class Destinataires {

    private final JdbcClient jdbc;

    public Destinataires(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Comptes actifs qui détiennent la permission sur toute l'ARCA à cette date. */
    public List<Long> pourTouteLArca(String permission, LocalDate jour) {
        return jdbc.sql("""
                SELECT DISTINCT ur.utilisateur_id
                FROM socle.utilisateur_role ur
                JOIN socle.role r ON r.id = ur.role_id AND r.actif
                JOIN socle.role_permission rp ON rp.role_id = r.id
                JOIN socle.permission p ON p.id = rp.permission_id AND p.code = :permission
                JOIN socle.utilisateur u ON u.id = ur.utilisateur_id AND u.statut = 'ACTIF'
                WHERE ur.direction_id IS NULL AND ur.retiree_le IS NULL
                  AND ur.date_debut <= :jour AND (ur.date_fin IS NULL OR ur.date_fin >= :jour)
                ORDER BY ur.utilisateur_id""")
                .param("permission", permission).param("jour", jour)
                .query(Long.class).list();
    }

    /** Tous les comptes qui ont la permission aujourd'hui, quelle que soit leur portée. */
    public List<Long> tous(String permission, LocalDate jour) {
        return jdbc.sql("""
                SELECT DISTINCT ur.utilisateur_id
                FROM socle.utilisateur_role ur
                JOIN socle.role r ON r.id = ur.role_id AND r.actif
                JOIN socle.role_permission rp ON rp.role_id = r.id
                JOIN socle.permission p ON p.id = rp.permission_id AND p.code = :permission
                JOIN socle.utilisateur u ON u.id = ur.utilisateur_id AND u.statut = 'ACTIF'
                WHERE ur.retiree_le IS NULL
                  AND ur.date_debut <= :jour AND (ur.date_fin IS NULL OR ur.date_fin >= :jour)
                ORDER BY ur.utilisateur_id""")
                .param("permission", permission).param("jour", jour)
                .query(Long.class).list();
    }

    /** Note l'alerte ; faux si elle avait déjà été envoyée pour cette échéance. */
    public boolean noterAlerte(String nature, Long objetId, LocalDate echeance) {
        return jdbc.sql("""
                INSERT INTO patrimoine.alerte_echeance (nature, objet_id, echeance) VALUES (?, ?, ?)
                ON CONFLICT DO NOTHING""")
                .params(nature, objetId, echeance).update() == 1;
    }
}
