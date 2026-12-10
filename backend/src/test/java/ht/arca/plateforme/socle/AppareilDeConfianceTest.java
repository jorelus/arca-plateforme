package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import ht.arca.plateforme.commun.securite.Chiffreur;
import ht.arca.plateforme.commun.securite.Totp;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.AppareilsDeConfiance;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * « Se souvenir de cet appareil » (démo, choix d'Orelus du 10 déc.) : 7 jours sans le code de
 * double authentification sur ce navigateur ; le mot de passe reste toujours demandé.
 */
@TestPropertySource(properties = "arca.securite.appareil-confiance=7d")
class AppareilDeConfianceTest extends TestSocleBase {

    private static final String MDP = "MotDePasse-2026";

    @Autowired Chiffreur chiffreur;

    Utilisateur admin;
    String secret;

    @BeforeEach
    void preparer() {
        admin = administrateur();
        secret = Totp.nouveauSecret();
        admin.setTotpSecretChiffre(chiffreur.chiffrer(secret));
        admin.setTotpActif(true);
        admin = utilisateurs.save(admin);
    }

    private ResultActions connecter(MockHttpSession session, Utilisateur u, String mdp, Cookie appareil) throws Exception {
        var requete = post("/api/auth/connexion").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifiant\":\"" + u.getIdentifiant() + "\",\"motDePasse\":\"" + mdp + "\"}");
        return mvc.perform(appareil == null ? requete : requete.cookie(appareil));
    }

    private ResultActions saisirCode(MockHttpSession session, boolean seSouvenir) throws Exception {
        String code = Totp.code(secret, Totp.pas(horloge.instant()));
        return mvc.perform(post("/api/auth/totp/verification").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\",\"seSouvenir\":" + seSouvenir + "}"));
    }

    /** Première connexion avec la case cochée : renvoie le cookie posé. */
    private Cookie seSouvenir() throws Exception {
        MockHttpSession session = new MockHttpSession();
        connecter(session, admin, MDP, null)
                .andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"))
                .andExpect(jsonPath("$.appareilConfianceJours").value(7));
        var reponse = saisirCode(session, true).andExpect(jsonPath("$.connecte").value(true)).andReturn().getResponse();
        Cookie c = reponse.getCookie(AppareilsDeConfiance.COOKIE);
        assertThat(c).isNotNull();
        assertThat(c.isHttpOnly()).isTrue();
        assertThat(c.getPath()).isEqualTo("/api/auth");
        assertThat(c.getMaxAge()).isEqualTo((int) Duration.ofDays(7).toSeconds());
        return c;
    }

    @Test
    void leNavigateurReconnuNeDemandePlusLeCodeMaisToujoursLeMotDePasse() throws Exception {
        Cookie appareil = seSouvenir();
        horloge.avancer(Duration.ofMinutes(1));

        connecter(new MockHttpSession(), admin, MDP, appareil)
                .andExpect(jsonPath("$.connecte").value(true))
                .andExpect(jsonPath("$.etape").doesNotExist());
        long tracees = jdbc.sql("""
                SELECT count(*) FROM socle.journal_audit WHERE identifiant_saisi = ? AND action = 'CONNEXION'
                  AND resume LIKE '%appareil de confiance%'""").param(admin.getIdentifiant()).query(Long.class).single();
        assertThat(tracees).isEqualTo(1);

        connecter(new MockHttpSession(), admin, "Mauvais-2026", appareil)
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    void sansLaCaseAucunCookie() throws Exception {
        MockHttpSession session = new MockHttpSession();
        connecter(session, admin, MDP, null);
        assertThat(saisirCode(session, false).andReturn().getResponse().getCookie(AppareilsDeConfiance.COOKIE)).isNull();
    }

    @Test
    void leJetonNeVautQuePourCeCompteEtPendantSeptJours() throws Exception {
        Cookie appareil = seSouvenir();

        Utilisateur autre = administrateur();
        autre.setTotpSecretChiffre(chiffreur.chiffrer(Totp.nouveauSecret()));
        autre.setTotpActif(true);
        utilisateurs.save(autre);
        connecter(new MockHttpSession(), autre, MDP, appareil).andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"));

        connecter(new MockHttpSession(), admin, MDP, new Cookie(AppareilsDeConfiance.COOKIE, "altere"))
                .andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"));

        horloge.avancer(Duration.ofDays(7).plusMinutes(1));
        connecter(new MockHttpSession(), admin, MDP, appareil).andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"));
    }

    @Test
    void reinitialiserLaDoubleAuthentificationOuLeMotDePasseAnnuleLaConfiance() throws Exception {
        Cookie appareil = seSouvenir();
        // Nouvelle application d'authentification (téléphone perdu) : le jeton ne vaut plus.
        Utilisateur u = utilisateurs.findById(admin.getId()).orElseThrow();
        secret = Totp.nouveauSecret();
        u.setTotpSecretChiffre(chiffreur.chiffrer(secret));
        utilisateurs.save(u);
        connecter(new MockHttpSession(), admin, MDP, appareil).andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"));

        horloge.avancer(Duration.ofSeconds(30)); // un code ne sert qu'une fois
        Cookie nouveau = seSouvenir();
        u = utilisateurs.findById(admin.getId()).orElseThrow();
        u.setMotDePasseHash(encodeur.encode("Autre-2026-mdp"));
        utilisateurs.save(u);
        connecter(new MockHttpSession(), admin, "Autre-2026-mdp", nouveau)
                .andExpect(jsonPath("$.etape").value("TOTP_A_SAISIR"));
    }
}
