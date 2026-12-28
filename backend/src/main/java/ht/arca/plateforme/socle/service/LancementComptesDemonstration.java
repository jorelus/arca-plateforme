package ht.arca.plateforme.socle.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Lance la création des comptes de démonstration au démarrage (profil demo). Une erreur est inscrite
 * dans les journaux du serveur mais n'empêche jamais la plateforme de démarrer : sans cela, Render
 * garde silencieusement l'ancienne version en ligne.
 */
@Component
@Profile("demo")
@Order(2)
public class LancementComptesDemonstration implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(LancementComptesDemonstration.class);

    private final ComptesDemonstration comptes;

    public LancementComptesDemonstration(ComptesDemonstration comptes) {
        this.comptes = comptes;
    }

    /** Une erreur sur les comptes de démonstration est notée au journal, mais n'empêche pas le démarrage. */
    @Override
    public void run(ApplicationArguments args) {
        try {
            comptes.run(args);
        } catch (RuntimeException e) {
            LOG.error("Comptes de démonstration non créés à cause d'une erreur : {}", e.toString(), e);
        }
    }
}
