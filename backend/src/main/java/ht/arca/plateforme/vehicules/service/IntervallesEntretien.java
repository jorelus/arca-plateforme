package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.vehicules.depot.IntervalleEntretienDepot;
import ht.arca.plateforme.vehicules.domaine.IntervalleEntretien;
import ht.arca.plateforme.vehicules.domaine.OperationEntretien;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fréquence des entretiens (Orelus, 23 déc. 2026), en kilomètres et en mois. Une valeur pour tout le parc,
 * et une autre pour les véhicules qui s'usent plus vite.
 */
@Service
public class IntervallesEntretien {

    private final IntervalleEntretienDepot depot;
    private final VehiculeService vehicules;
    private final ParcService parc;
    private final JournalAudit audit;

    public IntervallesEntretien(IntervalleEntretienDepot depot, VehiculeService vehicules, ParcService parc, JournalAudit audit) {
        this.depot = depot;
        this.vehicules = vehicules;
        this.parc = parc;
        this.audit = audit;
    }

    /** {@code propre} : réglé pour ce véhicule, et non repris du parc. */
    public record Intervalle(OperationEntretien operation, Integer kilometres, Integer mois, boolean propre) {
    }

    /** {@code propre} faux pour un véhicule : il reprend la valeur du parc. */
    public record Saisie(OperationEntretien operation, Integer kilometres, Integer mois, Boolean propre) {
    }

    /** Valeurs du parc, ou celles qui valent pour ce véhicule. */
    @Transactional(readOnly = true)
    public List<Intervalle> intervalles(Long vehiculeId) {
        parc.exigerConsultation();
        return List.copyOf(applicables(vehiculeId).values());
    }

    /** Fréquences du parc, remplacées par celles propres au véhicule quand il en a. */
    Map<OperationEntretien, Intervalle> applicables(Long vehiculeId) {
        Map<OperationEntretien, Intervalle> m = new EnumMap<>(OperationEntretien.class);
        depot.findByVehiculeIdIsNull().forEach(i -> m.put(i.getOperation(), vue(i)));
        if (vehiculeId != null) {
            depot.findByVehiculeId(vehiculeId).forEach(i -> m.put(i.getOperation(), vue(i)));
        }
        return m;
    }

    /** Règle les fréquences du parc, ou celles d'un seul véhicule. */
    @Transactional
    public List<Intervalle> regler(Long vehiculeId, List<Saisie> saisies) {
        parc.exigerGestion();
        Vehicule v = vehiculeId == null ? null : vehicules.modifiable(vehiculeId);
        Map<OperationEntretien, IntervalleEntretien> existants = (v == null ? depot.findByVehiculeIdIsNull() : depot.findByVehiculeId(vehiculeId))
                .stream().collect(Collectors.toMap(IntervalleEntretien::getOperation, Function.identity()));
        String avant = resume(applicables(vehiculeId));
        if (saisies == null || saisies.stream().map(Saisie::operation).filter(Objects::nonNull).distinct().count() != OperationEntretien.values().length
                || saisies.size() != OperationEntretien.values().length) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Donnez une ligne par opération : " + Arrays.toString(OperationEntretien.values()) + ".");
        }
        for (Saisie s : saisies) {
            IntervalleEntretien i = existants.get(s.operation());
            if (v != null && !Boolean.TRUE.equals(s.propre())) {
                if (i != null) {
                    depot.delete(i);
                }
                continue;
            }
            if (i == null) {
                i = new IntervalleEntretien(vehiculeId, s.operation());
            }
            i.regler(Saisies.entre(s.kilometres(), 1, 500_000, "Kilomètres"), Saisies.entre(s.mois(), 1, 240, "Mois"));
            depot.save(i);
        }
        depot.flush();
        audit.enregistrer(EvenementAudit.de(Module.VEHICULES, ActionAudit.MODIFICATION,
                        "Fréquence des entretiens" + (v == null ? " du parc" : " du véhicule " + v.getLibelle()))
                .entite("intervalle_entretien", vehiculeId).avant(Map.of("intervalles", avant))
                .apres(Map.of("intervalles", resume(applicables(vehiculeId)))).construire());
        return intervalles(vehiculeId);
    }

    private static String resume(Map<OperationEntretien, Intervalle> m) {
        return m.values().stream().map(i -> i.operation() + " " + i.kilometres() + " km / " + i.mois() + " mois").collect(Collectors.joining(", "));
    }

    private static Intervalle vue(IntervalleEntretien i) {
        return new Intervalle(i.getOperation(), i.getKilometres(), i.getMois(), i.getVehiculeId() != null);
    }
}
