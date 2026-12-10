package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.securite.Authentifications;
import ht.arca.plateforme.socle.securite.UtilisateurConnecte;
import ht.arca.plateforme.socle.service.JournalAudit;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Mode « Voir comme cet agent » : l'administrateur voit la plateforme avec les droits de l'agent,
 * en lecture seule stricte, et tout est inscrit au journal à son nom.
 */
class ApercuTest extends TestStockBase {

    @Autowired JournalAudit audit;

    Utilisateur admin, demandeur;
    Magasin magasin;
    Article article;
    MockHttpSession session;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        admin = administrateur();
        demandeur = avecRole("dem", "DEMANDEUR_FOURNITURES", comptabilite);
        Utilisateur magasinier = avecRole("mag", "GESTIONNAIRE_STOCK", logistique);
        magasin = magasin(logistique);
        article = article(0);
        entrer(magasinier, magasin, article, 10);
        session = new MockHttpSession();
    }

    private ResultActions commencer(Utilisateur auteur, Utilisateur agent) throws Exception {
        return mvc.perform(post("/api/utilisateurs/" + agent.getId() + "/apercu").session(session)
                .with(en(auteur)).with(csrf()));
    }

    /** Requête dans la session (sans authentification de test) : c'est la session qui décide. */
    private ResultActions lire(String url) throws Exception {
        return mvc.perform(get(url).session(session));
    }

    private ResultActions ecrire(String url, Object corps) throws Exception {
        return mvc.perform(post(url).session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
    }

    private List<Map<String, Object>> journal(Utilisateur agent) {
        return jdbc.sql("""
                SELECT action, utilisateur_id, identifiant_saisi, resume FROM socle.journal_audit
                WHERE entite_type = 'utilisateur' AND entite_id = ? AND action IN ('DEBUT_APERCU', 'FIN_APERCU')
                ORDER BY id""").param(String.valueOf(agent.getId())).query().listOfRows();
    }

    @Test
    void lAdministrateurVoitCommeLAgentPuisRevientASonCompte() throws Exception {
        commencer(admin, demandeur)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.identifiant").value(demandeur.getIdentifiant()))
                .andExpect(jsonPath("$.apercuPar").value(admin.getIdentifiant()))
                .andExpect(jsonPath("$.utilisateur.permissions", hasItem("STOCK_DEMANDE_CREER")))
                .andExpect(jsonPath("$.utilisateur.permissions", not(hasItem("SOCLE_UTILISATEUR_GERER"))));

        // Mêmes menus et mêmes droits que l'agent : le catalogue oui, les comptes non.
        lire("/api/auth/session").andExpect(jsonPath("$.apercuPar").value(admin.getIdentifiant()));
        lire("/api/stock/articles").andExpect(status().isOk());
        lire("/api/utilisateurs").andExpect(status().isForbidden());

        // Strictement en lecture seule, même pour ce que l'agent a le droit de faire.
        long demandesAvant = jdbc.sql("SELECT count(*) FROM stock.demande WHERE demandeur_id = ?")
                .param(demandeur.getId()).query(Long.class).single();
        ecrire("/api/stock/demandes", Map.of("magasinId", magasin.getId(), "objet", "Essai",
                "lignes", List.of(Map.of("articleId", article.getId(), "quantite", 1))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APERCU_LECTURE_SEULE"));
        ecrire("/api/notifications/lues", Map.of()).andExpect(status().isForbidden());
        assertThat(jdbc.sql("SELECT count(*) FROM stock.demande WHERE demandeur_id = ?")
                .param(demandeur.getId()).query(Long.class).single()).isEqualTo(demandesAvant);

        // Les droits recalculés en cours de session restent ceux de l'agent, en aperçu.
        horloge.avancer(Duration.ofMinutes(10));
        lire("/api/auth/session").andExpect(jsonPath("$.apercuPar").value(admin.getIdentifiant()));
        horloge.reinitialiser();

        ecrire("/api/apercu/fin", Map.of())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.identifiant").value(admin.getIdentifiant()))
                .andExpect(jsonPath("$.apercuPar").doesNotExist());
        lire("/api/utilisateurs").andExpect(status().isOk());

        List<Map<String, Object>> lignes = journal(demandeur);
        assertThat(lignes).extracting(l -> l.get("action")).containsExactly("DEBUT_APERCU", "FIN_APERCU");
        assertThat(lignes).allSatisfy(l -> {
            assertThat(l.get("utilisateur_id")).isEqualTo(admin.getId());
            assertThat(l.get("identifiant_saisi")).isEqualTo(admin.getIdentifiant());
        });
    }

    @Test
    void lesConsultationsPendantLApercuSontAuNomDeLAdministrateur() {
        UtilisateurConnecte vue = droits.charger(demandeur)
                .avecApercu(new UtilisateurConnecte.Apercu(admin.getId(), admin.getIdentifiant(), Instant.now()));
        SecurityContextHolder.getContext().setAuthentication(Authentifications.pour(vue));
        try {
            audit.tracerConsultation(Module.SOCLE, "essai", 1, "Ouverture d'une fiche d'essai");
        } finally {
            SecurityContextHolder.clearContext();
        }
        Map<String, Object> ligne = jdbc.sql("""
                SELECT utilisateur_id, resume FROM socle.journal_audit
                WHERE identifiant_saisi = ? AND action = 'CONSULTATION_SENSIBLE' ORDER BY id DESC LIMIT 1""")
                .param(admin.getIdentifiant()).query().singleRow();
        assertThat(ligne.get("utilisateur_id")).isEqualTo(admin.getId());
        assertThat((String) ligne.get("resume")).contains("[aperçu comme « " + demandeur.getIdentifiant() + " »]");
    }

    @Test
    void laDeconnexionPendantLApercuTermineLApercuAuNomDeLAdministrateur() throws Exception {
        commencer(admin, demandeur).andExpect(status().isOk());
        mvc.perform(post("/api/auth/deconnexion").session(session).with(csrf())).andExpect(status().isNoContent());
        assertThat(journal(demandeur)).extracting(l -> l.get("action")).containsExactly("DEBUT_APERCU", "FIN_APERCU");
        assertThat(compterAudit(admin.getIdentifiant(), "DECONNEXION", "SUCCES")).isEqualTo(1);
        assertThat(compterAudit(demandeur.getIdentifiant(), "DECONNEXION", "SUCCES")).isZero();
    }

    @Test
    void conditionsPourEntrerDansLApercu() throws Exception {
        // Pas soi-même.
        commencer(admin, admin).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SOI_MEME"));
        // Pas un compte suspendu.
        jdbc.sql("UPDATE socle.utilisateur SET statut = 'SUSPENDU' WHERE id = ?").param(demandeur.getId()).update();
        commencer(admin, demandeur).andExpect(jsonPath("$.code").value("COMPTE_INACTIF"));
        jdbc.sql("UPDATE socle.utilisateur SET statut = 'ACTIF' WHERE id = ?").param(demandeur.getId()).update();
        // Réservé à qui gère les comptes : l'auditeur ne peut pas.
        Utilisateur auditeur = agent("audit", dg());
        attribuer(auditeur, "AUDITEUR_INTERNE", null, java.time.LocalDate.now().minusDays(1), null);
        commencer(auditeur, demandeur).andExpect(status().isForbidden());
        // Pas d'aperçu dans l'aperçu.
        commencer(admin, demandeur).andExpect(status().isOk());
        Utilisateur autre = avecRole("autre", "CHEF_SERVICE", comptabilite);
        mvc.perform(post("/api/utilisateurs/" + autre.getId() + "/apercu").session(session).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(journal(demandeur)).extracting(l -> l.get("action")).containsExactly("DEBUT_APERCU");
        assertThat(journal(autre)).isEmpty();
    }
}
