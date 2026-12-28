package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import ht.arca.plateforme.vehicules.depot.AffectationVehiculeDepot;
import ht.arca.plateforme.vehicules.domaine.AffectationVehicule;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.DemandeVehicule;
import ht.arca.plateforme.vehicules.domaine.Vehicule;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Dit à qui revient chaque bon, mission ou dépense du rapport, à sa date : un véhicule change d'affectation, et ce
 * qu'il a coûté avant reste à l'entité qui l'avait. Un bon donné par une entité lui revient, même pour le véhicule
 * d'une autre. Un véhicule confié à un agent compte pour l'entité de cet agent.
 */
@Component
class SelectionVehicules {

    private final AffectationVehiculeDepot affectations;
    private final AgentDepot agents;
    private final OrganigrammeService organigramme;
    private final ZoneId fuseau;

    SelectionVehicules(AffectationVehiculeDepot affectations, AgentDepot agents, OrganigrammeService organigramme,
                       @Value("${arca.fuseau-affichage}") String fuseau) {
        this.affectations = affectations;
        this.agents = agents;
        this.organigramme = organigramme;
        this.fuseau = ZoneId.of(fuseau);
    }

    Selection pour(FiltreRapport filtre, Map<Long, Vehicule> parId, List<DemandeVehicule> missions) {
        return new Selection(filtre, parId, missions);
    }

    final class Selection {

        private final FiltreRapport filtre;
        private final Map<Long, Vehicule> parId;
        private final Map<Long, List<AffectationVehicule>> parVehicule;
        private final Map<Long, Long> entiteDesAgents = new HashMap<>();
        private final Set<Long> entites;
        private final Set<String> nomDuChauffeur;
        private final List<DemandeVehicule> missions;

        private Selection(FiltreRapport filtre, Map<Long, Vehicule> parId, List<DemandeVehicule> missions) {
            this.filtre = filtre;
            this.parId = parId;
            this.parVehicule = affectations.findAll().stream().collect(Collectors.groupingBy(AffectationVehicule::getVehiculeId));
            this.entites = filtre.directionId() == null ? Set.of() : organigramme.entitesDuRapport(filtre.directionId());
            this.nomDuChauffeur = filtre.chauffeurId() == null ? Set.of()
                    : agents.findById(filtre.chauffeurId()).map(a -> mots(a.getNomComplet())).orElse(Set.of());
            this.missions = missions.stream().filter(this::mission).toList();
        }

        /** Les caractéristiques du véhicule, sans regarder à qui il est affecté. */
        boolean decrit(Vehicule v) {
            return (filtre.vehiculeId() == null || filtre.vehiculeId().equals(v.getId()))
                    && (filtre.type() == null || filtre.type() == v.getType())
                    && (filtre.carburant() == null || filtre.carburant() == v.getCarburant());
        }

        /** Le véhicule est-il à l'entité ou au chauffeur choisi, à cette date ? */
        boolean affecte(Long vehiculeId, LocalDate date) {
            AffectationVehicule a = affectation(vehiculeId, date);
            return decrit(parId.get(vehiculeId))
                    && (filtre.directionId() == null || entites.contains(entite(a)))
                    && (filtre.chauffeurId() == null || a != null && filtre.chauffeurId().equals(a.getAgentId()));
        }

        /** L'est-il au moins un jour de la période ? */
        boolean affectePendant(Long vehiculeId, LocalDate du, LocalDate au) {
            return affecte(vehiculeId, au) || parVehicule.getOrDefault(vehiculeId, List.of()).stream()
                    .filter(a -> !a.getDateDebut().isAfter(au) && (a.getDateFin() == null || !a.getDateFin().isBefore(du)))
                    .anyMatch(a -> affecte(vehiculeId, a.getDateDebut().isBefore(du) ? du : a.getDateDebut()));
        }

        /** Entités qui ont eu le véhicule pendant la période ; une entité vide (null) : personne ne l'a eu. */
        Set<Long> entitesPendant(Long vehiculeId, LocalDate du, LocalDate au) {
            Set<Long> ids = parVehicule.getOrDefault(vehiculeId, List.of()).stream()
                    .filter(a -> !a.getDateDebut().isAfter(au) && (a.getDateFin() == null || !a.getDateFin().isBefore(du)))
                    .map(this::entite).filter(Objects::nonNull).filter(this::retientEntite).collect(Collectors.toSet());
            return ids.isEmpty() ? Collections.singleton(null) : ids;
        }

