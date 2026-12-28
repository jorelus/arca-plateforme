package ht.arca.plateforme.patrimoine.service;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.patrimoine.depot.BienDepot;
import ht.arca.plateforme.patrimoine.depot.CategorieDepot;
import ht.arca.plateforme.patrimoine.depot.LieuDepot;
import ht.arca.plateforme.patrimoine.domaine.Bien;
import ht.arca.plateforme.patrimoine.domaine.Categorie;
import ht.arca.plateforme.patrimoine.domaine.Lieu;
import ht.arca.plateforme.patrimoine.domaine.TypeBeneficiaire;
import ht.arca.plateforme.rh.depot.AgentDepot;
import ht.arca.plateforme.rh.domaine.Agent;
import ht.arca.plateforme.rh.domaine.StatutAgent;
import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.service.CloisonnementService;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reprise des inventaires existants par import Excel (INF-10, D-23). Le fichier est d'abord vérifié
 * ligne par ligne ; s'il reste une seule erreur, rien n'est importé et le rapport dit quoi corriger.
 * Les numéros d'inventaire du fichier sont conservés (décision d'Orelus, 10 déc.) ; une ligne sans
 * numéro reçoit un numéro généré. Un lieu inconnu est créé ; un matricule fait affecter le bien à
 * l'agent.
 */
@Service
public class ImportInventaireService {

    static final int LIGNES_MAX = 5000;

    /** Colonnes reconnues, dans l'ordre du modèle ; l'en-tête se lit sans égard aux accents ni à la casse. */
    static final List<String> COLONNES = List.of("Numéro d'inventaire", "Catégorie", "Désignation", "Marque", "Modèle",
            "Numéro de série", "Date d'achat", "Fournisseur", "Valeur d'achat", "Fin de garantie", "Lieu",
            "Matricule de l'agent", "Observations", "Nom sur le réseau", "Adresse MAC", "Système d'exploitation",
            "Processeur", "Mémoire", "Stockage");

    /** Autres intitulés courants dans les inventaires existants. */
    static final Map<String, String> ALIAS = Map.ofEntries(
            Map.entry("N° d'inventaire", "Numéro d'inventaire"), Map.entry("No d'inventaire", "Numéro d'inventaire"),
            Map.entry("N° inventaire", "Numéro d'inventaire"), Map.entry("Numéro inventaire", "Numéro d'inventaire"),
            Map.entry("Code inventaire", "Numéro d'inventaire"), Map.entry("N° de série", "Numéro de série"),
            Map.entry("Numéro série", "Numéro de série"), Map.entry("Matricule", "Matricule de l'agent"),
            Map.entry("Emplacement", "Lieu"), Map.entry("Prix d'achat", "Valeur d'achat"),
            Map.entry("Valeur", "Valeur d'achat"), Map.entry("Garantie", "Fin de garantie"),
            Map.entry("Type", "Désignation"), Map.entry("Système", "Système d'exploitation"), Map.entry("RAM", "Mémoire"));

    private static final List<DateTimeFormatter> FORMATS_DATE = List.of(DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("d-M-uuuu"));

    private final BienService biens;
    private final BienDepot depotBiens;
    private final AffectationService affectations;
    private final CategorieDepot categories;
    private final LieuDepot lieux;
    private final AgentDepot agents;
    private final CloisonnementService cloisonnement;
    private final JournalAudit audit;
    private final Clock horloge;

    public ImportInventaireService(BienService biens, BienDepot depotBiens, AffectationService affectations,
                                   CategorieDepot categories, LieuDepot lieux, AgentDepot agents,
                                   CloisonnementService cloisonnement, JournalAudit audit, Clock horloge) {
        this.biens = biens;
        this.depotBiens = depotBiens;
        this.affectations = affectations;
        this.categories = categories;
        this.lieux = lieux;
        this.agents = agents;
        this.cloisonnement = cloisonnement;
        this.audit = audit;
        this.horloge = horloge;
    }

    public record Erreur(int ligne, String message) {
    }

    /** Résultat : lignes lues, biens créés (vide en simulation ou en cas d'erreur), erreurs par ligne. */
    public record Rapport(int lignes, boolean simulation, List<String> numerosCrees, int affectations,
                          List<Erreur> erreurs) {
    }

    private record Ligne(int numero, String numeroInventaire, Categorie categorie, BienService.Saisie saisie,
                         String lieu, Agent agent) {
    }

