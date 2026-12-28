package ht.arca.plateforme.agrement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Site web branché si son adresse est réglée ; sinon la liste est seulement préparée. */
@Configuration
class DestinationSiteConfig {

    /** Choisit la destination selon la configuration : le site web, ou aucune si son adresse n'est pas réglée. */
    @Bean
    DestinationSite destinationSite(@Value("${arca.agrement.site.url:}") String url,
                                    @Value("${arca.agrement.site.jeton:}") String jeton) {
        if (url == null || url.isBlank()) {
            return new DestinationSite() {
                @Override public String description() { return "Aucune (adresse du site non réglée)"; }
                @Override public boolean configuree() { return false; }
                @Override public void envoyer(byte[] contenu, String empreinte) {
                    throw new IllegalStateException("Adresse du site non réglée.");
                }
            };
        }
        return new SiteWebClient(url.trim(), jeton);
    }
}
