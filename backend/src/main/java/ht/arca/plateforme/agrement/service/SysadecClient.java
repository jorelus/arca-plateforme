package ht.arca.plateforme.agrement.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * Lit les compagnies et les intermédiaires sur la réplique locale de SYSADEC (section 8.4), en lecture
 * seule. Contrat vérifié dans le code de SYSADEC le 10 déc. 2026 :
 * <ul>
 *   <li>{@code POST /auth/login} {@code {email, password}} renvoie {@code {token}} (JWT, en-tête
 *       {@code Authorization: Bearer}). Si le compte exige un code par courriel
 *       ({@code verificationRequise}), la lecture échoue : le compte de service ne doit pas y être soumis ;</li>
 *   <li>{@code GET /api/compagnies} : liste des compagnies d'assurance ({@code idCompagnie},
 *       {@code raisonSociale}, {@code sigle}, {@code adresse}, {@code telephone}, {@code email}, {@code statut},
 *       {@code statutAgrement} VALIDE / SUSPENDU / RETIRE) ;</li>
 *   <li>{@code GET /api/intermediaires} : courtiers et agents généraux ({@code id}, {@code type},
 *       {@code nomComplet}, {@code nif}, {@code adresseRue}, {@code telephone}, {@code email}, {@code statut}
 *       de la licence ACTIF / SUSPENDU / EN_ATTENTE_RENOUVELLEMENT / RETIRE).</li>
 * </ul>
 * Les identifiants des deux listes se recouvrent : ils sont préfixés ({@code C-12}, {@code I-12}).
 */
public class SysadecClient implements SourceCompagnies {

    private final String url;
    private final String utilisateur;
    private final String motDePasse;
    private final RestClient client;

    public SysadecClient(String url, String utilisateur, String motDePasse) {
        this.url = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        this.utilisateur = utilisateur;
        this.motDePasse = motDePasse == null ? "" : motDePasse;
        SimpleClientHttpRequestFactory delais = new SimpleClientHttpRequestFactory();
        delais.setConnectTimeout(Duration.ofSeconds(10));
        delais.setReadTimeout(Duration.ofSeconds(120));
        this.client = RestClient.builder().baseUrl(this.url).requestFactory(delais)
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE).build();
    }

    @Override
    public String description() {
        return url + "/api/compagnies et /api/intermediaires";
    }

    /** Lit les compagnies puis les intermédiaires dans SYSADEC. */
    @Override
    public List<CompagnieSysadec> lire() {
        String jeton = jeton();
        List<CompagnieSysadec> resultat = new ArrayList<>();
        for (JsonNode n : liste(jeton, "/api/compagnies")) {
            resultat.add(lireCompagnie(n));
        }
        for (JsonNode n : liste(jeton, "/api/intermediaires")) {
            resultat.add(lireIntermediaire(n));
        }
        return resultat;
    }

    /** Se connecte à SYSADEC avec le compte de service et renvoie le jeton. */
    private String jeton() {
        if (utilisateur == null || utilisateur.isBlank()) {
            throw new IllegalStateException("Compte de service SYSADEC non réglé (ARCA_SYSADEC_UTILISATEUR).");
        }
        JsonNode r = client.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", utilisateur, "password", motDePasse)).retrieve().body(JsonNode.class);
        if (r != null && r.path("verificationRequise").asBoolean(false)) {
            throw new IllegalStateException("SYSADEC demande un code par courriel pour ce compte : le compte de service "
                    + "doit en être dispensé (adresse non confirmée par lien).");
        }
        String jeton = r == null ? null : texte(r, "token");
        if (jeton == null) {
            throw new IllegalStateException("SYSADEC n'a pas renvoyé de jeton de connexion.");
        }
        return jeton;
    }

    /** Lit une liste à l'adresse donnée. */
    private List<JsonNode> liste(String jeton, String chemin) {
        JsonNode racine = client.get().uri(chemin).header("Authorization", "Bearer " + jeton)
                .retrieve().body(JsonNode.class);
        if (racine == null || !racine.isArray()) {
            throw new IllegalStateException("Réponse de SYSADEC illisible sur " + chemin + " : une liste était attendue.");
        }
        List<JsonNode> l = new ArrayList<>();
        racine.forEach(l::add);
        return l;
    }

    /** Une compagnie d'assurance ({@code CompagnieResponse} de SYSADEC). */
    static CompagnieSysadec lireCompagnie(JsonNode n) {
        String id = texte(n, "idCompagnie");
        String nom = texte(n, "raisonSociale");
        if (id == null || nom == null) {
            throw new IllegalStateException("Compagnie SYSADEC sans identifiant ou sans raison sociale : " + id);
        }
        String statut = texte(n, "statut");
        boolean active = !"RETIRE".equalsIgnoreCase(texte(n, "statutAgrement"))
                && (statut == null || "ACTIF".equalsIgnoreCase(statut));
        return new CompagnieSysadec("C-" + id, nom, texte(n, "sigle"), "ASSUREUR", null, texte(n, "adresse"),
                texte(n, "telephone"), texte(n, "email"), active);
    }

    /** Un courtier ou un agent général ({@code IntermediaireResponse} de SYSADEC). */
    static CompagnieSysadec lireIntermediaire(JsonNode n) {
        String id = texte(n, "id");
        String nom = texte(n, "nomComplet");
        if (id == null || nom == null) {
            throw new IllegalStateException("Intermédiaire SYSADEC sans identifiant ou sans nom : " + id);
        }
        return new CompagnieSysadec("I-" + id, nom, null, texte(n, "type"), texte(n, "nif"), texte(n, "adresseRue"),
                texte(n, "telephone"), texte(n, "email"), !"RETIRE".equalsIgnoreCase(texte(n, "statut")));
    }

    /** Valeur texte d'un champ, ou {@code null} s'il est absent ou vide. */
    private static String texte(JsonNode n, String nom) {
        JsonNode v = n.get(nom);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = v.asString().trim();
        return s.isEmpty() ? null : s;
    }
}