    /** Importe un inventaire Excel. Chaque ligne est vérifiée d'abord ; en simulation, rien n'est enregistré. */
    @Transactional
    public Rapport importer(InputStream fichier, boolean simulation) {
        exigerGestion();
        List<Map<String, Object>> brutes = lire(fichier);
        List<Erreur> erreurs = new ArrayList<>();
        List<Ligne> lignes = new ArrayList<>();
        Set<String> numerosDuFichier = new HashSet<>();
        for (int i = 0; i < brutes.size(); i++) {
            int n = i + 2; // ligne Excel (l'en-tête est la ligne 1)
            try {
                Ligne l = verifier(n, brutes.get(i));
                if (l.numeroInventaire() != null && !numerosDuFichier.add(l.numeroInventaire().toUpperCase(Locale.ROOT))) {
                    throw new ErreurMetier("NUMERO_EN_DOUBLE", "Le numéro « " + l.numeroInventaire() + " » figure deux fois dans le fichier.");
                }
                lignes.add(l);
            } catch (ErreurMetier e) {
                erreurs.add(new Erreur(n, e.getMessage()));
            }
        }
        if (simulation || !erreurs.isEmpty()) {
            return new Rapport(brutes.size(), simulation, List.of(), 0, erreurs);
        }
        List<String> crees = new ArrayList<>();
        int affectes = 0;
        for (Ligne l : lignes) {
            Long lieuId = l.lieu() == null ? null : lieu(l.lieu()).getId();
            BienService.Saisie s = l.saisie();
            Bien b = biens.creer(new BienService.Saisie(l.numeroInventaire(), l.categorie().getId(), s.designation(),
                    s.marque(), s.modele(), s.numeroSerie(), s.dateAchat(), s.fournisseur(), s.valeurAchat(),
                    s.finGarantie(), lieuId, null, s.observations(), s.nomReseau(), s.adresseMac(),
                    s.systemeExploitation(), s.processeur(), s.memoire(), s.stockage(), null));
            crees.add(b.getNumeroInventaire());
            if (l.agent() != null) {
                affectations.affecter(b.getId(), new AffectationService.Saisie(TypeBeneficiaire.AGENT, l.agent().getId(),
                        null, "Reprise de l'inventaire existant"));
                affectes++;
            }
        }
        audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                        "Import d'un inventaire Excel : " + crees.size() + " bien(s), " + affectes + " affectation(s)")
                .apres(Map.of("biens", crees.size(), "affectations", affectes)).construire());
        return new Rapport(brutes.size(), false, crees, affectes, List.of());
    }

    /** Fichier modèle à remplir : une feuille, la ligne d'en-tête et un exemple. */
    public byte[] modele() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            Sheet f = wb.createSheet("Inventaire");
            Row entete = f.createRow(0);
            for (int i = 0; i < COLONNES.size(); i++) {
                entete.createCell(i).setCellValue(COLONNES.get(i));
                f.setColumnWidth(i, 22 * 256);
            }
            Row exemple = f.createRow(1);
            String[] valeurs = {"INV-2019-0042", "INF", "Ordinateur portable", "Dell", "Latitude 5440", "ABC123XYZ",
                    "15/03/2024", "Informatique Plus", "85000", "15/03/2027", "Bureau 204", "", "Exemple à effacer",
                    "", "", "Windows 11", "Intel Core i5", "16 Go", "512 Go"};
            for (int i = 0; i < valeurs.length; i++) {
                exemple.createCell(i).setCellValue(valeurs[i]);
            }
            wb.write(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // Lecture -----------------------------------------------------------------------------------

    /** Lit la première feuille ; les colonnes sont reconnues à leur titre, quel que soit leur ordre. */
    private List<Map<String, Object>> lire(InputStream fichier) {
        try (Workbook wb = WorkbookFactory.create(fichier)) {
            Sheet f = wb.getSheetAt(0);
            Row entete = f.getRow(f.getFirstRowNum());
            if (entete == null) {
                throw new ErreurMetier("FICHIER_VIDE", "Le fichier est vide.");
            }
            Map<Integer, String> colonnes = new HashMap<>();
            Map<String, String> connues = new HashMap<>();
            COLONNES.forEach(c -> connues.put(cle(c), c));
            ALIAS.forEach((alias, c) -> connues.put(cle(alias), c));
            DataFormatter format = new DataFormatter(Locale.FRANCE);
            for (Cell c : entete) {
                String nom = connues.get(cle(format.formatCellValue(c)));
                if (nom != null) {
                    colonnes.put(c.getColumnIndex(), nom);
                }
            }
            if (!colonnes.containsValue("Désignation") || !colonnes.containsValue("Catégorie")) {
                throw new ErreurMetier("ENTETE_INVALIDE",
                        "La première ligne doit nommer les colonnes, au moins « Catégorie » et « Désignation ». Partez du modèle.");
            }
            List<Map<String, Object>> lignes = new ArrayList<>();
            for (int r = f.getFirstRowNum() + 1; r <= f.getLastRowNum(); r++) {
                Row row = f.getRow(r);
                Map<String, Object> valeurs = new LinkedHashMap<>();
                if (row != null) {
                    for (var e : colonnes.entrySet()) {
                        Object v = valeur(row.getCell(e.getKey()), format);
                        if (v != null) {
                            valeurs.put(e.getValue(), v);
                        }
                    }
                }
                if (valeurs.isEmpty()) {
                    continue;
                }
                if (lignes.size() >= LIGNES_MAX) {
                    throw new ErreurMetier("TROP_DE_LIGNES", LIGNES_MAX + " lignes au plus par fichier : coupez-le en plusieurs.");
                }
                lignes.add(valeurs);
            }
            if (lignes.isEmpty()) {
                throw new ErreurMetier("FICHIER_VIDE", "Aucune ligne à importer sous l'en-tête.");
            }
            return lignes;
        } catch (IOException | RuntimeException e) {
            if (e instanceof ErreurMetier em) {
                throw em;
            }
            throw new ErreurMetier("FICHIER_ILLISIBLE", "Fichier illisible : envoyez un classeur Excel (.xlsx ou .xls).");
        }
    }

    /** Valeur d'une cellule : date, nombre ou texte ; {@code null} si elle est vide. */
    private static Object valeur(Cell c, DataFormatter format) {
        if (c == null) {
            return null;
        }
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (t == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().toLocalDate();
        }
        if (t == CellType.NUMERIC) {
            return BigDecimal.valueOf(c.getNumericCellValue()).stripTrailingZeros();
        }
        String s = format.formatCellValue(c).trim();
        return s.isEmpty() ? null : s;
    }

    // Vérification ------------------------------------------------------------------------------

    /** Vérifie une ligne du fichier et la prépare pour l'enregistrement. */
    private Ligne verifier(int n, Map<String, Object> v) {
        String numero = texte(v, "Numéro d'inventaire");
        if (numero != null && depotBiens.numeroPris(numero)) {
            throw new ErreurMetier("NUMERO_PRIS", "Le numéro « " + numero + " » est déjà attribué à un bien (RG-21).");
        }
        String cat = texte(v, "Catégorie");
        if (cat == null) {
            throw new ErreurMetier("CATEGORIE_OBLIGATOIRE", "Catégorie manquante.");
        }
        Categorie c = categories.findByCode(cat.toUpperCase(Locale.ROOT))
                .or(() -> categories.findAll().stream().filter(x -> cle(x.getLibelle()).equals(cle(cat))).findFirst())
                .orElseThrow(() -> new ErreurMetier("CATEGORIE_INCONNUE", "Catégorie « " + cat + " » inconnue."));
        if (!c.isActif()) {
            throw new ErreurMetier("CATEGORIE_INACTIVE", "La catégorie « " + c.getLibelle() + " » n'est plus utilisée.");
        }
        if (cloisonnement.perimetre(PermissionsPatrimoine.gerer(c.getDomaine())).estVide()) {
            throw new ErreurMetier("DOMAINE_INTERDIT", "Vous ne gérez pas les biens de la catégorie « " + c.getLibelle() + " » (D-25).");
        }
        String designation = texte(v, "Désignation");
        if (designation == null) {
            throw new ErreurMetier("CHAMP_OBLIGATOIRE", "Désignation manquante.");
        }
        LocalDate achat = date(v, "Date d'achat");
        LocalDate garantie = date(v, "Fin de garantie");
        if (achat != null && achat.isAfter(LocalDate.now(horloge))) {
            throw new ErreurMetier("DATE_FUTURE", "La date d'achat est dans le futur.");
        }
        if (achat != null && garantie != null && garantie.isBefore(achat)) {
            throw new ErreurMetier("GARANTIE_INVALIDE", "La garantie finit avant l'achat.");
        }
        BigDecimal valeur = nombre(v, "Valeur d'achat");
        Agent agent = null;
        String matricule = texte(v, "Matricule de l'agent");
        if (matricule != null) {
            agent = agents.findByMatriculeIgnoreCase(matricule)
                    .orElseThrow(() -> new ErreurMetier("AGENT_INCONNU", "Aucun dossier RH au matricule « " + matricule + " »."));
            if (agent.getStatut() != StatutAgent.ACTIF) {
                throw new ErreurMetier("AGENT_EN_DEPART", "L'agent « " + matricule + " » quitte l'ARCA ou l'a quittée.");
            }
        }
        BienService.Saisie s = new BienService.Saisie(numero, c.getId(), limite(designation, 150, "Désignation"),
                limite(texte(v, "Marque"), 100, "Marque"), limite(texte(v, "Modèle"), 100, "Modèle"),
                limite(texte(v, "Numéro de série"), 100, "Numéro de série"), achat,
                limite(texte(v, "Fournisseur"), 150, "Fournisseur"), valeur, garantie, null, null,
                limite(texte(v, "Observations"), 500, "Observations"), limite(texte(v, "Nom sur le réseau"), 100, "Nom sur le réseau"),
                limite(texte(v, "Adresse MAC"), 30, "Adresse MAC"), limite(texte(v, "Système d'exploitation"), 100, "Système d'exploitation"),
                limite(texte(v, "Processeur"), 100, "Processeur"), limite(texte(v, "Mémoire"), 50, "Mémoire"),
                limite(texte(v, "Stockage"), 50, "Stockage"), null);
        if (numero != null && !numero.matches("[A-Za-z0-9][A-Za-z0-9 ./_-]{0,39}")) {
            throw new ErreurMetier("NUMERO_INVALIDE", "Numéro « " + numero + " » : lettres, chiffres, espaces et . / _ - (40 au plus).");
        }
        return new Ligne(n, numero, c, s, limite(texte(v, "Lieu"), 150, "Lieu"), agent);
    }

    /** Le lieu portant ce libellé, créé s'il n'existe pas encore. */
    private Lieu lieu(String libelle) {
        Optional<Lieu> l = lieux.findByLibelleIgnoreCase(libelle);
        return l.orElseGet(() -> {
            Lieu nouveau = lieux.save(new Lieu(libelle));
            audit.enregistrer(EvenementAudit.de(Module.PATRIMOINE, ActionAudit.CREATION,
                    "Création du lieu « " + libelle + " » à l'import").entite("lieu", nouveau.getId()).construire());
            return nouveau;
        });
    }

    /** Réservé à qui gère au moins un domaine du patrimoine. */
    private void exigerGestion() {
        if (cloisonnement.perimetre(PermissionsPatrimoine.INFORMATIQUE_GERER).estVide()
                && cloisonnement.perimetre(PermissionsPatrimoine.LOGISTIQUE_GERER).estVide()) {
            throw ErreurMetier.interdit("Réservé aux gestionnaires du patrimoine.");
        }
    }

    /** Texte d'une colonne ; {@code null} si elle est vide. */
    private static String texte(Map<String, Object> v, String col) {
        Object o = v.get(col);
        if (o == null) {
            return null;
        }
        String s = o instanceof BigDecimal b ? b.toPlainString() : o.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /** Refuse un texte trop long. */
    private static String limite(String s, int max, String champ) {
        if (s != null && s.length() > max) {
            throw new ErreurMetier("TEXTE_TROP_LONG", champ + " : " + max + " caractères au plus.");
        }
        return s;
    }

    /** Date d'une colonne, saisie comme date Excel ou comme texte. */
    private static LocalDate date(Map<String, Object> v, String col) {
        Object o = v.get(col);
        if (o == null || o instanceof LocalDate) {
            return (LocalDate) o;
        }
        String s = o.toString().trim();
        for (DateTimeFormatter f : FORMATS_DATE) {
            try {
                return LocalDate.parse(s, f);
            } catch (DateTimeParseException e) {
                // format suivant
            }
        }
        throw new ErreurMetier("DATE_INVALIDE", col + " : « " + s + " » n'est pas une date (jj/mm/aaaa).");
    }

    /** Nombre positif d'une colonne ; espaces et virgule décimale sont acceptés. */
    private static BigDecimal nombre(Map<String, Object> v, String col) {
        Object o = v.get(col);
        if (o == null || o instanceof BigDecimal) {
            BigDecimal b = (BigDecimal) o;
            if (b != null && b.signum() < 0) {
                throw new ErreurMetier("VALEUR_INVALIDE", col + " : négative.");
            }
            return b;
        }
        try {
            BigDecimal b = new BigDecimal(o.toString().replace(" ", "").replace(" ", "").replace(',', '.'));
            if (b.signum() < 0) {
                throw new ErreurMetier("VALEUR_INVALIDE", col + " : négative.");
            }
            return b;
        } catch (NumberFormatException e) {
            throw new ErreurMetier("VALEUR_INVALIDE", col + " : « " + o + " » n'est pas un nombre.");
        }
    }

    /** Clé de comparaison d'un en-tête : sans accents, sans ponctuation, en minuscules. */
    static String cle(String s) {
        if (s == null) {
            return "";
        }
        String sansAccents = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sansAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
