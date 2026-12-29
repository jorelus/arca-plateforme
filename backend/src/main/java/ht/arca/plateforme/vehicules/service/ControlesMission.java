package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.vehicules.depot.ControleMissionDepot;
import ht.arca.plateforme.vehicules.depot.SignalementVehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.ConstatControle;
import ht.arca.plateforme.vehicules.domaine.ControleMission;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.EtatPoint;
import ht.arca.plateforme.vehicules.domaine.MomentControle;
import ht.arca.plateforme.vehicules.domaine.PointControle;
import ht.arca.plateforme.vehicules.domaine.TypeSignalement;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Enregistre l'état du véhicule au départ et au retour (Orelus, 29 déc. 2026). Un problème déjà signalé et pas encore
 * traité n'est pas signalé une deuxième fois. L'appelant a contrôlé les droits et verrouillé la demande.
 */
@Component
class ControlesMission {

    private static final int REMARQUE_MAX = 300;
    private static final int DESCRIPTION_MAX = 1000;

    private final ControleMissionDepot depot;
    private final SignalementVehiculeDepot signalementsConnus;
    private final SignalementService signalements;

    ControlesMission(ControleMissionDepot depot, SignalementVehiculeDepot signalementsConnus, SignalementService signalements) {
        this.depot = depot;
        this.signalementsConnus = signalementsConnus;
        this.signalements = signalements;
    }

    /** Vrai si l'état de ce véhicule au départ de cette mission est déjà enregistré. */
    boolean departFait(DemandeVehicule d) {
        return depot.existsByDemandeIdAndVehiculeIdAndMoment(d.getId(), d.getVehiculeId(), MomentControle.DEPART);
    }

    /** Points à signaler au retour alors qu'ils étaient bons au départ ; vide sans contrôle au départ. */
    static List<PointControle> nouveaux(ControleMission depart, ControleMission retour) {
        return depart == null ? List.of() : retour.getConstats().stream().filter(c -> c.getEtat() == EtatPoint.A_SIGNALER)
                .map(ConstatControle::getPoint)
                .filter(p -> depart.constat(p).filter(c -> c.getEtat() == EtatPoint.BON).isPresent()).toList();
    }

    ControleMission enregistrer(DemandeVehicule d, Vehicule v, MomentControle moment, SaisieControle s, Instant maintenant) {
        SaisieControle saisie = Saisies.present(s, "Contrôle de l'état du véhicule");
        int jauge = Saisies.entre(Saisies.present(saisie.jauge(), "Niveau de carburant"), 0, 4, "Niveau de carburant");
        Map<PointControle, SaisieControle.Reponse> reponses = reponses(saisie);
        Optional<ControleMission> precedent = depot.findFirstByVehiculeIdOrderByIdDesc(v.getId());
        ControleMission depart = moment == MomentControle.DEPART ? null
                : depot.findByDemandeIdAndVehiculeIdAndMoment(d.getId(), v.getId(), MomentControle.DEPART).orElse(null);

        // Les problèmes nouveaux partent dans un seul signalement ; les autres gardent le leur.
        Map<PointControle, Long> connus = new EnumMap<>(PointControle.class);
        List<String> aSignaler = new ArrayList<>();
        for (SaisieControle.Reponse r : reponses.values()) {
            if (r.etat() != EtatPoint.A_SIGNALER) {
                continue;
            }
            Optional<Long> connu = precedent.flatMap(p -> p.constat(r.point())).map(ConstatControle::getSignalementId)
                    .filter(id -> signalementsConnus.findById(id).filter(x -> x.getTraiteLe() == null).isPresent());
            if (connu.isPresent()) {
                connus.put(r.point(), connu.get());
            } else {
                boolean bonAuDepart = depart != null && depart.constat(r.point()).filter(c -> c.getEtat() == EtatPoint.BON).isPresent();
                aSignaler.add(r.point().getLibelle() + (bonAuDepart ? " (bon au départ)" : "") + " : " + r.remarque());
            }
        }
        Long signalement = aSignaler.isEmpty() ? null : signalements.inscrire(v, TypeSignalement.AUTRE, abreger(
                (moment == MomentControle.DEPART ? "Contrôle avant le départ, mission à " : "Contrôle au retour, mission à ")
                        + d.getDestination() + ". " + String.join(" ; ", aSignaler))).getId();
        List<ConstatControle> constats = reponses.values().stream().map(r -> new ConstatControle(r.point(), r.etat(), r.remarque(),
                r.etat() == EtatPoint.A_SIGNALER ? connus.getOrDefault(r.point(), signalement) : null)).toList();
        return depot.save(new ControleMission(d.getId(), v.getId(), moment, maintenant, jauge, constats));
    }

    /** Une réponse et une seule pour chaque point, avec ce qui ne va pas quand il est à signaler. */
    private static Map<PointControle, SaisieControle.Reponse> reponses(SaisieControle s) {
        Map<PointControle, SaisieControle.Reponse> reponses = new EnumMap<>(PointControle.class);
        for (SaisieControle.Reponse r : s.points() == null ? List.<SaisieControle.Reponse>of() : s.points()) {
            PointControle point = Saisies.present(r.point(), "Point du contrôle");
            EtatPoint etat = Saisies.present(r.etat(), point.getLibelle());
            String remarque = Saisies.texte(r.remarque(), REMARQUE_MAX, point.getLibelle());
            if (etat == EtatPoint.A_SIGNALER) {
                Saisies.present(remarque, point.getLibelle() + ", ce qui ne va pas");
            }
            if (reponses.put(point, new SaisieControle.Reponse(point, etat, remarque)) != null) {
                throw new ErreurMetier("POINT_EN_DOUBLE", point.getLibelle() + " : une seule réponse par point.");
            }
        }
        for (PointControle p : PointControle.values()) {
            Saisies.present(reponses.get(p), p.getLibelle());
        }
        return reponses;
    }

    private static String abreger(String t) {
        return t.length() <= DESCRIPTION_MAX ? t : t.substring(0, DESCRIPTION_MAX - 1) + "…";
    }
}
