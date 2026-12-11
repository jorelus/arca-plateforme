package ht.arca.plateforme.agrement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Contrat de l'API SYSADEC (vérifié dans son code le 10 déc. 2026), joué par un faux serveur. */
class SysadecClientTest {

    private HttpServer serveur;
    private final Map<String, String> autorisations = new ConcurrentHashMap<>();

    private String demarrer(String reponseConnexion) throws Exception {
        serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        repondre("/auth/login", reponseConnexion);
        repondre("/api/compagnies", """
                [{"idCompagnie": 3, "codeCompagnie": "CA-003", "raisonSociale": "Alliance Assurances S.A.", "sigle": "AA",
                  "categorie": "NON_VIE", "statutAgrement": "VALIDE", "statut": "ACTIF", "adresse": "Port-au-Prince",
                  "telephone": "2222-0000", "email": "info@alliance.ht"},
                 {"idCompagnie": 4, "raisonSociale": "Ancienne Compagnie", "statutAgrement": "RETIRE", "statut": "ACTIF"}]""");
        repondre("/api/intermediaires", """
                [{"id": 3, "type": "COURTIER", "numeroLicence": "L-9", "nomComplet": "Cabinet Pierre", "nif": "001-002",
                  "adresseRue": "Rue Capois", "statut": "EN_ATTENTE_RENOUVELLEMENT", "compagnies": []},
                 {"id": 5, "type": "AGENT_GENERAL", "nomComplet": "Agence Nord", "statut": "RETIRE"}]""");
        serveur.start();
        return "http://127.0.0.1:" + serveur.getAddress().getPort() + "/";
    }

    private void repondre(String chemin, String corps) {
        serveur.createContext(chemin, e -> {
            autorisations.put(chemin, String.valueOf(e.getRequestHeaders().getFirst("Authorization")));
            byte[] b = corps.getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().add("Content-Type", "application/json");
            e.sendResponseHeaders(200, b.length);
            e.getResponseBody().write(b);
            e.close();
        });
    }

    @AfterEach
    void arreter() {
        if (serveur != null) serveur.stop(0);
    }

    @Test
    void litLesCompagniesEtLesIntermediairesAvecLeJeton() throws Exception {
        String url = demarrer("""
                {"token": "jwt-123", "type": "Bearer", "verificationRequise": false}""");
        List<CompagnieSysadec> lues = new SysadecClient(url, "service@arca.ht", "secret").lire();

        assertThat(autorisations.get("/api/compagnies")).isEqualTo("Bearer jwt-123");
        assertThat(autorisations.get("/api/intermediaires")).isEqualTo("Bearer jwt-123");
        assertThat(lues).extracting(CompagnieSysadec::id).containsExactly("C-3", "C-4", "I-3", "I-5");
        CompagnieSysadec alliance = lues.get(0);
        assertThat(alliance.raisonSociale()).isEqualTo("Alliance Assurances S.A.");
        assertThat(alliance.type()).isEqualTo("ASSUREUR");
        assertThat(alliance.courriel()).isEqualTo("info@alliance.ht");
        assertThat(alliance.active()).isTrue();
        assertThat(lues.get(1).active()).as("agrément retiré").isFalse();
        CompagnieSysadec courtier = lues.get(2);
        assertThat(courtier.type()).isEqualTo("COURTIER");
        assertThat(courtier.identifiantLegal()).isEqualTo("001-002");
        assertThat(courtier.adresse()).isEqualTo("Rue Capois");
        assertThat(courtier.active()).as("licence à renouveler : toujours active").isTrue();
        assertThat(lues.get(3).type()).isEqualTo("AGENT_GENERAL");
        assertThat(lues.get(3).active()).isFalse();
    }

    @Test
    void unCompteSoumisAuCodeParCourrielEstRefuse() throws Exception {
        String url = demarrer("""
                {"verificationRequise": true, "defi": "abc", "courrielMasque": "s***@arca.ht"}""");
        assertThatThrownBy(() -> new SysadecClient(url, "service@arca.ht", "secret").lire())
                .hasMessageContaining("code par courriel");
    }
}
