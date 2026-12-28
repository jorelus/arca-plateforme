package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.commun.securite.Totp;
import ht.arca.plateforme.socle.domaine.StatutUtilisateur;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Processus 4.2 « Connexion » et règles SOC-02, SOC-03, RG-03, D-18. */
class ConnexionTest extends TestSocleBase {

    private static final String MDP = "MotDePasse-2026";
    private final JsonMapper json = JsonMapper.builder().build();

    private ResultActions poster(MockHttpSession session, String url, String corps) throws Exception {
        return mvc.perform(post(url).session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private ResultActions connecter(MockHttpSession session, String identifiant, String mdp) throws Exception {
        return poster(session, "/api/auth/connexion",
                "{\"identifiant\":\"" + identifiant + "\",\"motDePasse\":\"" + mdp + "\"}");
    }

    @Test
    void connexionReussieAvecUnCompteOrdinaire() throws Exception {
        String id = identifiantUnique("agent");
        creerUtilisateur(id, MDP, false);
        MockHttpSession session = new MockHttpSession();

        connecter(session, id, MDP)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connecte").value(true))
                .andExpect(jsonPath("$.utilisateur.identifiant").value(id))
                .andExpect(jsonPath("$.dureeInactiviteMax").value(1800));

        mvc.perform(get("/api/auth/session").session(session))
                .andExpect(jsonPath("$.connecte").value(true));
        assertThat(compterAudit(id, "CONNEXION", "SUCCES")).isEqualTo(1);
    }

    @Test
    void identifiantInsensibleALaCasse() throws Exception {
        String id = identifiantUnique("casse");
        creerUtilisateur(id, MDP, false);
        connecter(new MockHttpSession(), id.toUpperCase(), MDP).andExpect(jsonPath("$.connecte").value(true));
    }

    @Test
    void mauvaisMotDePasseRefuseEtTrace() throws Exception {
        String id = identifiantUnique("faux");
        creerUtilisateur(id, MDP, false);

        connecter(new MockHttpSession(), id, "mauvais")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Identifiant ou mot de passe incorrect."));

        assertThat(compterAudit(id, "ECHEC_CONNEXION", "ECHEC")).isEqualTo(1);
    }

    @Test
    void identifiantInconnuMemeMessageQuUnMauvaisMotDePasse() throws Exception {
        String id = identifiantUnique("inconnu");
        connecter(new MockHttpSession(), id, MDP)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Identifiant ou mot de passe incorrect."));
        assertThat(compterAudit(id, "ECHEC_CONNEXION", "ECHEC")).isEqualTo(1);
    }

    @Test
    void verrouillageTemporaireApresCinqEchecs() throws Exception {
        String id = identifiantUnique("verrou");
        creerUtilisateur(id, MDP, false);
        for (int i = 0; i < 5; i++) {
            connecter(new MockHttpSession(), id, "mauvais").andExpect(status().isUnauthorized());
        }
        // Même le bon mot de passe est refusé pendant le verrouillage.
        connecter(new MockHttpSession(), id, MDP)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Compte verrouillé")));

        horloge.avancer(Duration.ofMinutes(16));
        connecter(new MockHttpSession(), id, MDP).andExpect(jsonPath("$.connecte").value(true));
    }

    @Test
    void compteSuspenduRefuse() throws Exception {
        String id = identifiantUnique("suspendu");
        Utilisateur u = creerUtilisateur(id, MDP, false);
        u.setStatut(StatutUtilisateur.SUSPENDU);
        utilisateurs.save(u);
        connecter(new MockHttpSession(), id, MDP).andExpect(status().isUnauthorized());
    }

    @Test
    void motDePasseProvisoireAChangerAvantToutAcces() throws Exception {
        String id = identifiantUnique("nouveau");
        creerUtilisateur(id, "Provisoire-123", true);
        MockHttpSession session = new MockHttpSession();

        connecter(session, id, "Provisoire-123")
                .andExpect(jsonPath("$.connecte").value(false))
                .andExpect(jsonPath("$.etape").value("MOT_DE_PASSE_A_CHANGER"));

        // RG-03 : aucun autre accès tant que le mot de passe provisoire n'est pas changé.
        mvc.perform(get("/api/quelque-chose").session(session)).andExpect(status().isUnauthorized());

        // Politique de mot de passe.
        poster(session, "/api/auth/mot-de-passe", "{\"nouveau\":\"Court12\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MDP_TROP_COURT"));
        // 8 caractères au moins (validé par Orelus).
        poster(session, "/api/auth/mot-de-passe", "{\"nouveau\":\"Provisoire-123\"}")
                .andExpect(jsonPath("$.code").value("MDP_IDENTIQUE"));

        poster(session, "/api/auth/mot-de-passe", "{\"nouveau\":\"Perso-26\"}")
                .andExpect(jsonPath("$.connecte").value(true));

        assertThat(utilisateurs.trouverParIdentifiant(id).orElseThrow().isDoitChangerMotDePasse()).isFalse();
        connecter(new MockHttpSession(), id, "Perso-26").andExpect(jsonPath("$.connecte").value(true));
    }

    @Test
    void changementVolontaireSansLeMotDePasseActuel() throws Exception {
        String id = identifiantUnique("volontaire");
        creerUtilisateur(id, MDP, false);
        MockHttpSession session = new MockHttpSession();
        connecter(session, id, MDP);

        // La politique et l'interdiction de reprendre le même mot de passe restent appliquées.
        poster(session, "/api/auth/mot-de-passe", "{\"nouveau\":\"Court12\"}")
                .andExpect(jsonPath("$.code").value("MDP_TROP_COURT"));
        poster(session, "/api/auth/mot-de-passe", "{\"nouveau\":\"" + MDP + "\"}")
                .andExpect(jsonPath("$.code").value("MDP_IDENTIQUE"));
        poster(session, "/api/auth/mot-de-passe", "{\"nouveau\":\"Nouveau-2026x\"}")
                .andExpect(status().isOk());

        // L'ancien ne sert plus, le nouveau ouvre la session.
        connecter(new MockHttpSession(), id, MDP).andExpect(status().isUnauthorized());
        connecter(new MockHttpSession(), id, "Nouveau-2026x").andExpect(jsonPath("$.connecte").value(true));
    }

    @Test
    void administrateurConfigurePuisSaisitLeCodeASixChiffres() throws Exception {
        String id = identifiantUnique("admin");
        Utilisateur u = creerUtilisateur(id, "Provisoire-123", true);
        attribuer(u, "ADMIN_PLATEFORME", null, LocalDate.now().minusDays(1), null);
        MockHttpSession session = new MockHttpSession();

        // Première connexion : mot de passe provisoire, puis enregistrement de l'application.
        connecter(session, id, "Provisoire-123").andExpect(jsonPath("$.etape").value("MOT_DE_PASSE_A_CHANGER"));
        poster(session, "/api/auth/mot-de-passe", "{\"nouveau\":\"Personnel-2026\"}")
                .andExpect(jsonPath("$.etape").value("TOTP_A_CONFIGURER"));

        MvcResult config = poster(session, "/api/auth/totp/configuration", "{}")
                .andExpect(jsonPath("$.uri").value(org.hamcrest.Matchers.startsWith("otpauth://totp/")))
                .andReturn();
        JsonNode corps = json.readTree(config.getResponse().getContentAsString());
        String secret = corps.get("secret").asString();
        // Écran rechargé : le même secret est renvoyé.
        poster(session, "/api/auth/totp/configuration", "{}").andExpect(jsonPath("$.secret").value(secret));

        poster(session, "/api/auth/totp/activation", "{\"code\":\"000000\"}")
                .andExpect(jsonPath("$.code").value("TOTP_INCORRECT"));
        String code = Totp.code(secret, Totp.pas(horloge.instant()));
        poster(session, "/api/auth/totp/activation", "{\"code\":\"" + code + "\"}")
                .andExpect(jsonPath("$.connecte").value(true))
                .andExpect(jsonPath("$.utilisateur.permissions").value(
                        org.hamcrest.Matchers.hasItem("SOCLE_UTILISATEUR_GERER")));

        Utilisateur enBase = utilisateurs.trouverParIdentifiant(id).orElseThrow();
        assertThat(enBase.isTotpActif()).isTrue();
        assertThat(enBase.getTotpSecretChiffre()).isNotEqualTo(secret);

        // Connexion suivante : le code est demandé, et un code déjà utilisé est refusé.
        MockHttpSession session2 = new MockHttpSession();
        connecter(session2, id, "Personnel-2026")
                .andExpect(jsonPath("$.connecte").value(false))
                .andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"));
        mvc.perform(get("/api/quelque-chose").session(session2)).andExpect(status().isUnauthorized());
        poster(session2, "/api/auth/totp/verification", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isUnauthorized());
        // Hors démo, la fonction « appareil de confiance » est désactivée : rien n'est proposé.
        mvc.perform(get("/api/auth/session").session(session2))
                .andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"))
                .andExpect(jsonPath("$.appareilConfianceJours").doesNotExist());

        horloge.avancer(Duration.ofSeconds(30));
        String codeSuivant = Totp.code(secret, Totp.pas(horloge.instant()));
        poster(session2, "/api/auth/totp/verification", "{\"code\":\"" + codeSuivant + "\"}")
                .andExpect(jsonPath("$.connecte").value(true));
    }

    @Test
    void etapeDeConnexionHorsSequenceRefusee() throws Exception {
        poster(new MockHttpSession(), "/api/auth/totp/verification", "{\"code\":\"123456\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIREE"));

        String id = identifiantUnique("sequence");
        creerUtilisateur(id, "Provisoire-123", true);
        MockHttpSession session = new MockHttpSession();
        connecter(session, id, "Provisoire-123");
        poster(session, "/api/auth/totp/configuration", "{}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ETAPE_INATTENDUE"));
    }

    @Test
    void deconnexionTraceeEtSessionFermee() throws Exception {
        String id = identifiantUnique("depart");
        creerUtilisateur(id, MDP, false);
        MockHttpSession session = new MockHttpSession();
        connecter(session, id, MDP);
        poster(session, "/api/auth/deconnexion", "").andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        assertThat(compterAudit(id, "DECONNEXION", "SUCCES")).isEqualTo(1);
    }

    @Test
    void requeteSansJetonCsrfRefusee() throws Exception {
        mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifiant\":\"x\",\"motDePasse\":\"y\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void roleEchuNeDonnePlusDeDroits() throws Exception {
        String id = identifiantUnique("interim");
        Utilisateur u = creerUtilisateur(id, MDP, false);
        LocalDate aujourdhui = LocalDate.now();
        attribuer(u, "AUDITEUR_INTERNE", null, aujourdhui.minusDays(10), aujourdhui.minusDays(1));
        attribuer(u, "DIRECTION_GENERALE", null, aujourdhui.minusDays(10), aujourdhui.plusDays(10));

        connecter(new MockHttpSession(), id, MDP)
                .andExpect(jsonPath("$.utilisateur.roles").value(org.hamcrest.Matchers.contains("DIRECTION_GENERALE")))
                .andExpect(jsonPath("$.utilisateur.permissions").value(
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("SOCLE_AUDIT_LIRE"))));
    }

    @Test
    void droitsRecalculesEnCoursDeSession() throws Exception {
        String id = identifiantUnique("recalcul");
        Utilisateur u = creerUtilisateur(id, MDP, false);
        MockHttpSession session = new MockHttpSession();
        connecter(session, id, MDP).andExpect(jsonPath("$.utilisateur.roles").isEmpty());

        attribuer(u, "AUDITEUR_INTERNE", null, LocalDate.now(), null);
        horloge.avancer(Duration.ofMinutes(6));
        mvc.perform(get("/api/auth/session").session(session))
                .andExpect(jsonPath("$.utilisateur.roles").value(org.hamcrest.Matchers.contains("AUDITEUR_INTERNE")));

        u = utilisateurs.findById(u.getId()).orElseThrow();
        u.setStatut(StatutUtilisateur.SUSPENDU);
        utilisateurs.save(u);
        horloge.avancer(Duration.ofMinutes(6));
        mvc.perform(get("/api/auth/session").session(session)).andExpect(jsonPath("$.connecte").value(false));
    }
}
