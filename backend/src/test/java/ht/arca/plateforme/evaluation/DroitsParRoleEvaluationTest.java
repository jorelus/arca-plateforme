package ht.arca.plateforme.evaluation;

import static ht.arca.plateforme.socle.MatriceDroits.ligne;

import ht.arca.plateforme.socle.MatriceDroits;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.ResultActions;

/** Ce que chaque rôle peut faire dans le module Évaluation, action par action. */
class DroitsParRoleEvaluationTest extends TestEvaluationBase {

    static final List<String> ROLES = List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE",
            "CHEF_SERVICE", "DIRECTEUR", "DGA", "GESTIONNAIRE_STOCK", "GESTIONNAIRE_RH", "CHEF_SERVICE_RH", "DIRECTEUR_RH");

    static final String TOUS = String.join(" ", ROLES);
    static final String LECTEURS = "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH";
    static final String ORGANISATEURS = "CHEF_SERVICE_RH DIRECTEUR_RH";

    static final List<MatriceDroits.Ligne> MATRICE = List.of(
            ligne("voir ses propres évaluations", TOUS),
            ligne("lister les questionnaires", LECTEURS),
            ligne("lister les campagnes", LECTEURS),
            ligne("suivre une campagne", LECTEURS),
            ligne("voir les alertes", LECTEURS),
            ligne("ouvrir l'évaluation d'un agent", LECTEURS),
            ligne("créer un questionnaire", ORGANISATEURS),
            ligne("créer une campagne", ORGANISATEURS),
            ligne("relancer une campagne", ORGANISATEURS),
            ligne("clore une campagne", ORGANISATEURS),
            ligne("chercher un évaluateur", ORGANISATEURS),
            ligne("désigner un évaluateur", ORGANISATEURS),
            ligne("supprimer une campagne en brouillon", "DIRECTEUR_RH"),
            ligne("répondre à la place de l'agent", ""),
            ligne("évaluer sans être désigné", ""));

    static Stream<Arguments> cas() {
        return MatriceDroits.developper(ROLES, MATRICE);
    }

    long campagne;
    long evaluation;

    @BeforeEach
    void preparer() throws Exception {
        personnel();
        campagne = campagneOuverte();
        evaluation = evaluationDe(dossierEmploye);
    }

    @ParameterizedTest(name = "{1} · {0} · autorisé : {2}")
    @MethodSource("cas")
    void chaqueRoleNeFaitQueCeQuiLuiRevient(String action, String role, boolean autorise) throws Exception {
        Direction portee = switch (role) {
            case "CHEF_SERVICE", "GESTIONNAIRE_STOCK" -> comptabilite;
            case "DIRECTEUR" -> da;
            default -> null;
        };
        MatriceDroits.verifier(faire(action, avecRole("role", role, portee)), action, role, autorise);
    }

    private ResultActions faire(String action, Utilisateur u) throws Exception {
        String base = "/api/evaluations";
        return switch (action) {
            case "voir ses propres évaluations" -> lire(u, "/mes-evaluations");
            case "lister les questionnaires" -> lire(u, "/questionnaires");
            case "lister les campagnes" -> lire(u, "/campagnes");
            case "suivre une campagne" -> lire(u, "/campagnes/" + campagne + "/suivi");
            case "voir les alertes" -> lire(u, "/alertes");
            case "ouvrir l'évaluation d'un agent" -> lire(u, "/" + evaluation);
            case "créer un questionnaire" -> envoyer(u, base + "/questionnaires", new HashMap<>(Map.of(
                    "intitule", "Q " + System.nanoTime(), "actif", true, "questions", List.of(Map.of("rubrique", "QUALITES",
                            "libelle", "Est ponctuel.", "type", "NOTE", "repondant", "SUPERIEUR", "obligatoire", true)))));
            case "créer une campagne" -> envoyer(u, base + "/campagnes", saisieCampagne());
            case "relancer une campagne" -> envoyer(u, base + "/campagnes/" + campagne + "/relance", Map.of());
            case "clore une campagne" -> envoyer(u, base + "/campagnes/" + campagne + "/cloture", Map.of());
            case "chercher un évaluateur" -> lire(u, "/evaluateurs");
            case "désigner un évaluateur" -> remplacer(u, base + "/" + evaluation + "/evaluateur",
                    Map.of("utilisateurId", directeur.getId()));
            case "supprimer une campagne en brouillon" -> retirer(u, "/campagnes/" + creerCampagne());
            case "répondre à la place de l'agent" -> repondre(u, evaluation, false);
            case "évaluer sans être désigné" -> remplacer(u, base + "/" + evaluation + "/evaluation",
                    saisieEvaluation(evaluation, 4, false));
            default -> throw new IllegalArgumentException(action);
        };
    }
}
