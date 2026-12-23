package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.DroitsService;
import ht.arca.plateforme.socle.service.NotificationService;
import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.RegistreVehicules;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consommation anormale (Orelus, 23 déc. 2026). Un plein n'est pas toujours complet, donc on ne juge pas un
 * bon seul : les {@value #RECENTS} derniers pleins sont comparés aux précédents du même véhicule, sur un an.
 */
@Service
public class ConsommationVehicules {

    static final int RECENTS = 3;

    private final BonCarburantDepot bons;
    private final RegistreVehicules registre;
    private final ParcService parc;
    private final DroitsService droits;
    private final NotificationService notifications;

    public ConsommationVehicules(BonCarburantDepot bons, RegistreVehicules registre, ParcService parc, DroitsService droits,
                                 NotificationService notifications) {
        this.bons = bons;
        this.registre = registre;
        this.parc = parc;
        this.droits = droits;
        this.notifications = notifications;
    }

    /** En km par gallon ; {@code ecart} en pour cent, négatif quand le véhicule consomme plus que d'habitude. */
    public record Bilan(BigDecimal habituelle, BigDecimal recente, int ecart, boolean anormale, Long dernierBonId) {
    }

    /** Vide tant qu'il n'y a pas assez de pleins pour comparer. */
    @Transactional(readOnly = true)
    public Optional<Bilan> bilan(Long vehiculeId) {
        List<BonCarburant> pleins = bons.entre(droits.aujourdhui().minusYears(1), droits.aujourdhui(), null, vehiculeId).stream()
                .filter(b -> !b.isAnnule() && !b.isRetourAttendu())
                .sorted(Comparator.comparing(BonCarburant::getKilometrage).thenComparing(BonCarburant::getId)).toList();
        // Chaque plein se mesure depuis le précédent : le premier ne sert que de point de départ.
        if (pleins.size() < 2 * RECENTS + 1) {
            return Optional.empty();
        }
        int pivot = pleins.size() - 1 - RECENTS;
        double habituelle = kmParGallon(pleins.subList(0, pivot + 1));
        double recente = kmParGallon(pleins.subList(pivot, pleins.size()));
        if (habituelle == 0) {
            return Optional.empty();
        }
        int ecart = (int) Math.round((recente / habituelle - 1) * 100);
        return Optional.of(new Bilan(arrondi(habituelle), arrondi(recente), ecart, ecart <= -parc.parametres().getEcartConsommation(),
                pleins.getLast().getId()));
    }

    /** Après chaque plein connu : la logistique est prévenue une fois par bon. */
    void verifier(Vehicule v) {
        bilan(v.getId()).filter(Bilan::anormale).filter(b -> registre.noterAlerte("CONSOMMATION", b.dernierBonId(), "ECART"))
                .ifPresent(b -> notifications.notifierTous(parc.gestionnaires(), Module.VEHICULES, "CONSOMMATION_ANORMALE",
                        "Consommation anormale : " + v.getLibelle(),
                        b.recente() + " km par gallon sur les " + RECENTS + " derniers pleins, contre " + b.habituelle()
                                + " d'habitude. Vérifiez les bons, le compteur et le moteur.", "/vehicules/parc/" + v.getId()));
    }

    private static double kmParGallon(List<BonCarburant> suite) {
        int distance = suite.getLast().getKilometrage() - suite.getFirst().getKilometrage();
        return distance / suite.stream().skip(1).mapToDouble(b -> b.getGallons().doubleValue()).sum();
    }

    static BigDecimal arrondi(double n) {
        return BigDecimal.valueOf(n).setScale(1, RoundingMode.HALF_UP);
    }
}
