package ht.arca.plateforme.agrement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** SYSADEC branché si son adresse est configurée, bouchon sinon. */
@Configuration
class SourceCompagniesConfig {

    @Bean
    SourceCompagnies sourceCompagnies(@Value("${arca.agrement.sysadec.url:}") String url,
                                      @Value("${arca.agrement.sysadec.utilisateur:}") String utilisateur,
                                      @Value("${arca.agrement.sysadec.mot-de-passe:}") String motDePasse) {
        return url == null || url.isBlank() ? new SysadecBouchon()
                : new SysadecClient(url, utilisateur, motDePasse, RestClient.builder());
    }
}
