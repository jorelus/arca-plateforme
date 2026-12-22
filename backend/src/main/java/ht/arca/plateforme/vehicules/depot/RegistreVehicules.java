package ht.arca.plateforme.vehicules.depot;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Compteur des bons de carburant et mémoire des alertes déjà envoyées. */
@Repository
public class RegistreVehicules {

    private final JdbcClient jdbc;

    public RegistreVehicules(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Réserve le numéro de bon suivant ; verrouille le compteur jusqu'à la fin de la transaction. */
    public int numeroDeBon(int annee) {
        return jdbc.sql("""
                INSERT INTO vehicules.compteur_bon (annee, dernier) VALUES (?, 1)
                ON CONFLICT (annee) DO UPDATE SET dernier = vehicules.compteur_bon.dernier + 1
                RETURNING dernier""")
                .params(annee).query(Integer.class).single();
    }

    /** Note l'alerte ; faux si elle avait déjà été envoyée pour cette échéance. */
    public boolean noterAlerte(String nature, Long objetId, String repere) {
        return jdbc.sql("INSERT INTO vehicules.alerte (nature, objet_id, repere) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                .params(nature, objetId, repere).update() == 1;
    }
}
