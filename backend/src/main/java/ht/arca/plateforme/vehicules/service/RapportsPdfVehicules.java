package ht.arca.plateforme.vehicules.service;

import static ht.arca.plateforme.commun.pdf.RapportPdf.Colonne.nombre;
import static ht.arca.plateforme.commun.pdf.RapportPdf.Colonne.texte;

import ht.arca.plateforme.commun.pdf.RapportPdf;
import ht.arca.plateforme.commun.pdf.RapportPdf.Chiffre;
import ht.arca.plateforme.commun.pdf.RapportPdf.Colonne;
import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.domaine.MouvementReserve;
import ht.arca.plateforme.vehicules.domaine.TypeMouvementReserve;
import ht.arca.plateforme.vehicules.service.RapportVehicules.Conso;
import ht.arca.plateforme.vehicules.service.RapportVehicules.LigneService;
import ht.arca.plateforme.vehicules.service.RapportVehicules.LigneVehicule;
import ht.arca.plateforme.vehicules.service.RapportVehicules.Papier;
import ht.arca.plateforme.vehicules.service.RapportVehicules.Rapport;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Les deux rapports en PDF (Orelus, 30 déc. 2026) : l'un sur les véhicules (missions, coûts, entretien, papiers,
 * réparations), l'autre sur le carburant (gallons et montants, bons, réserve). Ils lisent le même calcul que l'écran.
 */
@Service
public class RapportsPdfVehicules {

