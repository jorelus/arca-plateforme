package ht.arca.plateforme.socle.depot;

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
}