        /** Le véhicule a roulé pour la sélection ce jour-là : il lui est affecté, ou il est parti pour une de ses missions. */
        boolean roule(Long vehiculeId, LocalDate date) {
            return affecte(vehiculeId, date) || enMission(vehiculeId, date);
        }

        /** Vrai si le bon répond aux filtres, d'après l'affectation du véhicule le jour du bon. */
        boolean bon(BonCarburant b) {
            if (filtre.carburant() != null && filtre.carburant() != b.getCarburant()) {
                return false;
            }
            if (b.getVehiculeId() == null) {
                // Une génératrice sert toute l'ARCA : elle ne relève ni d'une direction ni d'un chauffeur.
                return !filtre.viseDesVehicules() && filtre.directionId() == null;
            }
            Vehicule v = parId.get(b.getVehiculeId());
            AffectationVehicule a = affectation(v.getId(), b.getDate());
            return (filtre.vehiculeId() == null || filtre.vehiculeId().equals(v.getId()))
                    && (filtre.type() == null || filtre.type() == v.getType())
                    && (filtre.directionId() == null || entites.contains(entite(b)))
                    && (filtre.chauffeurId() == null || a != null && filtre.chauffeurId().equals(a.getAgentId())
                    || enMission(v.getId(), b.getDate()) || retire(b));
        }

        boolean mission(DemandeVehicule d) {
            return decrit(parId.get(d.getVehiculeId()))
                    && (filtre.directionId() == null || entites.contains(d.getDirectionId()))
                    && (filtre.chauffeurId() == null || filtre.chauffeurId().equals(d.getConducteurId()));
        }

        /** Entité à laquelle revient un bon ; vide pour un véhicule sans affectation servi par la logistique. */
        Long entite(BonCarburant b) {
            return b.getDirectionId() != null ? b.getDirectionId() : entiteDuVehicule(b.getVehiculeId(), b.getDate());
        }

        Long entiteDuVehicule(Long vehiculeId, LocalDate date) {
            return entite(affectation(vehiculeId, date));
        }

        /** Entité d'un agent d'après son dossier. */
        Long entiteDeLAgent(Long agentId) {
            return agentId == null ? null
                    : entiteDesAgents.computeIfAbsent(agentId, id -> agents.findById(id).map(Agent::getDirectionId).orElse(null));
        }

        boolean retientEntite(Long directionId) {
            return filtre.directionId() == null || entites.contains(directionId);
        }

        private Long entite(AffectationVehicule a) {
            return a == null ? null : a.getDirectionId() != null ? a.getDirectionId() : entiteDeLAgent(a.getAgentId());
        }

        /** Le jour d'un changement, la nouvelle affectation compte. */
        private AffectationVehicule affectation(Long vehiculeId, LocalDate date) {
            return parVehicule.getOrDefault(vehiculeId, List.of()).stream()
                    .filter(a -> !a.getDateDebut().isAfter(date) && (a.getDateFin() == null || !a.getDateFin().isBefore(date)))
                    .max(Comparator.comparing(AffectationVehicule::getDateDebut).thenComparing(AffectationVehicule::getId)).orElse(null);
        }

        /** Vrai si le véhicule était ce jour-là en mission pour la direction ou le chauffeur choisi. */
        private boolean enMission(Long vehiculeId, LocalDate date) {
            // Sans direction ni chauffeur, l'affectation suffit déjà.
            return (filtre.directionId() != null || filtre.chauffeurId() != null) && missions.stream()
                    .anyMatch(m -> m.getVehiculeId().equals(vehiculeId) && !jour(m.getDepart()).isAfter(date)
                            && !jour(m.getRetourEffectif()).isBefore(date));
        }

        /** « Retiré par » est un texte libre : tous les mots du nom de l'agent doivent s'y trouver. */
        private boolean retire(BonCarburant b) {
            return !nomDuChauffeur.isEmpty() && b.getRetirePar() != null && mots(b.getRetirePar()).containsAll(nomDuChauffeur);
        }
    }

    private LocalDate jour(Instant i) {
        return i.atZone(fuseau).toLocalDate();
    }

    private static Set<String> mots(String nom) {
        return Arrays.stream(Normalizer.normalize(nom, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .split("[^a-z0-9]+")).filter(m -> !m.isEmpty()).collect(Collectors.toSet());
    }
}
