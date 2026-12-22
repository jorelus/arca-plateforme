package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.domaine.Agent;
import java.time.LocalDate;

/**
 * Échéances de la pension civile de retraite (décret du 9 octobre 2015, Le Moniteur n° 205) : 58 ans et cinq
 * années de service cotisées (art. 4), pour les fonctionnaires comme pour les contractuels (art. 2 et 5) ;
 * rente anticipée possible dès 55 ans, réduite de 1 % par année manquante (art. 19).
 */
public final class ReglesRetraite {

    static final int AGE_NORMAL = 58;
    static final int AGE_ANTICIPE = 55;
    static final int ANNEES_COTISEES = 5;

    private ReglesRetraite() {
    }

    /**
     * {@code cinqAnsLe} ne compte que le service à l'ARCA : les années cotisées dans une autre administration
     * s'y ajoutent. Les dates d'âge sont nulles sans date de naissance.
     */
    public record Echeances(LocalDate anticipeeLe, LocalDate normaleLe, LocalDate cinqAnsLe) {
    }

    public static Echeances de(Agent a) {
        LocalDate naissance = a.getDateNaissance();
        return new Echeances(naissance == null ? null : naissance.plusYears(AGE_ANTICIPE),
                naissance == null ? null : naissance.plusYears(AGE_NORMAL),
                a.getDateEntree().plusYears(ANNEES_COTISEES));
    }
}
