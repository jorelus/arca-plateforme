package ht.arca.plateforme.rh;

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
 * Ce que chaque rôle peut faire dans le module RH, action par action. RG-20 : seuls les
 * gestionnaires RH ouvrent le dossier d'un autre ; la DG, l'auditeur et l'administrateur n'y ont pas
 * accès. Chacun ouvre son propre dossier.
 */
class DroitsParRoleRhTest extends TestRhBase {

    static final List<String> ROLES = List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE",
            "CHEF_SERVICE", "DIRECTEUR", "GESTIONNAIRE_STOCK", "GESTIONNAIRE_RH");

    static final String TOUS = String.join(" ", ROLES);

    static final List<MatriceDroits.Ligne> MATRICE = List.of(
            ligne("consulter son propre dossier", TOUS),
            ligne("chercher dans les dossiers", "GESTIONNAIRE_RH"),
            ligne("ouvrir le dossier d'un autre agent", "GESTIONNAIRE_RH"),
            ligne("créer un dossier", "GESTIONNAIRE_RH"),
            ligne("modifier un dossier", "GESTIONNAIRE_RH"),
            ligne("relier un compte à un dossier", "GESTIONNAIRE_RH"),
            ligne("déposer une pièce", "GESTIONNAIRE_RH"),
            ligne("lister les pièces d'un autre agent", "GESTIONNAIRE_RH"),
            ligne("ouvrir un départ", "GESTIONNAIRE_RH"));

    static Stream<Arguments> cas() {
        return MatriceDroits.developper(ROLES, MATRICE);
    }

    Utilisateur gestionnaire;
    long dossier;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        gestionnaire = avecRole("rh", "GESTIONNAIRE_RH", null);
        dossier = creerDossier(gestionnaire, comptabilite);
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
            default -> null;
        };
        Utilisateur u = agent(role.toLowerCase().replace('_', '-'), portee == null ? dg() : portee);
        attribuer(u, role, portee, LocalDate.now().minusDays(1), null);
        return u;
    }

    private ResultActions faire(String action, Utilisateur u) throws Exception {
        return switch (action) {
            case "consulter son propre dossier" -> {
                long sien = creerDossier(gestionnaire, comptabilite);
                remplacer(gestionnaire, "/api/rh/agents/" + sien + "/compte", Map.of("utilisateurId", u.getId()));
                yield mvc.perform(get("/api/rh/agents/" + sien).with(en(u)));
            }
            case "chercher dans les dossiers" -> mvc.perform(get("/api/rh/agents").with(en(u)));
            case "ouvrir le dossier d'un autre agent" -> mvc.perform(get("/api/rh/agents/" + dossier).with(en(u)));
            case "créer un dossier" -> envoyer(u, "/api/rh/agents", saisieAgent(comptabilite));
            case "modifier un dossier" -> {
                Map<String, Object> s = saisieAgent(comptabilite);
                yield remplacer(u, "/api/rh/agents/" + dossier, s);
            }
            case "relier un compte à un dossier" -> remplacer(u, "/api/rh/agents/" + dossier + "/compte",
                    Map.of("utilisateurId", agent("cible", comptabilite).getId()));
            case "déposer une pièce" -> mvc.perform(multipart("/api/rh/agents/" + dossier + "/pieces")
                    .file(new MockMultipartFile("fichier", "cv.pdf", "application/pdf", "%PDF".getBytes()))
                    .param("categorie", "AUTRE").param("libelle", "CV").with(en(u)).with(csrf()));
            case "lister les pièces d'un autre agent" -> mvc.perform(get("/api/rh/agents/" + dossier + "/pieces").with(en(u)));
            case "ouvrir un départ" -> envoyer(u, "/api/rh/agents/" + creerDossier(gestionnaire, comptabilite) + "/depart",
                    Map.of("date", "2027-01-31", "motif", "DEMISSION"));
            default -> throw new IllegalArgumentException("Action sans requête : " + action);
        };
    }
}
