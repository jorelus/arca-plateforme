package ht.arca.plateforme.agrement.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Envoie la liste des noms au site web par {@code PUT {url}} en JSON. Le jeton partagé sert deux fois :
 * en-tête {@code Authorization: Bearer}, et signature HMAC-SHA256 du corps dans {@code X-Arca-Signature},
 * pour que le site vérifie que la liste vient bien de l'ARCA et n'a pas été modifiée en chemin.
 */
public class SiteWebClient implements DestinationSite {

    private final String url;
    private final String jeton;
    private final RestClient client;

    public SiteWebClient(String url, String jeton) {
        this.url = url;
        this.jeton = jeton == null ? "" : jeton;
        SimpleClientHttpRequestFactory delais = new SimpleClientHttpRequestFactory();
        delais.setConnectTimeout(Duration.ofSeconds(10));
        delais.setReadTimeout(Duration.ofSeconds(60));
        this.client = RestClient.builder().requestFactory(delais).build();
    }

    @Override
    public String description() {
        return url;
    }

    @Override
    public boolean configuree() {
        return true;
    }

    /** Envoie la liste au site web. Avec un jeton, l'envoi est aussi signé pour que le site puisse le vérifier. */
    @Override
    public void envoyer(byte[] contenu, String empreinteSha256) {
        RestClient.RequestBodySpec requete = client.put().uri(url).contentType(MediaType.APPLICATION_JSON)
                .header("X-Arca-Empreinte", empreinteSha256);
        if (!jeton.isBlank()) {
            requete = requete.header("Authorization", "Bearer " + jeton)
                    .header("X-Arca-Signature", "sha256=" + signature(contenu, jeton));
        }
        requete.body(contenu).retrieve().toBodilessEntity();
    }

    /** Signature HMAC-SHA256 du contenu. */
    static String signature(byte[] contenu, String jeton) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(jeton.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(contenu));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
