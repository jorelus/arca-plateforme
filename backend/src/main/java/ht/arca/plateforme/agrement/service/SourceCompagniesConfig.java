package ht.arca.plateforme.agrement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** SYSADEC branché si son adresse est configurée, bouchon sinon. */
@Configuration
class SourceCompagniesConfig {

    /**
     * Choisit la source selon la configuration : SYSADEC, ou des données d'exemple si son adresse n'est pas réglée.
     */
    @Bean
    SourceCompagnies sourceCompagnies(@Value("${arca.agrement.sysadec.url:}") String url,
                                      @Value("${arca.agrement.sysadec.utilisateur:}") String utilisateur,
                                      @Value("${arca.agrement.sysadec.mot-de-passe:}") String motDePasse) {
        return url == null || url.isBlank() ? new SysadecBouchon()
                : new SysadecClient(url, utilisateur, motDePasse);
    }
}
