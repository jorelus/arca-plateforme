package ht.arca.plateforme.vehicules.service;

import ht.arca.plateforme.vehicules.domaine.Carburant;
import ht.arca.plateforme.vehicules.service.RapportVehicules.Conso;
import ht.arca.plateforme.vehicules.service.RapportVehicules.Rapport;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Le rapport du parc en fichier Excel, une feuille par tableau et le détail des bons. */
final class ClasseurRapport {

    private static final String[] CONSO = {"Bons", "Gallons", "Montant (HTG)", "Bons sans gallons"};

    private final Workbook classeur = new XSSFWorkbook();
    private final CellStyle titre = classeur.createCellStyle();
    private final CellStyle date = classeur.createCellStyle();
    private final CellStyle nombre = classeur.createCellStyle();

    private ClasseurRapport() {
        Font gras = classeur.createFont();
        gras.setBold(true);
        titre.setFont(gras);
        date.setDataFormat(classeur.createDataFormat().getFormat("dd/mm/yyyy"));
        nombre.setDataFormat(classeur.createDataFormat().getFormat("#,##0.##"));
    }

    static byte[] de(Rapport r) {
        ClasseurRapport c = new ClasseurRapport();
        try (Workbook wb = c.classeur; ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            c.remplir(r);
            wb.write(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Remplit les feuilles du classeur, une par tableau du rapport. */
    private void remplir(Rapport r) {
        List<Object[]> resume = new ArrayList<>(List.of(ligne("Véhicules", r.vehicules()), ligne("Génératrices", r.generatrices()),
                ligne("Total", r.total())));
        if (!r.filtres().isEmpty()) {
            resume.add(new Object[0]);
            r.filtres().forEach(c -> resume.add(new Object[] {c.nom(), c.valeur()}));
        }
        feuille("Résumé", colonnes(new String[] {"Du " + Saisies.dateFr(r.du()) + " au " + Saisies.dateFr(r.au())}, CONSO), resume);
        feuille("Par direction", colonnes(new String[] {"Direction", "Véhicules", "Missions"}, CONSO, "Entretien et pièces (HTG)", "Coût total (HTG)"),
                r.parDirection().stream().map(d -> valeurs(new Object[] {d.libelle(), d.vehicules(), d.missions()}, d.carburant(),
                        d.cout().entretien().add(d.cout().pieces()), d.cout().total())).toList());
        feuille("Véhicules", colonnes(new String[] {"Véhicule", "Affecté à", "Missions", "Kilomètres"}, CONSO, "Entretien (HTG)", "Km par gallon", "Consommation"),
                r.parVehicule().stream().map(v -> valeurs(new Object[] {v.libelle(), v.affectation(), v.missions(), v.kilometres()},
                        v.carburant(), v.entretien(), v.kmParGallon(),
                        v.consommation() != null && v.consommation().anormale() ? "Anormale : " + v.consommation().ecart() + " %" : null)).toList());
        feuille("Coût total", new String[] {"Véhicule", "Carburant (HTG)", "Entretien (HTG)", "Pièces (HTG)", "Assurance (HTG)",
                        "Autres papiers (HTG)", "Frais d'accident (HTG)", "Coût total (HTG)", "Kilomètres", "Remboursé par l'assurance (HTG)"},
                r.parVehicule().stream().map(v -> new Object[] {v.libelle(), v.cout().carburant(), v.cout().entretien(), v.cout().pieces(),
                        v.cout().assurance(), v.cout().papiers(), v.cout().accidents(), v.cout().total(), v.kilometres(),
                        v.cout().rembourse()}).toList());
        feuille("Directions et services", colonnes(new String[] {"Direction ou service", "Bons reçus", "Montant reçu (HTG)"},
                        new String[] {"Remises au chauffeur", "Gallons", "Montant donné (HTG)", "Remises sans gallons"}, "Reste aujourd'hui (HTG)"),
                r.parEntite().stream().map(e -> valeurs(new Object[] {e.libelle(), e.bonsRecus(), e.montantRecu()}, e.donnes(), new Object[] {e.reste()}))
                        .toList());
        feuille("Personnes", new String[] {"Nom", "Bons reçus", "Montant reçu (HTG)"},
                r.personnes().stream().map(p -> new Object[] {p.nom(), p.bonsRecus(), p.montantRecu()}).toList());
        feuille("Génératrices", colonnes(new String[] {"Génératrice"}, CONSO),
                r.parGeneratrice().stream().map(g -> ligne(g.libelle(), g.carburant())).toList());
        feuille("Par mois", new String[] {"Mois", "Gallons véhicules", "Montant véhicules (HTG)", "Gallons génératrices",
                        "Montant génératrices (HTG)", "Gallons au total", "Montant total (HTG)", "Bons sans gallons"},
                r.parMois().stream().map(m -> new Object[] {m.mois(), m.vehicules().gallons(), m.vehicules().montant(),
                        m.generatrices().gallons(), m.generatrices().montant(), m.total().gallons(), m.total().montant(),
                        m.total().sansGallons()}).toList());
        feuille("À entretenir", new String[] {"Véhicule", "Service demandé", "État", "Date", "À (km)", "Compteur (km)"},
                r.services().stream().map(s -> new Object[] {s.vehicule(), s.besoin(), etat(s.etat()), s.date(), s.kilometrage(),
                        s.kilometrageActuel()}).toList());
        feuille("Papiers", new String[] {"Véhicule", "Assurance jusqu'au", "Vignette jusqu'au", "Plaque jusqu'au", "Vitres teintées jusqu'au"},
                r.papiers().stream().map(p -> new Object[] {p.vehicule(), expiration(p.assurance()), expiration(p.vignette()),
                        expiration(p.plaque()), expiration(p.vitresTeintees())}).toList());
        feuille("Réparations", new String[] {"Véhicule", "Demandée le", "Problème", "Demandée par", "État", "Garage", "Devis (HTG)", "Coût réel (HTG)"},
                r.reparations().stream().map(d -> new Object[] {d.vehicule(), d.date(), d.probleme(), d.demandeur(), d.statut().getLibelle(),
                        d.garage(), d.devis(), d.cout()}).toList());
        feuille("Pièces changées", new String[] {"Véhicule", "Date", "Pièce", "Quantité", "Compteur (km)", "Référence", "Fournisseur",
                        "Coût (HTG)"},
                r.pieces().stream().map(p -> new Object[] {p.vehicule(), p.date(), p.piece(), p.quantite(), p.kilometrage(),
                        p.reference(), p.duStock() ? "Stock de l'ARCA" : p.fournisseur(), p.cout()}).toList());
        feuille("Détail des bons", new String[] {"Numéro", "Date", "Véhicule ou génératrice", "Bons de", "Carburant", "Gallons",
                        "Montant (HTG)", "Compteur (km)", "Station", "Retiré par"},
                r.bons().stream().map(b -> new Object[] {b.numero(), b.date(), b.beneficiaire(), b.entite(),
                        b.carburant() == Carburant.DIESEL ? "Diesel" : "Gazoline",
                        b.gallons(), b.montant(), b.kilometrage(), b.station(), b.retirePar()}).toList());
    }

    private static LocalDate expiration(RapportVehicules.Papier p) {
        return p == null ? null : p.expiration();
    }

    /** État d'un entretien, en clair. */
    private static String etat(RapportVehicules.EtatService e) {
        return switch (e) {
            case AU_GARAGE -> "Au garage";
            case SIGNALE -> "Signalé";
            case DEPASSE -> "Dépassé";
            case PROCHE -> "Proche";
            case JAMAIS_FIXE -> "À fixer";
        };
    }

    /** Ajoute une feuille avec sa ligne de titres, qui reste visible au défilement. */
    private void feuille(String nom, String[] colonnes, List<Object[]> lignes) {
        Sheet f = classeur.createSheet(nom);
        ecrire(f.createRow(0), colonnes);
        f.getRow(0).forEach(c -> c.setCellStyle(titre));
        f.createFreezePane(0, 1);
        for (int i = 0; i < lignes.size(); i++) {
            ecrire(f.createRow(i + 1), lignes.get(i));
        }
        for (int i = 0; i < colonnes.length; i++) {
            f.setColumnWidth(i, (i == 0 ? 34 : 22) * 256);
        }
    }

    /** Écrit une ligne ; nombres et dates gardent leur type pour que le tableur puisse calculer. */
    private void ecrire(Row ligne, Object[] valeurs) {
        for (int i = 0; i < valeurs.length; i++) {
            if (valeurs[i] == null) {
                continue;
            }
            Cell c = ligne.createCell(i);
            switch (valeurs[i]) {
                case Number n -> {
                    c.setCellValue(n.doubleValue());
                    c.setCellStyle(nombre);
                }
                case LocalDate d -> {
                    c.setCellValue(d);
                    c.setCellStyle(date);
                }
                // Une chaîne reste du texte, même si elle commence par « = ».
                default -> c.setCellValue(valeurs[i].toString());
            }
        }
    }

    private static Object[] ligne(String libelle, Conso c) {
        return valeurs(new Object[] {libelle}, c);
    }

    /** Assemble une ligne : premières colonnes, consommation, puis dernières colonnes. */
    private static Object[] valeurs(Object[] debut, Conso c, Object... fin) {
        List<Object> v = new ArrayList<>(Arrays.asList(debut));
        v.addAll(Arrays.asList(c.bons(), c.gallons(), c.montant(), c.sansGallons()));
        v.addAll(Arrays.asList(fin));
        return v.toArray();
    }

    /** Assemble les titres dans le même ordre que les valeurs. */
    private static String[] colonnes(String[] debut, String[] conso, String... fin) {
        List<String> c = new ArrayList<>(List.of(debut));
        c.addAll(List.of(conso));
        c.addAll(List.of(fin));
        return c.toArray(String[]::new);
    }
}
