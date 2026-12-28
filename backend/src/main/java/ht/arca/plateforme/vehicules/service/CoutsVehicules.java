package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.vehicules.depot.BonCarburantDepot;
import ht.arca.plateforme.vehicules.depot.DocumentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.EntretienVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.IncidentVehiculeDepot;
import ht.arca.plateforme.vehicules.depot.RemplacementPieceDepot;
import ht.arca.plateforme.vehicules.domaine.BonCarburant;
import ht.arca.plateforme.vehicules.domaine.DocumentVehicule;
import ht.arca.plateforme.vehicules.domaine.StatutEntretien;
import ht.arca.plateforme.vehicules.domaine.TypeDocument;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ce que coûte un véhicule (Orelus, 23 déc. 2026) : carburant, entretien, pièces, assurance et autres papiers, frais
 * d'accident. Chaque dépense compte une fois, à sa date : bon, sortie du garage, pièce changée, début du papier (ou
 * jour de sa saisie), accident. Les pièces du Stock n'ont pas de prix et ne comptent pas.
 */
@Service
public class CoutsVehicules {

    private static final LocalDate DEBUT = LocalDate.of(1900, 1, 1);
    private static final LocalDate FIN = LocalDate.of(2999, 12, 31);

    private final BonCarburantDepot bons;
    private final EntretienVehiculeDepot entretiens;
    private final RemplacementPieceDepot remplacements;
    private final DocumentVehiculeDepot documents;
    private final IncidentVehiculeDepot incidents;
    private final ParcService parc;
    private final ZoneId fuseau;

    public CoutsVehicules(BonCarburantDepot bons, EntretienVehiculeDepot entretiens, RemplacementPieceDepot remplacements,
                          DocumentVehiculeDepot documents, IncidentVehiculeDepot incidents, ParcService parc,
                          @Value("${arca.fuseau-affichage}") String fuseau) {
        this.bons = bons;
        this.entretiens = entretiens;
        this.remplacements = remplacements;
        this.documents = documents;
        this.incidents = incidents;
        this.parc = parc;
        this.fuseau = ZoneId.of(fuseau);
    }

    enum Poste { CARBURANT, ENTRETIEN, PIECES, ASSURANCE, PAPIERS, ACCIDENTS, REMBOURSE }

    /** {@code bon} : seulement pour le carburant. */
    record Depense(Long vehiculeId, LocalDate date, Poste poste, BigDecimal montant, BonCarburant bon) {

        Depense(Long vehiculeId, LocalDate date, Poste poste, BigDecimal montant) {
            this(vehiculeId, date, poste, montant, null);
        }
    }

    /** {@code accidents} : frais autres que la réparation, qui compte dans l'entretien. {@code rembourse} : non déduit du total. */
    public record Cout(BigDecimal carburant, BigDecimal entretien, BigDecimal pieces, BigDecimal assurance, BigDecimal papiers,
                       BigDecimal accidents, BigDecimal total, BigDecimal rembourse) {
    }

    public record Annee(int annee, Cout cout) {
    }

    /** Dépenses de tout le parc pendant la période, une par une, pour que le rapport les répartisse. */
    List<Depense> entre(LocalDate du, LocalDate au) {
        return depenses(du, au, null);
    }

    /** Coût d'un véhicule, année par année, de la plus récente à la plus ancienne. */
    @Transactional(readOnly = true)
    public List<Annee> parAnnee(Long vehiculeId) {
        parc.exigerConsultation();
        return depenses(DEBUT, FIN, vehiculeId).stream().collect(Collectors.groupingBy(d -> d.date().getYear())).entrySet().stream()
                .map(e -> new Annee(e.getKey(), somme(e.getValue()))).sorted(Comparator.comparing(Annee::annee).reversed()).toList();
    }

    /** Rassemble toutes les dépenses de la période, au besoin pour un seul véhicule. */
    private List<Depense> depenses(LocalDate du, LocalDate au, Long vehiculeId) {
        List<Depense> liste = new ArrayList<>();
        bons.entre(du, au, null, vehiculeId).stream().filter(b -> !b.isAnnule())
                .forEach(b -> liste.add(new Depense(b.getVehiculeId(), b.getDate(), Poste.CARBURANT, b.getMontant(), b)));
        entretiens.findByDateFinBetween(du, au).stream().filter(e -> e.getStatut() == StatutEntretien.TERMINE)
                .forEach(e -> liste.add(new Depense(e.getVehiculeId(), e.getDateFin(), Poste.ENTRETIEN, e.getCout())));
        remplacements.findByDateBetween(du, au)
                .forEach(r -> liste.add(new Depense(r.getVehiculeId(), r.getDate(), Poste.PIECES, r.getCout())));
        documents.findAll().forEach(d -> liste.add(new Depense(d.getVehiculeId(), date(d),
                d.getType() == TypeDocument.ASSURANCE ? Poste.ASSURANCE : Poste.PAPIERS, d.getMontant())));
        incidents.findAll().forEach(i -> {
            liste.add(new Depense(i.getVehiculeId(), i.getDate(), Poste.ACCIDENTS, i.getCout()));
            liste.add(new Depense(i.getVehiculeId(), i.getDate(), Poste.REMBOURSE, i.getIndemnite()));
        });
        // Un bon de génératrice n'a pas de véhicule.
        return liste.stream().filter(d -> d.vehiculeId() != null && d.montant() != null && d.montant().signum() > 0)
                .filter(d -> vehiculeId == null || vehiculeId.equals(d.vehiculeId()))
                .filter(d -> !d.date().isBefore(du) && !d.date().isAfter(au)).toList();
    }

    private LocalDate date(DocumentVehicule d) {
        return d.getDateDebut() != null ? d.getDateDebut() : d.getCreeLe().atZone(fuseau).toLocalDate();
    }

    /** Additionne par poste ; les remboursements de l'assurance restent à part et ne baissent pas le total. */
    static Cout somme(List<Depense> liste) {
        return new Cout(poste(liste, Poste.CARBURANT), poste(liste, Poste.ENTRETIEN), poste(liste, Poste.PIECES), poste(liste, Poste.ASSURANCE),
                poste(liste, Poste.PAPIERS), poste(liste, Poste.ACCIDENTS),
                liste.stream().filter(d -> d.poste() != Poste.REMBOURSE).map(Depense::montant).reduce(BigDecimal.ZERO, BigDecimal::add),
                poste(liste, Poste.REMBOURSE));
    }

    private static BigDecimal poste(List<Depense> liste, Poste p) {
        return liste.stream().filter(d -> d.poste() == p).map(Depense::montant).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
