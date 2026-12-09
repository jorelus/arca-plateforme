package ht.arca.plateforme.agrement.service;

import java.util.ArrayList;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * Lit {@code GET {url}/api/compagnies} sur la réplique locale de SYSADEC, avec un compte en
 * lecture seule (section 8.4). La réponse peut être une liste, ou une page
 * ({@code content}, {@code elements} ou {@code data}). Les noms de champs usuels sont acceptés :
 * le jour où le contrat de l'API sera figé, seule {@link #lireCompagnie(JsonNode)} changera.
 */
public class SysadecClient implements SourceCompagnies {

    private final String url;
    private final RestClient client;

    public SysadecClient(String url, String utilisateur, String motDePasse, RestClient.Builder builder) {
        this.url = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        org.springframework.http.client.SimpleClientHttpRequestFactory delais =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        delais.setConnectTimeout(java.time.Duration.ofSeconds(10));
        delais.setReadTimeout(java.time.Duration.ofSeconds(120));
        RestClient.Builder b = builder.baseUrl(this.url).requestFactory(delais)
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE);
        if (utilisateur != null && !utilisateur.isBlank()) {
            b = b.defaultHeaders(h -> h.setBasicAuth(utilisateur, motDePasse == null ? "" : motDePasse));
        }
        this.client = b.build();
    }

    @Override
    public String description() {
        return url + "/api/compagnies";
    }

    @Override
    public List<CompagnieSysadec> lire() {
        JsonNode racine = client.get().uri("/api/compagnies").retrieve().body(JsonNode.class);
        if (racine == null) {
            throw new IllegalStateException("Réponse vide de SYSADEC.");
        }
        JsonNode liste = racine.isArray() ? racine : premier(racine, "content", "elements", "data", "compagnies");
        if (liste == null || !liste.isArray()) {
            throw new IllegalStateException("Réponse de SYSADEC illisible : une liste de compagnies était attendue.");
        }
        List<CompagnieSysadec> compagnies = new ArrayList<>();
        for (JsonNode n : liste) {
            compagnies.add(lireCompagnie(n));
        }
        return compagnies;
    }

    static CompagnieSysadec lireCompagnie(JsonNode n) {
        String id = texte(n, "id", "identifiant", "code", "uuid");
        String nom = texte(n, "raisonSociale", "raison_sociale", "denomination", "nom", "name");
        if (id == null || nom == null) {
            throw new IllegalStateException("Compagnie SYSADEC sans identifiant ou sans nom : " + n);
        }
        String statut = texte(n, "statut", "status", "etat");
        JsonNode actif = premier(n, "active", "actif", "enActivite");
        boolean active = actif != null && actif.isBoolean() ? actif.asBoolean()
                : statut == null || statut.toUpperCase().matches("ACTI.*|AGREE.*|EN_ACTIVITE|VALIDE");
        return new CompagnieSysadec(id, nom, texte(n, "sigle", "acronyme"),
                texte(n, "type", "typeCompagnie", "categorie", "category"),
                texte(n, "nif", "identifiantLegal", "identifiant_legal", "numeroImmatriculation"),
                texte(n, "adresse", "address", "siege"), texte(n, "telephone", "phone", "tel"),
                texte(n, "courriel", "email", "mail"), active);
    }

    private static JsonNode premier(JsonNode n, String... noms) {
        for (String nom : noms) {
            JsonNode v = n.get(nom);
            if (v != null && !v.isNull()) {
                return v;
            }
        }
        return null;
    }

    private static String texte(JsonNode n, String... noms) {
        JsonNode v = premier(n, noms);
        if (v == null) {
            return null;
        }
        if (v.isObject()) {
            JsonNode code = premier(v, "code", "libelle", "nom");
            return code == null ? null : code.asString();
        }
        String s = v.asString().trim();
        return s.isEmpty() ? null : s;
    }
}
