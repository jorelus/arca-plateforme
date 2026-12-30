package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Rapport du parc : gallons et montant par véhicule, par entité et par génératrice, sur une période. */
class RapportVehiculesTest extends TestVehiculesBase {

    String url;

    @BeforeEach
    void preparer() {
        organigrammeVehicules();
        url = "/api/vehicules/rapport?du=" + aujourdhui() + "&au=" + aujourdhui();
    }

    @Test
    void leRapportAdditionneGallonsEtMontantsEtSignaleLesBonsSansGallons() throws Exception {
        String avant = lire();
        long v = creerVehicule(10_000);
        long g = creerBien(patrimoine, "GEN");
        String jour = aujourdhui().toString();
        envoyer(parc, "/api/vehicules/parc/" + v + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId()));
        envoyer(parc, "/api/vehicules/dotations", Map.of("mois", jour.substring(0, 7), "directionId", autreDirection.getId(),
                "coupures", Map.of("1000", 5), "dateRemise", jour)).andExpect(status().isCreated());
        envoyer(parc, "/api/vehicules/dotations", Map.of("mois", jour.substring(0, 7), "membreConseil", "Membre " + v,
                "coupures", Map.of("5000", 2), "dateRemise", jour)).andExpect(status().isCreated());

        Map<String, Object> s = new HashMap<>(Map.of("vehiculeId", v, "directionId", autreDirection.getId(), "date", jour,
                "carburant", "DIESEL", "coupures", Map.of("1000", 2), "gallons", 3.5, "kilometrage", 10_120, "retirePar", "Jean"));
        envoyer(directeurDj, "/api/vehicules/bons", s).andExpect(status().isCreated());
        s.remove("gallons");
        s.put("kilometrage", 10_300);
        s.put("coupures", Map.of("1000", 1));
        long annule = id(envoyer(directeurDj, "/api/vehicules/bons", s).andExpect(status().isCreated()), "$.id");
        envoyer(directeurDj, "/api/vehicules/bons/" + annule + "/annulation", Map.of("texte", "Doublon")).andExpect(status().isOk());
        envoyer(directeurDj, "/api/vehicules/bons", s).andExpect(status().isCreated());
        envoyer(parc, "/api/vehicules/bons", Map.of("bienId", g, "date", jour, "carburant", "DIESEL", "gallons", 20, "montant", 13_500))
                .andExpect(status().isCreated());
        // Une correction du compteur n'est pas un trajet.
        envoyer(parc, "/api/vehicules/parc/" + v + "/correction-compteur", Map.of("kilometrage", 15_000, "motif", "Compteur changé"))
                .andExpect(status().is2xxSuccessful());

