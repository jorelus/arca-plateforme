package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.rh.depot.EvenementCarriereDepot;
import ht.arca.plateforme.rh.depot.ProtectionSocialeDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import ht.arca.plateforme.rh.domaine.MotifDisponibilite;
import ht.arca.plateforme.rh.domaine.ProtectionSociale;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.rh.domaine.StatutEmploi;
import ht.arca.plateforme.rh.domaine.TypeEvenementCarriere;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Échéances du personnel que la RH doit voir venir (Orelus, 28 déc. 2026) : fin de contrat, fin de stage, fin d'un
 * détachement ou d'une disponibilité, retraite. Une échéance reste dans la liste, même dépassée, tant que le dossier
 * n'a pas été mis à jour.
 */
@Service
public class EcheancesRhService {

    /** Durée maximale du stage, prolongation non comprise (décret du 17 mai 2005, art. 59). */
    static final int MOIS_DE_STAGE = 6;

    public enum Nature {
        FIN_CONTRAT("Fin de contrat"),
        FIN_STAGE("Fin de stage"),
        FIN_DETACHEMENT("Fin de détachement"),
        FIN_DISPONIBILITE("Fin de disponibilité"),
        RETRAITE("Retraite");

        private final String libelle;

        Nature(String libelle) {
            this.libelle = libelle;
        }

        public String libelle() {
            return libelle;
        }
    }

    /** {@code objetId} : l'événement de carrière pour une position, l'agent sinon ; {@code conseil} : ce qu'il reste à faire. */
    public record Echeance(Nature nature, Agent agent, Long objetId, LocalDate date, String conseil) {
        boolean depassee(LocalDate jour) {
            return date.isBefore(jour);
        }
    }

    private final EvenementCarriereDepot evenements;
    private final ProtectionSocialeDepot protections;
    private final int joursContrat;
    private final int joursStage;
    private final int joursPosition;
    private final int joursRetraite;

    public EcheancesRhService(EvenementCarriereDepot evenements, ProtectionSocialeDepot protections,
                              @Value("${arca.rh.alerte-contrat-jours:60}") int joursContrat,
                              @Value("${arca.rh.alerte-stage-jours:30}") int joursStage,
                              @Value("${arca.rh.alerte-position-jours:90}") int joursPosition,
                              @Value("${arca.rh.alerte-retraite-jours:180}") int joursRetraite) {
        this.evenements = evenements;
        this.protections = protections;
        this.joursContrat = joursContrat;
        this.joursStage = joursStage;
        this.joursPosition = joursPosition;
        this.joursRetraite = joursRetraite;
    }

    /** Échéances proches ou dépassées de ces agents, la plus ancienne d'abord. Un départ en cours n'en a plus. */
    @Transactional(readOnly = true)
    public List<Echeance> aSuivre(Collection<Agent> agents, LocalDate jour) {
        List<Agent> actifs = agents.stream().filter(a -> a.getStatut() == StatutAgent.ACTIF).toList();
        if (actifs.isEmpty()) {
            return List.of();
        }
        List<Long> ids = actifs.stream().map(Agent::getId).toList();
        Map<Long, List<EvenementCarriere>> carrieres = evenements.findByAgentIdIn(ids).stream()
                .collect(Collectors.groupingBy(EvenementCarriere::getAgentId));
        Map<Long, ProtectionSociale> retraites = protections.findByAgentIdIn(ids).stream()
                .collect(Collectors.toMap(ProtectionSociale::getAgentId, Function.identity()));
        List<Echeance> toutes = new ArrayList<>();
        for (Agent a : actifs) {
            List<EvenementCarriere> carriere = carrieres.getOrDefault(a.getId(), List.of());
            contrat(a).filter(e -> proche(e, jour, joursContrat)).ifPresent(toutes::add);
            stage(a, carriere, jour).filter(e -> proche(e, jour, joursStage)).ifPresent(toutes::add);
            position(a, carriere, jour).filter(e -> proche(e, jour, joursPosition)).ifPresent(toutes::add);
            retraite(a, retraites.get(a.getId()), carriere, jour).filter(e -> proche(e, jour, joursRetraite)).ifPresent(toutes::add);
        }
        toutes.sort(Comparator.comparing(Echeance::date).thenComparing(e -> e.agent().getNom()));
        return toutes;
    }

