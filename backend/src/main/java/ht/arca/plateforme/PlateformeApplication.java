package ht.arca.plateforme;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Point d'entrée de la plateforme de gestion interne de l'ARCA.
 *
 * <p>Monolithe modulaire : un paquetage par module ({@code socle}, puis {@code agrement},
 * {@code stock}, {@code vehicules}, {@code patrimoine}, {@code rh}, {@code archives}).
 * Les règles de dépendance entre modules sont vérifiées par {@code ArchitectureTest}.
 */
@SpringBootApplication
public class PlateformeApplication {

    public static void main(String[] args) {
        SpringApplication.run(PlateformeApplication.class, args);
    }
}