        String r = lire();
        String ligne = "$.parVehicule[?(@.id == " + v + ")]";
        assertThat(nombre(r, ligne + ".kilometres")).isEqualTo(300);
        assertThat(nombre(r, ligne + ".carburant.bons")).isEqualTo(2);
        assertThat(nombre(r, ligne + ".carburant.gallons")).isEqualTo(3.5);
        assertThat(nombre(r, ligne + ".carburant.montant")).isEqualTo(3000);
        assertThat(nombre(r, ligne + ".carburant.sansGallons")).isEqualTo(1);
        String entite = "$.parEntite[?(@.directionId == " + autreDirection.getId() + ")]";
        assertThat(nombre(r, entite + ".montantRecu")).isEqualTo(5000);
        assertThat(nombre(r, entite + ".donnes.montant")).isEqualTo(3000);
        assertThat(nombre(r, entite + ".reste")).isEqualTo(2000);
        assertThat(nombre(r, "$.personnes[?(@.nom == 'Membre " + v + "')].montantRecu")).isEqualTo(10_000);
        assertThat(nombre(r, "$.parGeneratrice[?(@.id == " + g + ")].carburant.gallons")).isEqualTo(20);
        assertThat(total(r, "montant") - total(avant, "montant")).isEqualTo(16_500);
        assertThat(total(r, "gallons") - total(avant, "gallons")).isEqualTo(23.5);
        assertThat(nombre(r, "$.parMois[*].total.montant")).isEqualTo(total(r, "montant"));
    }

    @Test
    void leRapportDonneLesDatesDExpirationDesPapiers() throws Exception {
        long v = creerVehicule(10_000);
        String url = "/api/vehicules/parc/" + v;
        envoyer(parc, url + "/documents", Map.of("type", "ASSURANCE", "dateEcheance", aujourdhui().minusYears(1).toString()))
                .andExpect(status().isCreated());
        envoyer(parc, url + "/documents", Map.of("type", "ASSURANCE", "dateEcheance", aujourdhui().plusYears(1).toString()))
                .andExpect(status().isCreated());
        envoyer(parc, url + "/documents", Map.of("type", "VIGNETTE", "dateEcheance", aujourdhui().minusDays(1).toString()))
                .andExpect(status().isCreated());
        envoyer(parc, url + "/documents", Map.of("type", "VITRES_TEINTEES", "dateEcheance", aujourdhui().plusDays(3).toString()))
                .andExpect(status().isCreated());

        String r = lire();
        String ligne = "$.papiers[?(@.vehiculeId == " + v + ")]";
        assertThat(texte(r, ligne + ".assurance.etat")).containsExactly("A_VENIR");
        assertThat(texte(r, ligne + ".vignette.etat")).containsExactly("DEPASSEE");
        assertThat(texte(r, ligne + ".vitresTeintees.etat")).containsExactly("PROCHE");
        assertThat(texte(r, ligne + ".plaque.etat")).isEmpty();
    }

    @Test
    void leRapportMontreLesVehiculesAEntretenirEtLesPiecesChangees() throws Exception {
        long v = creerVehicule(10_000);
        String jour = aujourdhui().toString();
        String fiche = "/api/vehicules/parc/" + v;
        String service = "$.services[?(@.vehiculeId == " + v + ")]";
        assertThat(texte(lire(), service + ".etat")).isEmpty();

        refuse(envoyer(parc, fiche + "/remplacements", Map.of("type", "AUTRE", "date", jour)), "CHAMP_OBLIGATOIRE");
        envoyer(parc, fiche + "/remplacements", Map.of("type", "FILTRE", "designation", "à huile", "date", jour, "cout", 1500,
                "kilometrage", 9_000, "prochainKilometrage", 10_000)).andExpect(status().isCreated());
        envoyer(parc, fiche + "/remplacements", Map.of("type", "BOUGIE", "quantite", 4, "date", jour, "cout", 2000))
                .andExpect(status().isCreated());
        String d = auGarage(v, Map.of("probleme", "Freins usés"), "Changer les freins");

        String r = lire();
        assertThat(texte(r, service + ".besoin")).containsExactly("Changer les freins", "Filtre (à huile) : à remplacer");
        assertThat(texte(r, service + ".etat")).containsExactly("AU_GARAGE", "DEPASSE");
        String piece = "$.pieces[?(@.vehiculeId == " + v + ")]";
        assertThat(texte(r, piece + ".piece")).containsExactlyInAnyOrder("Filtre (à huile)", "Bougie");
        assertThat(nombre(r, "$.pieces[?(@.vehiculeId == " + v + " && @.piece == 'Bougie')].quantite")).isEqualTo(4);

        envoyer(parc, d + "/retour", Map.of("dateFin", jour, "kilometrage", 10_010, "travaux", "Freins changés", "cout", 5000,
                "prochainKilometrage", 10_200)).andExpect(status().isOk());
        r = lire();
        String demande = "$.reparations[?(@.vehiculeId == " + v + ")]";
        assertThat(texte(r, demande + ".statut")).containsExactly("TERMINEE");
        assertThat(nombre(r, demande + ".devis")).isEqualTo(50_000);
        assertThat(nombre(r, demande + ".cout")).isEqualTo(5000);
        assertThat(texte(r, service + ".etat")).containsExactlyInAnyOrder("DEPASSE", "PROCHE");
        assertThat(nombre(r, "$.parVehicule[?(@.id == " + v + ")].entretien")).isEqualTo(8500);
    }

    @Test
    void leCoutTotalAdditionneChaqueDepenseUneSeuleFois() throws Exception {
        long v = creerVehicule(10_000);
        String jour = aujourdhui().toString();
        String fiche = "/api/vehicules/parc/" + v;
        envoyer(parc, "/api/vehicules/bons", Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "coupures", Map.of("1000", 2)))
                .andExpect(status().isCreated());
        envoyer(parc, fiche + "/remplacements", Map.of("type", "FILTRE", "date", jour, "cout", 1500)).andExpect(status().isCreated());
        // Payée l'an dernier : elle ne compte pas dans la période, mais dans son année.
        envoyer(parc, fiche + "/documents", Map.of("type", "ASSURANCE", "dateDebut", aujourdhui().minusYears(1).toString(), "dateEcheance", jour,
                "montant", 40_000)).andExpect(status().isCreated());
        envoyer(parc, fiche + "/documents", Map.of("type", "ASSURANCE", "dateDebut", jour, "dateEcheance",
                aujourdhui().plusYears(1).toString(), "montant", 50_000)).andExpect(status().isCreated());
        envoyer(parc, fiche + "/documents", Map.of("type", "VIGNETTE", "dateEcheance", aujourdhui().plusYears(1).toString(), "montant", 2500))
                .andExpect(status().isCreated());
        String i = "/api/vehicules/incidents/" + id(envoyer(parc, fiche + "/incidents", Map.of("type", "ACCIDENT", "date", jour,
                "circonstances", "Choc", "degats", "Phare")).andExpect(status().isCreated()), "$.id");
        remplacer(parc, i + "/suivi", Map.of("assurance", "DECLAREE", "declareeLe", jour, "indemnite", 9_000, "cout", 3_000))
                .andExpect(status().isOk());
        String d = auGarage(v, Map.of("probleme", "Phare", "incidentId", Long.parseLong(i.substring(i.lastIndexOf('/') + 1))), "Phare");
        envoyer(parc, d + "/retour", Map.of("dateFin", jour, "kilometrage", 10_010, "travaux", "Phare changé", "cout", 12_000,
                "pieces", List.of(Map.of("type", "AUTRE", "designation", "Phare avant", "quantite", 1))))
                .andExpect(status().isOk());

        String r = lire();
        String cout = "$.parVehicule[?(@.id == " + v + ")].cout";
        assertThat(nombre(r, cout + ".carburant")).isEqualTo(2000);
        assertThat(nombre(r, cout + ".entretien")).isEqualTo(12_000);
        assertThat(nombre(r, cout + ".pieces")).isEqualTo(1500);
        assertThat(nombre(r, cout + ".assurance")).isEqualTo(50_000);
        assertThat(nombre(r, cout + ".papiers")).isEqualTo(2500);
        assertThat(nombre(r, cout + ".accidents")).isEqualTo(3000);
        assertThat(nombre(r, cout + ".total")).isEqualTo(71_000);
        assertThat(nombre(r, cout + ".rembourse")).isEqualTo(9000);

        mvc.perform(get(fiche + "/couts").with(en(directeurDa))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].annee").value(aujourdhui().getYear())).andExpect(jsonPath("$[0].cout.total").value(71_000.0))
                .andExpect(jsonPath("$[1].cout.total").value(40_000.0));
        mvc.perform(get(fiche + "/couts").with(en(chef))).andExpect(status().isForbidden());
    }

    @Test
    void lesFiltresNeGardentQueCeQuiRevientALaSelection() throws Exception {
        String jour = aujourdhui().toString();
        Direction voisine = creerDirection("VOI", TypeDirection.DIRECTION, dg());
        long v = creerVehicule(10_000);
        envoyer(parc, "/api/vehicules/parc/" + v + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId()))
                .andExpect(status().is2xxSuccessful());
        long chauffeur = creerDossier(rh, voisine);
        // La base de test est gardée : un nom propre à ce test, pour ne pas reprendre les bons d'un homonyme.
        jdbc.sql("UPDATE rh.agent SET nom = ? WHERE id = ?").params("Chauffeur" + chauffeur, chauffeur).update();
        String nomChauffeur = jdbc.sql("SELECT prenom || ' ' || upper(nom) FROM rh.agent WHERE id = ?").params(chauffeur).query(String.class).single();
        long moto = id(envoyer(parc, "/api/vehicules/parc", avec(saisieVehicule(500), "type", "MOTO")).andExpect(status().isCreated()), "$.id");
        envoyer(parc, "/api/vehicules/parc/" + moto + "/affectation", Map.of("type", "AGENT", "agentId", chauffeur))
                .andExpect(status().is2xxSuccessful());
        long g = creerBien(patrimoine, "GEN");
        envoyer(parc, "/api/vehicules/bons", Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "coupures", Map.of("1000", 2),
                "gallons", 3, "kilometrage", 10_100)).andExpect(status().isCreated());
        envoyer(parc, "/api/vehicules/bons", Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "coupures", Map.of("500", 1),
                "gallons", 1, "kilometrage", 10_150, "retirePar", nomChauffeur)).andExpect(status().isCreated());
        envoyer(parc, "/api/vehicules/bons", Map.of("vehiculeId", moto, "date", jour, "carburant", "DIESEL", "coupures", Map.of("250", 1)))
                .andExpect(status().isCreated());
        envoyer(parc, "/api/vehicules/bons", Map.of("bienId", g, "date", jour, "carburant", "DIESEL", "gallons", 20, "montant", 13_500))
                .andExpect(status().isCreated());
        envoyer(parc, "/api/vehicules/parc/" + v + "/remplacements", Map.of("type", "FILTRE", "date", jour, "cout", 1500))
                .andExpect(status().isCreated());

        String direction = lire("&direction=" + autreDirection.getId());
        assertThat(total(direction, "montant")).isEqualTo(2500);
        assertThat(texte(direction, "$.parVehicule[*].libelle")).hasSize(1);
        assertThat(nombre(direction, "$.parVehicule[*].kilometres")).isEqualTo(150);
        assertThat(texte(direction, "$.filtres[*].valeur")).containsExactly(autreDirection.getLibelle());
        assertThat(texte(direction, "$.parGeneratrice[*].libelle")).isEmpty();
        assertThat(nombre(direction, "$.parDirection[*].cout.total")).isEqualTo(4000);
        assertThat(texte(direction, "$.pieces[*].piece")).containsExactly("Filtre");
        // Un véhicule confié à un agent compte pour l'entité de l'agent.
        String deLaVoisine = lire("&direction=" + voisine.getId());
        assertThat(total(deLaVoisine, "montant")).isEqualTo(250);
        // Le chauffeur a sa moto et le bon retiré à son nom pour un autre véhicule, sans les frais de celui-ci.
        String duChauffeur = lire("&chauffeur=" + chauffeur);
        assertThat(total(duChauffeur, "montant")).isEqualTo(750);
        assertThat(texte(duChauffeur, "$.pieces[*].piece")).isEmpty();
        assertThat(texte(lire("&type=MOTO&vehicule=" + v), "$.parVehicule[*].libelle")).isEmpty();
        assertThat(total(lire("&vehicule=" + v), "montant")).isEqualTo(2500);

        // Les directions s'additionnent sans doublon.
        String tout = lire();
        List<Number> montants = JsonPath.read(tout, "$.parDirection[*].carburant.montant");
        assertThat(montants.stream().mapToDouble(Number::doubleValue).sum())
                .isEqualTo(((Number) JsonPath.read(tout, "$.vehicules.montant")).doubleValue());
        mvc.perform(get("/api/vehicules/rapport/chauffeurs").with(en(directeurDa))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + chauffeur + ")]").isNotEmpty());
        mvc.perform(get("/api/vehicules/rapport/chauffeurs").with(en(chef))).andExpect(status().isForbidden());
        refuse(mvc.perform(get(url + "&vehicule=-1").with(en(parc))), "VEHICULE_INCONNU");

        byte[] fichier = mvc.perform(get(url.replace("rapport?", "rapport/excel?") + "&vehicule=" + v).with(en(parc)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(fichier))) {
            assertThat(wb.getSheet("Résumé").getRow(5).getCell(0).getStringCellValue()).isEqualTo("Véhicule");
            assertThat(wb.getSheet("Véhicules").getLastRowNum()).isEqualTo(1);
        }
    }

    private static Map<String, Object> avec(Map<String, Object> saisie, String cle, Object valeur) {
        saisie.put(cle, valeur);
        return saisie;
    }

    @Test
    void leFichierExcelReprendChaqueTableau() throws Exception {
        creerVehicule(500);
        byte[] fichier = mvc.perform(get(url.replace("rapport?", "rapport/excel?")).with(en(directeurDa))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(fichier))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(13);
            assertThat(wb.getSheet("Résumé").getRow(3).getCell(0).getStringCellValue()).isEqualTo("Total");
            assertThat(wb.getSheet("Véhicules").getLastRowNum()).isPositive();
        }
    }

    @Test
    void lesDeuxRapportsSeTelechargentEnPdf() throws Exception {
        long v = creerVehicule(500);
        String libelle = texte(lire("&vehicule=" + v), "$.papiers[*].vehicule").getFirst();
        String jour = aujourdhui().toString();
        envoyer(parc, "/api/vehicules/bons", Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "coupures", Map.of("1000", 2),
                "gallons", 3.5, "kilometrage", 620)).andExpect(status().isCreated());
        envoyer(parc, "/api/vehicules/reserve/achats", Map.of("date", jour, "carburant", "DIESEL", "gallons", 100, "montant", 65_000,
                "fournisseur", "Station\u202fNord")).andExpect(status().isCreated());

        String vehicules = pdf("vehicules", "&vehicule=" + v);
        assertThat(vehicules).contains("Rapport des véhicules", "Véhicule : ", libelle, "Papiers des véhicules", "120 km", "Non enregistrée", "Page 1 sur ");
        String carburant = pdf("carburant", "&vehicule=" + v);
        assertThat(carburant).contains("Rapport du carburant", libelle, "3,5 gal", "2 000 HTG", "Détail des bons et pleins");
        // La réserve sert tout le parc : elle ne paraît que dans le rapport entier.
        assertThat(carburant).doesNotContain("Réserve de carburant");
        assertThat(pdf("carburant", "")).contains("Réserve de carburant", "Station Nord", "65 000");

        for (String nom : List.of("vehicules", "carburant")) {
            mvc.perform(get(adressePdf(nom)).with(en(directeurDa))).andExpect(status().isOk());
            mvc.perform(get(adressePdf(nom)).with(en(chef))).andExpect(status().isForbidden());
            refuse(mvc.perform(get("/api/vehicules/rapport/" + nom + "/pdf?du=2026-12-31&au=2026-12-01").with(en(parc))), "DATES_INVALIDES");
        }
    }

    private String adressePdf(String nom) {
        return url.replace("rapport?", "rapport/" + nom + "/pdf?");
    }

    /** Texte d'un rapport en PDF ; les espaces insécables deviennent des espaces simples. */
    private String pdf(String nom, String filtres) throws Exception {
        byte[] fichier = mvc.perform(get(adressePdf(nom) + filtres).with(en(parc))).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf")).andReturn().getResponse().getContentAsByteArray();
        try (PDDocument doc = Loader.loadPDF(fichier)) {
            return new PDFTextStripper().getText(doc).replace('\u00a0', ' ');
        }
    }

    @Test
    void laPeriodeEtLesDroitsSontControles() throws Exception {
        refuse(mvc.perform(get("/api/vehicules/rapport?du=2026-12-31&au=2026-12-01").with(en(parc))), "DATES_INVALIDES");
        refuse(mvc.perform(get("/api/vehicules/rapport?du=2020-01-01&au=2026-12-01").with(en(parc))), "PERIODE_TROP_LONGUE");
        mvc.perform(get(url).with(en(directeurDj))).andExpect(status().isForbidden());
        mvc.perform(get(url.replace("rapport?", "rapport/excel?")).with(en(chef))).andExpect(status().isForbidden());
        mvc.perform(get(url).with(en(directeurDa))).andExpect(jsonPath("$.parMois.length()").value(1));
    }

    private String lire() throws Exception {
        return lire("");
    }

    private String lire(String filtres) throws Exception {
        return mvc.perform(get(url + filtres).with(en(parc))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static double total(String r, String champ) {
        return ((Number) JsonPath.read(r, "$.total." + champ)).doubleValue();
    }

    private static List<String> texte(String r, String chemin) {
        return JsonPath.read(r, chemin);
    }

    private static double nombre(String r, String chemin) {
        return ((List<Number>) JsonPath.read(r, chemin)).getFirst().doubleValue();
    }
}