    private static boolean proche(Echeance e, LocalDate jour, int jours) {
        return !e.date().isAfter(jour.plusDays(jours));
    }

    private static Optional<Echeance> contrat(Agent a) {
        return Optional.ofNullable(a.getDateFinContrat()).map(fin -> new Echeance(Nature.FIN_CONTRAT, a, a.getId(), fin,
                "Renouvelez le contrat et mettez sa date de fin à jour, ou ouvrez le départ de l'agent."));
    }

    /** Fin de la dernière prolongation, sinon six mois après l'entrée. Rien si la titularisation a pris effet. */
    private static Optional<Echeance> stage(Agent a, List<EvenementCarriere> carriere, LocalDate jour) {
        if (a.getStatutEmploi() != StatutEmploi.STAGIAIRE || carriere.stream().anyMatch(e ->
                e.getType() == TypeEvenementCarriere.TITULARISATION && !e.getDateEffet().isAfter(jour))) {
            return Optional.empty();
        }
        LocalDate fin = carriere.stream().filter(e -> e.getType() == TypeEvenementCarriere.PROLONGATION_STAGE)
                .map(EvenementCarriere::getDateFin).filter(java.util.Objects::nonNull).max(Comparator.naturalOrder())
                .orElse(a.getDateEntree().plusMonths(MOIS_DE_STAGE).minusDays(1));
        return Optional.of(new Echeance(Nature.FIN_STAGE, a, a.getId(), fin,
                "Titularisation, prolongation ou fin de stage à décider (décret de 2005, art. 59 à 64)."));
    }

    /** La position en cours, sauf si l'agent est réintégré ou si la suite est déjà enregistrée. */
    private static Optional<Echeance> position(Agent a, List<EvenementCarriere> carriere, LocalDate jour) {
        Optional<EvenementCarriere> enCours = ReglesCarriere.positionAu(carriere, jour).map(ReglesCarriere.Position::evenement)
                .filter(p -> p.getDateFin() != null);
        if (enCours.isEmpty() || carriere.stream().anyMatch(e -> e.getDateEffet().isAfter(enCours.get().getDateEffet())
                && (e.getType().estPosition() || e.getType() == TypeEvenementCarriere.REINTEGRATION))) {
            return Optional.empty();
        }
        EvenementCarriere p = enCours.get();
        if (p.getType() == TypeEvenementCarriere.DETACHEMENT) {
            return Optional.of(new Echeance(Nature.FIN_DETACHEMENT, a, p.getId(), p.getDateFin(),
                    "Renouvellement ou réintégration à enregistrer dans sa carrière."));
        }
        // Art. 141 : seule la disponibilité accordée à la demande de l'agent se renouvelle à sa demande.
        boolean surDemande = p.getMotifDisponibilite() == MotifDisponibilite.CONVENANCES
                || p.getMotifDisponibilite() == MotifDisponibilite.FORMATION;
        return Optional.of(new Echeance(Nature.FIN_DISPONIBILITE, a, p.getId(), p.getDateFin(), surDemande
                ? "L'agent demande sa réintégration ou le renouvellement au plus tard le "
                        + Textes.dateFr(p.getDateFin().minusMonths(2)) + " (décret de 2005, art. 141)."
                : "Réintégration à enregistrer dans sa carrière."));
    }

    /** La date retenue par la RH, sinon 58 ans et 60 mois cotisés (décret du 9 octobre 2015, art. 4). */
    private static Optional<Echeance> retraite(Agent a, ProtectionSociale p, List<EvenementCarriere> carriere,
                                               LocalDate jour) {
        LocalDate date = p == null ? null : p.getDateRetraitePrevue();
        if (date == null) {
            date = ReglesRetraite.de(a, p, carriere, jour).normaleLe();
        }
        return Optional.ofNullable(date).map(d -> new Echeance(Nature.RETRAITE, a, a.getId(), d,
                "Préparez la demande de pension, que l'ARCA adresse au Ministère de l'Économie et des Finances (décret de "
                        + "2015, art. 7), ou fixez une autre date dans « Paie et retraite »."));
    }
}
