package ht.arca.plateforme.rh.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.rh.domaine.EvenementCarriere;
import ht.arca.plateforme.rh.domaine.MotifDisponibilite;
import ht.arca.plateforme.rh.domaine.TypeEvenementCarriere;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Règles du décret du 17 mai 2005 sur les positions du fonctionnaire (art. 127 à 143) et le stage. */
public final class ReglesCarriere {

    private ReglesCarriere() {
    }

    /** Position hors activité d'un agent ; {@code echue} : la date de fin est passée sans réintégration. */
    public record Position(EvenementCarriere evenement, boolean echue) {
    }

    /** Durée d'un événement pris seul. */
    static void verifierDuree(CarriereService.Saisie s) {
        LocalDate limite = null;
        String regle = null;
        boolean finObligatoire = true;
        switch (s.type()) {
            case DETACHEMENT -> {
                limite = s.dateEffet().plusYears(2);
                regle = "Un détachement dure au plus deux ans, renouvelables (art. 130)";
            }
            case PROLONGATION_STAGE -> {
                limite = s.dateEffet().plusMonths(6);
                regle = "Une prolongation de stage dure au plus six mois (art. 59 et 63)";
            }
            case DISPONIBILITE -> {
                switch (s.motifDisponibilite()) {
                    case CONVENANCES -> {
                        limite = s.dateEffet().plusYears(1);
                        regle = "Une disponibilité pour convenances personnelles dure au plus un an (art. 138)";
                    }
                    case DISCIPLINE -> {
                        limite = s.dateEffet().plusMonths(3);
                        regle = "Une disponibilité disciplinaire dure au plus trois mois (art. 140)";
                    }
                    case FORMATION -> { }
                    // Jusqu'à la mise en liberté, ou sans terme connu après une longue maladie.
                    case DETENTION, SUITE_MALADIE -> finObligatoire = false;
                }
            }
            default -> finObligatoire = false;
        }
        if (finObligatoire && s.dateFin() == null) {
            throw new ErreurMetier("DATE_FIN_OBLIGATOIRE", "Indiquez la date de fin prévue.");
        }
        if (limite != null && !s.dateFin().isBefore(limite)) {
            throw new ErreurMetier("DUREE_DEPASSEE",
                    regle + " : la fin est au plus tard le " + Textes.dateFr(limite.minusDays(1)) + ".");
        }
    }

    /** Cohérence de toute la carrière : positions sans chevauchement, un seul renouvellement, réintégrations. */
    static void verifierEnsemble(List<EvenementCarriere> tous) {
        List<EvenementCarriere> positions = positions(tous);
        for (EvenementCarriere r : tous) {
            if (r.getType() == TypeEvenementCarriere.REINTEGRATION
                    && positions.stream().noneMatch(p -> p.getDateEffet().isBefore(r.getDateEffet()))) {
                throw new ErreurMetier("REINTEGRATION_SANS_POSITION",
                        "Une réintégration suit un détachement ou une disponibilité : aucun ne la précède.");
            }
        }
        int suite = 0;
        EvenementCarriere precedent = null;
        for (EvenementCarriere p : positions) {
            LocalDate finPrecedente = precedent == null ? null : finEffective(precedent, tous);
            if (precedent != null && (finPrecedente == null || !p.getDateEffet().isAfter(finPrecedente))) {
                throw new ErreurMetier("POSITIONS_CHEVAUCHEES", "L'agent est déjà en détachement ou en disponibilité à "
                        + "cette date (depuis le " + Textes.dateFr(precedent.getDateEffet()) + ").");
            }
            boolean convenances = p.getMotifDisponibilite() == MotifDisponibilite.CONVENANCES;
            boolean renouvelle = convenances && precedent != null
                    && precedent.getMotifDisponibilite() == MotifDisponibilite.CONVENANCES
                    && p.getDateEffet().equals(finPrecedente.plusDays(1));
            suite = !convenances ? 0 : renouvelle ? suite + 1 : 1;
            if (suite > 2) {
                throw new ErreurMetier("RENOUVELLEMENT_DEPASSE",
                        "Une disponibilité pour convenances personnelles se renouvelle une seule fois (art. 138).");
            }
            precedent = p;
        }
    }

    /** Position de l'agent ce jour-là ; vide s'il est en activité. */
    public static Optional<Position> positionAu(List<EvenementCarriere> tous, LocalDate jour) {
        List<EvenementCarriere> commencees = positions(tous).stream()
                .filter(p -> !p.getDateEffet().isAfter(jour)).toList();
        if (commencees.isEmpty()) {
            return Optional.empty();
        }
        EvenementCarriere derniere = commencees.getLast();
        if (reintegration(derniere, tous).filter(r -> !r.isAfter(jour)).isPresent()) {
            return Optional.empty();
        }
        return Optional.of(new Position(derniere, derniere.getDateFin() != null && derniere.getDateFin().isBefore(jour)));
    }

    private static List<EvenementCarriere> positions(List<EvenementCarriere> tous) {
        return tous.stream().filter(e -> e.getType().estPosition())
                .sorted(Comparator.comparing(EvenementCarriere::getDateEffet)).toList();
    }

    /** Une réintégration anticipée met fin à la position la veille. */
    private static LocalDate finEffective(EvenementCarriere p, List<EvenementCarriere> tous) {
        LocalDate retour = reintegration(p, tous).map(d -> d.minusDays(1)).orElse(null);
        if (retour == null || p.getDateFin() != null && p.getDateFin().isBefore(retour)) {
            return p.getDateFin();
        }
        return retour;
    }

    private static Optional<LocalDate> reintegration(EvenementCarriere p, List<EvenementCarriere> tous) {
        return tous.stream().filter(e -> e.getType() == TypeEvenementCarriere.REINTEGRATION)
                .map(EvenementCarriere::getDateEffet).filter(d -> d.isAfter(p.getDateEffet()))
                .min(Comparator.naturalOrder());
    }
}