    private static final DateTimeFormatter MOIS = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH);
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final RapportVehicules rapports;
    private final ReserveCarburantService reserve;
    private final Clock horloge;
    private final ZoneId fuseau;

    public RapportsPdfVehicules(RapportVehicules rapports, ReserveCarburantService reserve, Clock horloge,
                                @Value("${arca.fuseau-affichage}") String fuseau) {
        this.rapports = rapports;
        this.reserve = reserve;
        this.horloge = horloge;
        this.fuseau = ZoneId.of(fuseau);
    }

    /** Rapport des véhicules. */
    @Transactional(readOnly = true)
    public byte[] vehicules(LocalDate du, LocalDate au, FiltreRapport filtre) {
        Rapport r = rapports.rapport(du, au, filtre);
        List<LigneVehicule> v = r.parVehicule();
        try (RapportPdf pdf = new RapportPdf("Rapport des véhicules", precisions(r))) {
            pdf.chiffres(List.of(
                    new Chiffre(entier(v.size()), "Véhicules"),
                    new Chiffre(entier(v.stream().mapToInt(LigneVehicule::missions).sum()), "Missions terminées"),
                    new Chiffre(km(v.stream().mapToInt(LigneVehicule::kilometres).sum()), "Distance parcourue"),
                    new Chiffre(htg(somme(v, x -> x.cout().total())), "Coût total"),
                    new Chiffre(entier((int) r.services().stream().map(LigneService::vehiculeId).distinct().count()), "Véhicules qui demandent un service")));
            if (filtre.directionId() == null) {
                pdf.tableau("Par direction", List.of(texte("Direction", 4), nombre("Véhicules", 1.2f), nombre("Missions", 1.2f), nombre("Carburant", 2),
                                nombre("Entretien et pièces", 2), nombre("Coût total", 2)),
                        r.parDirection().stream().map(d -> List.of(d.libelle(), entier(d.vehicules()), entier(d.missions()), montant(d.cout().carburant()),
                                montant(d.cout().entretien().add(d.cout().pieces())), montant(d.cout().total()))).toList(),
                        null, "Aucun véhicule.");
            }
            pdf.tableau("Par véhicule", List.of(texte("Véhicule", 3.2f), texte("Affecté à", 2.7f), nombre("Missions", 1.2f), nombre("Distance", 1.5f),
                            nombre("Carburant", 1.8f), nombre("Entretien", 1.8f), nombre("Pièces", 1.7f), nombre("Papiers", 1.7f),
                            nombre("Accidents", 1.7f), nombre("Coût total", 1.9f)),
                    v.stream().map(x -> List.of(x.libelle(), vide(x.affectation()), entier(x.missions()), km(x.kilometres()), siDu(x.cout().carburant()),
                            siDu(x.cout().entretien()), siDu(x.cout().pieces()), siDu(x.cout().assurance().add(x.cout().papiers())),
                            siDu(x.cout().accidents()), montant(x.cout().total()))).toList(),
                    v.size() < 2 ? null : List.of("Total", "", entier(v.stream().mapToInt(LigneVehicule::missions).sum()),
                            km(v.stream().mapToInt(LigneVehicule::kilometres).sum()), montant(somme(v, x -> x.cout().carburant())),
                            montant(somme(v, x -> x.cout().entretien())), montant(somme(v, x -> x.cout().pieces())),
                            montant(somme(v, x -> x.cout().assurance().add(x.cout().papiers()))), montant(somme(v, x -> x.cout().accidents())),
                            montant(somme(v, x -> x.cout().total()))),
                    "Aucun véhicule.");
            pdf.note("Papiers : assurance, vignette et autres papiers payés pendant la période. Accidents : frais autres que la réparation.", false);
            BigDecimal rembourse = somme(v, x -> x.cout().rembourse());
            if (rembourse.signum() > 0) {
                pdf.note("L'assurance a remboursé " + htg(rembourse) + ", non déduits du coût total.", false);
            }
            pdf.tableau("Véhicules qui demandent un service, au " + jour(), List.of(texte("Véhicule", 3), texte("Service", 4),
                            texte("Prévu", 3), nombre("Compteur", 1.5f), texte("État", 1.3f)),
                    r.services().stream().map(s -> List.of(s.vehicule(), s.besoin(), prevu(s), km(s.kilometrageActuel()), ClasseurRapport.etat(s.etat()))).toList(),
                    null, "Aucun service à faire.");
            pdf.tableau("Papiers des véhicules, au " + jour(), List.of(texte("Véhicule", 3), texte("Assurance auto", 2), texte("Vignette", 2),
                            texte("Plaque d'immatriculation", 2), texte("Vitres teintées", 2)),
                    r.papiers().stream().map(p -> List.of(p.vehicule(), papier(p.assurance(), "Non enregistrée"), papier(p.vignette(), "Non enregistrée"),
                            papier(p.plaque(), "Non enregistrée"), papier(p.vitresTeintees(), ""))).toList(),
                    null, "Aucun véhicule.");
            pdf.tableau("Demandes de réparation", List.of(texte("Demandée le", 1.3f), texte("Véhicule", 2.6f), texte("Problème", 3.4f), texte("Garage", 2),
                            nombre("Devis", 1.5f), nombre("Coût réel", 1.5f), texte("État", 1.8f)),
                    r.reparations().stream().map(d -> List.of(Saisies.dateFr(d.date()), d.vehicule(), vide(d.probleme()), vide(d.garage()), montant(d.devis()),
                            montant(d.cout()), d.statut().getLibelle())).toList(),
                    null, "Aucune demande de réparation sur cette période.");
            pdf.tableau("Pièces usagées changées", List.of(texte("Date", 1.2f), texte("Véhicule", 2.8f), texte("Pièce", 3), nombre("Quantité", 1),
                            nombre("Compteur", 1.4f), texte("Fournisseur", 2.2f), nombre("Coût", 1.5f)),
                    r.pieces().stream().map(p -> List.of(Saisies.dateFr(p.date()), p.vehicule(), p.reference() == null ? p.piece() : p.piece() + "\n" + p.reference(),
                            entier(p.quantite()), km(p.kilometrage()), p.duStock() ? "Stock de l'ARCA" : vide(p.fournisseur()), montant(p.cout()))).toList(),
                    null, "Aucune pièce changée sur cette période.");
            return pdf.terminer();
        }
    }

    /** Rapport du carburant : véhicules et génératrices. */
    @Transactional(readOnly = true)
    public byte[] carburant(LocalDate du, LocalDate au, FiltreRapport filtre) {
        Rapport r = rapports.rapport(du, au, filtre);
        // Une direction ou un véhicule n'a pas de génératrice.
        boolean generatrices = r.filtres().isEmpty() || r.generatrices().bons() > 0;
        try (RapportPdf pdf = new RapportPdf("Rapport du carburant", precisions(r))) {
            List<Chiffre> chiffres = new ArrayList<>(List.of(new Chiffre(gal(r.total().gallons()), "Carburant au total"),
                    new Chiffre(htg(r.total().montant()), "Montant de " + entier(r.total().bons()) + " bons et pleins"),
                    new Chiffre(gal(r.vehicules().gallons()), "Véhicules, pour " + htg(r.vehicules().montant()))));
            if (generatrices) {
                chiffres.add(new Chiffre(gal(r.generatrices().gallons()), "Génératrices, pour " + htg(r.generatrices().montant())));
            }
            pdf.chiffres(chiffres);
            pdf.note("Les bons annulés ne comptent pas.", false);
            if (r.total().sansGallons() > 0) {
                pdf.note((r.total().sansGallons() > 1 ? r.total().sansGallons() + " bons n'ont pas encore leurs" : "1 bon n'a pas encore ses")
                        + " gallons : le total en gallons est donc incomplet.", true);
            }
            pdf.tableau("Par mois", List.of(texte("Mois", 2), nombre("Gallons véhicules", 1.6f), nombre("Montant véhicules", 1.8f), nombre("Gallons génératrices", 1.6f),
                            nombre("Montant génératrices", 1.8f), nombre("Gallons au total", 1.6f), nombre("Montant total", 1.8f)),
                    r.parMois().stream().map(m -> List.of(YearMonth.parse(m.mois()).format(MOIS), gallons(m.vehicules()), montant(m.vehicules().montant()),
                            gallons(m.generatrices()), montant(m.generatrices().montant()), gallons(m.total()), montant(m.total().montant()))).toList(),
                    r.parMois().size() < 2 ? null : List.of("Total", gallons(r.vehicules()), montant(r.vehicules().montant()), gallons(r.generatrices()),
                            montant(r.generatrices().montant()), gallons(r.total()), montant(r.total().montant())),
                    "");
            List<LigneVehicule> servis = r.parVehicule().stream().filter(v -> v.carburant().bons() > 0).toList();
            pdf.tableau("Par véhicule", List.of(texte("Véhicule", 3.2f), texte("Affecté à", 3), nombre("Bons et pleins", 1.2f), nombre("Gallons", 1.6f),
                            nombre("Montant", 1.8f), nombre("Distance", 1.5f), nombre("Consommation", 2)),
                    servis.stream().map(v -> List.of(v.libelle(), vide(v.affectation()), entier(v.carburant().bons()), gallons(v.carburant()),
                            montant(v.carburant().montant()), km(v.kilometres()), consommation(v))).toList(),
                    servis.size() < 2 ? null : ligneTotal(r.vehicules(), 2, 2),
                    "Aucun bon sur cette période.");
            if (filtre.directionId() == null) {
                pdf.tableau("Par direction", conso("Direction"),
                        r.parDirection().stream().filter(d -> d.carburant().bons() > 0).map(d -> ligne(d.libelle(), d.carburant())).toList(),
                        null, "Aucun bon sur cette période.");
            }
            pdf.tableau("Bons par direction et service, et pleins payés", List.of(texte("Direction ou service", 4), nombre("Montant reçu", 1.8f),
                            nombre("Remises au chauffeur", 1.5f), nombre("Gallons", 1.6f), nombre("Montant donné", 1.8f), nombre("Reste au " + jour(), 1.8f)),
                    r.parEntite().stream().map(e -> List.of(e.libelle(), e.directionId() == null || e.montantRecu() == null ? "" : montant(BigDecimal.valueOf(e.montantRecu())),
                            entier(e.donnes().bons()), gallons(e.donnes()), montant(e.donnes().montant()),
                            e.reste() == null ? "" : montant(BigDecimal.valueOf(e.reste())))).toList(),
                    null, "Aucun bon sur cette période.");
            if (!r.personnes().isEmpty()) {
                pdf.tableau("Bons remis à des personnes", List.of(texte("Nom", 4), nombre("Bons", 1), nombre("Montant", 2)),
                        r.personnes().stream().map(p -> List.of(p.nom(), entier(p.bonsRecus()), montant(BigDecimal.valueOf(p.montantRecu())))).toList(), null, "");
            }
            if (generatrices) {
                pdf.tableau("Par génératrice", conso("Génératrice"), r.parGeneratrice().stream().map(g -> ligne(g.libelle(), g.carburant())).toList(),
                        r.parGeneratrice().size() < 2 ? null : ligneTotal(r.generatrices(), 1, 0), "Aucun bon sur cette période.");
            }
            // La réserve sert tout le parc : elle ne se partage pas entre directions ou véhicules.
            if (filtre.directionId() == null && !filtre.viseDesVehicules()) {
                reserve(pdf, du, au, filtre.carburant());
            }
            pdf.tableau("Détail des bons et pleins", List.of(texte("Date", 1.3f), texte("Numéro", 1.7f), texte("Véhicule ou génératrice", 3), texte("Bons de", 2.6f),
                            texte("Carburant", 1.2f), nombre("Gallons", 1.3f), nombre("Montant", 1.6f), nombre("Compteur", 1.5f), texte("Retiré par", 2)),
                    r.bons().stream().map(b -> List.of(Saisies.dateFr(b.date()), vide(b.numero()), vide(b.beneficiaire()), vide(b.entite()), nom(b.carburant()),
                            gal(b.gallons()), montant(b.montant()), km(b.kilometrage()), vide(b.retirePar()))).toList(),
                    null, "Aucun bon sur cette période.");
            return pdf.terminer();
        }
    }

    /** Ce qui reste dans la réserve, puis les achats et les contrôles de la période ; rien si elle n'a jamais servi. */
    private void reserve(RapportPdf pdf, LocalDate du, LocalDate au, Carburant seul) {
        ReserveCarburantService.Situation s = reserve.situation(du, au);
        List<MouvementReserve> mouvements = s.mouvements().stream().filter(m -> seul == null || m.getCarburant() == seul).toList();
        List<ReserveCarburantService.Jauge> restes = s.restes().stream().filter(j -> seul == null || j.carburant() == seul).toList();
        if (mouvements.isEmpty() && restes.stream().allMatch(j -> j.gallons().signum() == 0)) {
            return;
        }
        pdf.tableau("Réserve de carburant : achats et contrôles", List.of(texte("Date", 1.2f), texte("Mouvement", 1.5f), texte("Carburant", 1.3f), nombre("Gallons", 1.5f),
                        nombre("Montant", 1.7f), texte("Fournisseur", 2.5f), texte("Facture", 1.8f)),
                mouvements.stream().map(m -> m.getType() == TypeMouvementReserve.ACHAT
                        ? List.of(Saisies.dateFr(m.getDate()), "Achat", nom(m.getCarburant()), gal(m.getGallons()), montant(m.getMontant()), vide(m.getFournisseur()), vide(m.getFacture()))
                        : List.of(Saisies.dateFr(m.getDate()), m.isAnormal() ? "Contrôle, écart anormal" : "Contrôle", nom(m.getCarburant()),
                                "écart de " + gal(m.getGallons()), montant(m.getMontant()), "", "")).toList(),
                null, "Aucun achat ni contrôle sur cette période.");
        pdf.note("Reste au " + jour() + " : " + restes.stream().map(j -> nom(j.carburant()) + ", " + gal(j.gallons()) + " (" + htg(j.montant()) + ")")
                .collect(Collectors.joining(" ; ")) + ".", false);
    }

    /** Date du jour : sur le papier, « aujourd'hui » ne voudrait plus rien dire. */
    private String jour() {
        return Saisies.dateFr(LocalDate.now(horloge.withZone(fuseau)));
    }

    /** Période, filtres et date d'établissement, sous le titre. */
    private List<String> precisions(Rapport r) {
        List<String> lignes = new ArrayList<>();
        lignes.add("Période du " + Saisies.dateFr(r.du()) + " au " + Saisies.dateFr(r.au()) + ". Établi le "
                + jour() + ". Montants en gourdes (HTG).");
        if (!r.filtres().isEmpty()) {
            lignes.add(r.filtres().stream().map(f -> f.nom() + " : " + f.valeur()).collect(Collectors.joining(" ; ")));
        }
        return lignes;
    }

    private static List<Colonne> conso(String premiere) {
        return List.of(texte(premiere, 4), nombre("Bons et pleins", 1.2f), nombre("Gallons", 1.6f), nombre("Montant", 1.8f));
    }

    private static List<String> ligne(String libelle, Conso c) {
        return List.of(libelle, entier(c.bons()), gallons(c), montant(c.montant()));
    }

    /** Total d'une consommation ; {@code avant} compte la colonne du mot « Total ». */
    private static List<String> ligneTotal(Conso c, int avant, int apres) {
        List<String> l = new ArrayList<>(List.of("Total"));
        for (int i = 1; i < avant; i++) {
            l.add("");
        }
        l.addAll(List.of(entier(c.bons()), gallons(c), montant(c.montant())));
        for (int i = 0; i < apres; i++) {
            l.add("");
        }
        return l;
    }

    /** Zéro serait faux quand aucun bon ne porte ses gallons. */
    private static String gallons(Conso c) {
        String g = c.sansGallons() == 0 || c.gallons().signum() > 0 ? gal(c.gallons()) : "";
        return c.sansGallons() == 0 ? g : (g + "\n" + c.sansGallons() + " sans gallons").strip();
    }

    private static String consommation(LigneVehicule v) {
        String c = v.kmParGallon() == null ? "" : format(v.kmParGallon(), "#,##0.##") + "\u00a0km/gal";
        return v.consommation() == null || !v.consommation().anormale() ? c
                : (c + "\nAnormale : " + v.consommation().ecart() + "\u00a0%").strip();
    }

    /** Quand un service est prévu : date, kilométrage, ou les deux. */
    private static String prevu(LigneService s) {
        return switch (s.etat()) {
            case AU_GARAGE -> "Entré le " + Saisies.dateFr(s.date());
            case SIGNALE -> "Signalé le " + Saisies.dateFr(s.date());
            default -> s.date() == null ? s.kilometrage() == null ? "" : "à " + km(s.kilometrage())
                    : Saisies.dateFr(s.date()) + (s.kilometrage() == null ? "" : " ou à " + km(s.kilometrage()));
        };
    }

    private static String papier(Papier p, String absent) {
        if (p == null) {
            return absent;
        }
        return Saisies.dateFr(p.expiration()) + switch (p.etat()) {
            case A_VENIR -> "";
            case PROCHE -> "\nProche";
            default -> "\nExpirée";
        };
    }

    private static String nom(Carburant c) {
        return c == Carburant.DIESEL ? "Diesel" : "Gazoline";
    }

    private static BigDecimal somme(List<LigneVehicule> lignes, Function<LigneVehicule, BigDecimal> montant) {
        return lignes.stream().map(montant).reduce(ZERO, BigDecimal::add);
    }

    private static String vide(String t) {
        return t == null ? "" : t;
    }

    private static String entier(int n) {
        return format(BigDecimal.valueOf(n), "#,##0");
    }

    private static String km(Integer n) {
        return n == null ? "" : entier(n) + "\u00a0km";
    }

    private static String gal(BigDecimal n) {
        return n == null ? "" : format(n, "#,##0.##") + "\u00a0gal";
    }

    /** Montant avec les centimes quand il y en a ; l'unité est dite sous le titre, pour garder les colonnes étroites. */
    private static String montant(BigDecimal n) {
        return n == null ? "" : format(n, n.stripTrailingZeros().scale() > 0 ? "#,##0.00" : "#,##0");
    }

    private static String htg(BigDecimal n) {
        return montant(n) + "\u00a0HTG";
    }

    /** Un poste sans dépense reste vide, pour que le tableau se lise mieux. */
    private static String siDu(BigDecimal n) {
        return n == null || n.signum() == 0 ? "" : montant(n);
    }

    /** Nombre à la française ; l'espace insécable garde le nombre et son unité ensemble. */
    private static String format(BigDecimal n, String modele) {
        DecimalFormatSymbols s = DecimalFormatSymbols.getInstance(Locale.FRENCH);
        s.setGroupingSeparator('\u00a0');
        DecimalFormat f = new DecimalFormat(modele, s);
        f.setRoundingMode(RoundingMode.HALF_UP);
        return f.format(n);
    }
}
