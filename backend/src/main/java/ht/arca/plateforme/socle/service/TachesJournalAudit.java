package ht.arca.plateforme.socle.service;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Crée à l'avance les partitions mensuelles du journal d'audit (mois courant + 3 mois).
 * La conservation de 10 ans (D-15) se fera en détachant les partitions de plus de 10 ans,
 * par une procédure d'exploitation, jamais par suppression de lignes.
 */
@Component
public class TachesJournalAudit {

    private final JdbcClient jdbc;

    public TachesJournalAudit(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Crée à l'avance les partitions mensuelles du journal d'audit : le mois courant et les trois suivants. */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 2 1 * *", zone = "America/Port-au-Prince")
    public void preparerPartitions() {
        jdbc.sql("""
                SELECT socle.creer_partition_audit((date_trunc('month', now()) + make_interval(months => m))::date)
                FROM generate_series(0, 3) AS m
                """).query().listOfRows();
    }
}
