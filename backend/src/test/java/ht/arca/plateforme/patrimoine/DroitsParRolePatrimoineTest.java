package ht.arca.plateforme.patrimoine;

import static ht.arca.plateforme.socle.MatriceDroits.ligne;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import ht.arca.plateforme.socle.MatriceDroits;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Ce que chaque rôle peut faire dans le module Patrimoine et équipements, action par action.
 * D-25 : le service informatique gère le matériel informatique, la logistique le reste. La DG et
 * l'auditeur consultent ; l'administrateur n'a aucun droit métier. Chacun voit ses propres biens.
 */
class DroitsParRolePatrimoineTest extends TestPatrimoineBase {

    static final List<String> ROLES = List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE",
            "CHEF_SERVICE", "DIRECTEUR", "GESTIONNAIRE_STOCK", "GESTIONNAIRE_RH", "CHEF_SERVICE_RH", "DIRECTEUR_RH",
            "GESTIONNAIRE_PARC_INFORMATIQUE", "GESTIONNAIRE_PATRIMOINE");

    static final String TOUS = String.join(" ", ROLES);
    static final String INFO = "GESTIONNAIRE_PARC_INFORMATIQUE";
    static final String LOGI = "GESTIONNAIRE_PATRIMOINE";
    static final String LECTEURS = "DIRECTION_GENERALE AUDITEUR_INTERNE";

    static final List<MatriceDroits.Ligne> MATRICE = List.of(
            ligne("voir ses propres biens", TOUS),
            ligne("chercher dans l'inventaire", LECTEURS + " " + INFO + " " + LOGI),
            ligne("lister les catégories", LECTEURS + " " + INFO + " " + LOGI),
            ligne("ouvrir la fiche d'un ordinateur", LECTEURS + " " + INFO),
            ligne("ouvrir la fiche d'un meuble", LECTEURS + " " + LOGI),
            ligne("inscrire un ordinateur", INFO),
            ligne("inscrire un meuble", LOGI),
            ligne("modifier un ordinateur", INFO),
            ligne("affecter un ordinateur", INFO),
            ligne("affecter un meuble", LOGI),
            ligne("restituer un ordinateur", INFO),
            ligne("faire signer la réception d'un ordinateur", INFO),
            ligne("réformer un meuble", LOGI),
            ligne("créer une catégorie informatique", INFO),
            ligne("créer une catégorie de mobilier", LOGI),
            ligne("créer un lieu", INFO + " " + LOGI),
            ligne("chercher un agent à qui confier un bien", INFO + " " + LOGI),
            // Logiciels et licences (INF-03), échéances (INF-04)
            ligne("lister les licences", LECTEURS + " " + INFO),
            ligne("enregistrer un logiciel", INFO),
            ligne("enregistrer une licence", INFO),
            ligne("attribuer un poste de licence", INFO),
            ligne("voir les échéances", LECTEURS + " " + INFO + " " + LOGI),
            // Interventions (INF-05) et maintenances (INF-06)
            ligne("demander une intervention", TOUS),
            ligne("voir la file des interventions", INFO + " " + LOGI),
            ligne("enregistrer une maintenance sur un ordinateur", INFO),
            ligne("joindre la facture d'un ordinateur", INFO),
            ligne("joindre la facture d'un meuble", LOGI),
            ligne("voir les achats et leurs factures", LECTEURS + " " + INFO + " " + LOGI),
            // Import (INF-10) et étiquettes (INF-09)
            ligne("télécharger le modèle d'import", INFO + " " + LOGI),
            ligne("imprimer l'étiquette d'un meuble", LOGI),
            ligne("voir le code QR d'un ordinateur", LECTEURS + " " + INFO));

    static Stream<Arguments> cas() {
        return MatriceDroits.developper(ROLES, MATRICE);
    }

    long ordinateur;
    long meuble;
    long dossier;
    long logiciel;

    @BeforeEach
    void preparer() throws Exception {
        organigrammePatrimoine();
        ordinateur = creerBien(parcInfo, "INF");
        meuble = creerBien(patrimoine, "MOB");
        dossier = creerDossier(avecRole("rh", "DIRECTEUR_RH", null), comptabilite);
        logiciel = ((Number) com.jayway.jsonpath.JsonPath.read(envoyer(parcInfo, "/api/patrimoine/logiciels",
                Map.of("nom", "Logiciel " + System.nanoTime())).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long licence() throws Exception {
        return ((Number) com.jayway.jsonpath.JsonPath.read(envoyer(parcInfo, "/api/patrimoine/licences",
                Map.of("logicielId", logiciel, "type", "PERPETUELLE", "postes", 3)).andReturn().getResponse()
                .getContentAsString(), "$.id")).longValue();
    }

    @ParameterizedTest(name = "{1} · {0} · autorisé : {2}")
    @MethodSource("cas")
    void chaqueRoleNeFaitQueCeQuiLuiRevient(String action, String role, boolean autorise) throws Exception {
        MatriceDroits.verifier(faire(action, agentAvec(role)), action, role, autorise);
    }

    private Utilisateur agentAvec(String role) {
        Direction portee = switch (role) {
            case "CHEF_SERVICE", "GESTIONNAIRE_STOCK" -> comptabilite;
            case "DIRECTEUR" -> da;
            case INFO -> informatique;
            case LOGI -> logistique;
            default -> null;
        };
        Utilisateur u = agent(role.toLowerCase().replace('_', '-'), portee == null ? dg() : portee);
        attribuer(u, role, portee, LocalDate.now().minusDays(1), null);
        return u;
    }

    private ResultActions faire(String action, Utilisateur u) throws Exception {
        String code = "C" + (System.nanoTime() % 1000000);
        return switch (action) {
            case "voir ses propres biens" -> mvc.perform(get("/api/patrimoine/mes-biens").with(en(u)));
            case "chercher dans l'inventaire" -> mvc.perform(get("/api/patrimoine/biens").with(en(u)));
            case "lister les catégories" -> mvc.perform(get("/api/patrimoine/categories").with(en(u)));
            case "ouvrir la fiche d'un ordinateur" -> mvc.perform(get("/api/patrimoine/biens/" + ordinateur).with(en(u)));
            case "ouvrir la fiche d'un meuble" -> mvc.perform(get("/api/patrimoine/biens/" + meuble).with(en(u)));
            case "inscrire un ordinateur" -> envoyer(u, "/api/patrimoine/biens", saisieBien("INF"));
            case "inscrire un meuble" -> envoyer(u, "/api/patrimoine/biens", saisieBien("MOB"));
            case "modifier un ordinateur" -> remplacer(u, "/api/patrimoine/biens/" + ordinateur, saisieBien("INF"));
            case "affecter un ordinateur" -> envoyer(u, "/api/patrimoine/biens/" + ordinateur + "/affectations",
                    Map.of("type", "AGENT", "beneficiaireId", dossier));
            case "affecter un meuble" -> envoyer(u, "/api/patrimoine/biens/" + meuble + "/affectations",
                    Map.of("type", "DIRECTION", "beneficiaireId", comptabilite.getId()));
            case "restituer un ordinateur" -> envoyer(u, "/api/patrimoine/affectations/"
                    + affecterAgent(parcInfo, ordinateur, dossier) + "/restitution", Map.of());
            case "faire signer la réception d'un ordinateur" -> envoyer(u, "/api/receptions/affectations/"
                    + affecterAgent(parcInfo, ordinateur, dossier) + "/signature", Map.of("nom", "Marie Joseph", "image", dessin(true)));
            case "réformer un meuble" -> envoyer(u, "/api/patrimoine/biens/" + meuble + "/reforme",
                    Map.of("decision", "Note DA-2026-01"));
            case "créer une catégorie informatique" -> envoyer(u, "/api/patrimoine/categories",
                    Map.of("code", code, "libelle", "Imprimantes", "domaine", "INFORMATIQUE", "champsInformatiques", true));
            case "créer une catégorie de mobilier" -> envoyer(u, "/api/patrimoine/categories",
                    Map.of("code", code, "libelle", "Rangements", "domaine", "LOGISTIQUE"));
            case "créer un lieu" -> envoyer(u, "/api/patrimoine/lieux", Map.of("libelle", "Bureau " + code));
            case "chercher un agent à qui confier un bien" -> mvc.perform(get("/api/patrimoine/agents").with(en(u)));
            case "lister les licences" -> mvc.perform(get("/api/patrimoine/licences").with(en(u)));
            case "enregistrer un logiciel" -> envoyer(u, "/api/patrimoine/logiciels", Map.of("nom", "Antivirus " + code));
            case "enregistrer une licence" -> envoyer(u, "/api/patrimoine/licences",
                    Map.of("logicielId", logiciel, "type", "PERPETUELLE", "postes", 1));
            case "attribuer un poste de licence" -> envoyer(u, "/api/patrimoine/licences/" + licence() + "/postes",
                    Map.of("bienId", ordinateur));
            case "voir les échéances" -> mvc.perform(get("/api/patrimoine/echeances").with(en(u)));
            case "demander une intervention" -> envoyer(u, "/api/patrimoine/interventions",
                    Map.of("domaine", "LOGISTIQUE", "objet", "Climatiseur en panne"));
            case "voir la file des interventions" -> mvc.perform(get("/api/patrimoine/interventions").with(en(u)));
            case "enregistrer une maintenance sur un ordinateur" -> envoyer(u, "/api/patrimoine/biens/" + ordinateur
                    + "/maintenances", Map.of("nature", "PREVENTIVE", "description", "Nettoyage"));
            case "joindre la facture d'un ordinateur" -> mvc.perform(multipart("/api/patrimoine/biens/" + ordinateur + "/factures")
                    .file(new MockMultipartFile("fichier", "facture.pdf", "application/pdf", "%PDF".getBytes())).with(en(u)).with(csrf()));
            case "joindre la facture d'un meuble" -> mvc.perform(multipart("/api/patrimoine/biens/" + meuble + "/factures")
                    .file(new MockMultipartFile("fichier", "facture.pdf", "application/pdf", "%PDF".getBytes())).with(en(u)).with(csrf()));
            case "voir les achats et leurs factures" -> mvc.perform(get("/api/patrimoine/achats").with(en(u)));
            case "télécharger le modèle d'import" -> mvc.perform(get("/api/patrimoine/imports/modele").with(en(u)));
            case "imprimer l'étiquette d'un meuble" -> envoyer(u, "/api/patrimoine/etiquettes", Map.of("biens", List.of(meuble)));
            case "voir le code QR d'un ordinateur" -> mvc.perform(get("/api/patrimoine/biens/" + ordinateur + "/qr").with(en(u)));
            default -> throw new IllegalArgumentException(action);
        };
    }
}
