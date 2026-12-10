package ht.arca.plateforme.agrement;

import static ht.arca.plateforme.socle.MatriceDroits.ligne;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.MatriceDroits;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Ce que chaque rôle peut et ne peut pas faire dans le module Certificats, action par action.
 * Les rôles du module ont pour portée la direction en charge de l'agrément ; DG, auditeur et
 * administrateur, toute l'ARCA (consultation seulement). Le directeur, rôle d'un autre module,
 * n'a aucun accès. Voir {@link MatriceDroits}.
 */
class DroitsParRoleAgrementTest extends TestAgrementBase {

    static final List<String> ROLES = List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE",
            "AGENT_GUICHET_AGREMENT", "AGENT_CERTIFICATS", "RESPONSABLE_AGREMENT", "DIRECTEUR");

    static final String CONSULTATION =
            "ADMIN_PLATEFORME DIRECTION_GENERALE AUDITEUR_INTERNE AGENT_GUICHET_AGREMENT AGENT_CERTIFICATS RESPONSABLE_AGREMENT";
    static final String GESTION = "AGENT_CERTIFICATS RESPONSABLE_AGREMENT";

    static final List<MatriceDroits.Ligne> MATRICE = List.of(
            ligne("rechercher la disponibilité d'un nom", CONSULTATION),
            ligne("consulter le registre des compagnies", CONSULTATION),
            ligne("ouvrir la fiche d'une compagnie", CONSULTATION),
            ligne("enregistrer une compagnie approuvée", GESTION),
            ligne("générer un certificat", GESTION),
            ligne("réimprimer un certificat", GESTION),
            ligne("annuler un certificat", GESTION),
            ligne("consulter le registre des certificats", CONSULTATION),
            ligne("exporter le registre des certificats", "AUDITEUR_INTERNE " + GESTION),
            ligne("consulter les écarts SYSADEC", GESTION),
            ligne("consulter les publications vers le site web", GESTION),
            ligne("créer un type de compagnie", "RESPONSABLE_AGREMENT"),
            ligne("modifier le signataire et les paramètres", "RESPONSABLE_AGREMENT"));

    static Stream<Arguments> cas() {
        return MatriceDroits.developper(ROLES, MATRICE);
    }

    long compagnieId;

    @BeforeEach
    void preparer() throws Exception {
        jdbc.sql("UPDATE agrement.parametres SET signataire_nom = 'Prénom Nom', signataire_fonction = 'Directeur général', "
                + "format_numero = '{AAAA}-{NNNN}'").update();
        compagnieId = enregistrer("Caraïbe " + unique() + " Assurances", "ASSUREUR");
    }

    @ParameterizedTest(name = "{1} · {0} · autorisé : {2}")
    @MethodSource("cas")
    void chaqueRoleNeFaitQueCeQuiLuiRevient(String action, String role, boolean autorise) throws Exception {
        MatriceDroits.verifier(faire(action, agentAvec(role)), action, role, autorise);
    }

    /** Un agent neuf qui n'a que ce rôle, avec sa portée habituelle. */
    private Utilisateur agentAvec(String role) {
        Direction portee = switch (role) {
            case "AGENT_GUICHET_AGREMENT", "AGENT_CERTIFICATS", "RESPONSABLE_AGREMENT", "DIRECTEUR" -> dca;
            default -> null;
        };
        return avecRole(role.toLowerCase().replace('_', '-'), role, portee);
    }

    private ResultActions faire(String action, Utilisateur u) throws Exception {
        return switch (action) {
            case "rechercher la disponibilité d'un nom" ->
                    mvc.perform(get("/api/agrement/disponibilite").param("nom", "Horizon " + suffixe).with(en(u)));
            case "consulter le registre des compagnies" -> mvc.perform(get("/api/agrement/compagnies").with(en(u)));
            case "ouvrir la fiche d'une compagnie" -> mvc.perform(get("/api/agrement/compagnies/" + compagnieId).with(en(u)));
            case "enregistrer une compagnie approuvée" -> envoyer(u, "/api/agrement/compagnies", Map.of(
                    "compagnie", compagnie("Horizon " + unique() + " Courtage", "COURTIER"),
                    "approbation", approbation("DEC-H-" + suffixe)));
            case "générer un certificat" -> envoyer(u, "/api/agrement/certificats", Map.of("compagnieId", compagnieId));
            case "réimprimer un certificat" -> envoyer(u, "/api/agrement/certificats/" + certificat() + "/reimpression",
                    Map.of("motif", "Original abîmé"));
            case "annuler un certificat" -> envoyer(u, "/api/agrement/certificats/" + certificat() + "/annulation",
                    Map.of("motif", "Erreur de saisie"));
            case "consulter le registre des certificats" -> mvc.perform(get("/api/agrement/certificats").with(en(u)));
            case "exporter le registre des certificats" -> mvc.perform(get("/api/agrement/certificats/export").with(en(u)));
            case "consulter les écarts SYSADEC" -> mvc.perform(get("/api/agrement/sysadec/ecarts").with(en(u)));
            case "consulter les publications vers le site web" ->
                    mvc.perform(get("/api/agrement/site-web/publications").with(en(u)));
            case "créer un type de compagnie" -> envoyer(u, "/api/agrement/types", Map.of(
                    "code", "TYPE_" + unique(), "libelle", "Type d'essai " + unique()));
            case "modifier le signataire et les paramètres" -> {
                int version = jdbc.sql("SELECT version FROM agrement.parametres").query(Integer.class).single();
                yield remplacer(u, "/api/agrement/parametres", Map.of("signataireNom", "Prénom Nom",
                        "signataireFonction", "Directeur général", "seuilSimilarite", 0.5,
                        "formatNumero", "{AAAA}-{NNNN}", "version", version));
            }
            default -> throw new IllegalArgumentException("Action sans requête : " + action);
        };
    }

    /** Certificat généré par l'agent habilité de la base, pour réimprimer ou annuler. */
    private long certificat() throws Exception {
        String id = envoyer(agent, "/api/agrement/certificats", Map.of("compagnieId", compagnieId))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("X-Certificat-Id");
        return Long.parseLong(id);
    }

    /** Dix lettres au hasard : le registre n'est pas vidé entre deux tests, un nom ne doit pas revenir. */
    private static String unique() {
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            b.append((char) ('A' + r.nextInt(26)));
        }
        return b.toString();
    }
}
