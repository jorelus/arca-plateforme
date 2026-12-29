package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Processus 4.1 et 4.3 ; SOC-01, SOC-05, SOC-07, SOC-08 ; RG-01, RG-04, RG-06 ; D-14. */
class ComptesTest extends TestSocleBase {

    Utilisateur admin;
    Direction daf;
    Direction dj;

    @BeforeEach
    void preparer() {
        admin = administrateur();
        daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        dj = creerDirection("DJ", TypeDirection.DIRECTION, dg());
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder r, Utilisateur auteur, String corps) throws Exception {
        return mvc.perform(r.with(en(auteur)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    /** Ouvre le compte d'un agent à partir de son dossier du personnel. */
    private ResultActions creerCompte(String identifiant, Direction d) throws Exception {
        long dossier = dossierSansCompte("Pierre", "Marie", d);
        return envoyer(post("/api/rh/comptes/agents/" + dossier), admin, "{\"identifiant\":\"%s\"}".formatted(identifiant));
    }

    private long idRole(String code) {
        return roles.findByCode(code).map(Role::getId).orElseThrow();
    }

    @Test
    void lAdministrateurCreeUnComptePuisLAgentChoisitSonMotDePasse() throws Exception {
        String id = identifiantUnique("mpierre");
        String reponse = creerCompte(id, daf)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.motDePasseProvisoire").isString())
                .andReturn().getResponse().getContentAsString();
        Utilisateur cree = utilisateurs.trouverParIdentifiant(id).orElseThrow();
        assertThat(cree.isDoitChangerMotDePasse()).isTrue();
        envoyer(post("/api/utilisateurs/" + cree.getId() + "/roles"), admin,
                "{\"roleId\":%d,\"directionId\":%d}".formatted(idRole("DIRECTION_GENERALE"), daf.getId()))
                .andExpect(status().isCreated());
        String provisoire = reponse.replaceAll(".*\"motDePasseProvisoire\":\"([^\"]+)\".*", "$1");

        // Le mot de passe provisoire n'est jamais écrit dans le journal.
        assertThat(jdbc.sql("SELECT count(*) FROM socle.journal_audit WHERE valeurs_apres::text LIKE ? OR resume LIKE ?")
                .params("%" + provisoire + "%", "%" + provisoire + "%").query(Long.class).single()).isZero();
        assertThat(compterAudit(admin.getIdentifiant(), "CREATION", "SUCCES")).isEqualTo(1);
        assertThat(compterAudit(admin.getIdentifiant(), "ATTRIBUTION_ROLE", "SUCCES")).isEqualTo(1);

        mvc.perform(post("/api/auth/connexion").session(new MockHttpSession()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifiant\":\"%s\",\"motDePasse\":\"%s\"}".formatted(id, provisoire)))
                .andExpect(jsonPath("$.etape").value("MOT_DE_PASSE_A_CHANGER"));
    }

    @Test
    void identifiantDejaPrisOuInvalide() throws Exception {
        String id = identifiantUnique("double");
        creerCompte(id, daf).andExpect(status().isCreated());
        creerCompte(id.toUpperCase(), daf).andExpect(jsonPath("$.code").value("IDENTIFIANT_PRIS"));
        creerCompte("jean pierre", daf).andExpect(jsonPath("$.code").value("IDENTIFIANT_INVALIDE"));
    }

    @Test
    void unAgentSansDroitNePeutNiCreerNiAttribuer() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("agent"), "MotDePasse-2026", false);
        envoyer(post("/api/utilisateurs"), agent, "{\"nom\":\"a\",\"prenom\":\"b\",\"directionId\":1}")
                .andExpect(status().isForbidden());
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles"), agent,
                "{\"roleId\":%d}".formatted(idRole("ADMIN_PLATEFORME")))
                .andExpect(status().isForbidden());
    }

    @Test
    void laListeDesComptesEstCloisonneeParDirection() throws Exception {
        Utilisateur aDaf = creerUtilisateur(identifiantUnique("daf"), "MotDePasse-2026", false);
        aDaf.setDirection(daf);
        utilisateurs.save(aDaf);
        Utilisateur aDj = creerUtilisateur(identifiantUnique("dj"), "MotDePasse-2026", false);
        aDj.setDirection(dj);
        utilisateurs.save(aDj);

        // Un lecteur des comptes limité à la DAF (rôle créé pour le test).
        Utilisateur lecteur = creerUtilisateur(identifiantUnique("lect"), "MotDePasse-2026", false);
        Role role = roles.findByCode("AUDITEUR_INTERNE").orElseThrow();
        attribuer(lecteur, role.getCode(), daf, LocalDate.now(), null);

        mvc.perform(get("/api/utilisateurs").param("taille", "100").with(en(lecteur)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elements[*].identifiant").value(hasItem(aDaf.getIdentifiant())))
                .andExpect(jsonPath("$.elements[*].identifiant").value(not(hasItem(aDj.getIdentifiant()))))
                .andExpect(jsonPath("$.elements[*].directionId").value(everyItem(org.hamcrest.Matchers.is(daf.getId().intValue()))));
        // Fiche hors périmètre : « introuvable », sans révéler son existence.
        mvc.perform(get("/api/utilisateurs/" + aDj.getId()).with(en(lecteur))).andExpect(status().isNotFound());
        mvc.perform(get("/api/utilisateurs/" + aDaf.getId()).with(en(lecteur))).andExpect(status().isOk());
    }

    @Test
    void attributionAvecPorteeEtPeriodeSansChevauchement() throws Exception {
        Utilisateur agent = avecDossier(creerUtilisateur(identifiantUnique("interim"), "MotDePasse-2026", false));
        String corps = """
                {"roleId":%d,"directionId":%d,"dateDebut":"%s","dateFin":"%s","motif":"Intérim du directeur"}"""
                .formatted(idRole("DIRECTION_GENERALE"), daf.getId(), LocalDate.now(), LocalDate.now().plusDays(30));
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles"), admin, corps)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.directionLibelle").value(daf.getLibelle()));
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles"), admin, corps)
                .andExpect(jsonPath("$.code").value("CHEVAUCHEMENT"));
    }

    @Test
    void retraitImmediatConserveLHistorique() throws Exception {
        Utilisateur agent = avecDossier(creerUtilisateur(identifiantUnique("retrait"), "MotDePasse-2026", false));
        AttributionRole a = attribuer(agent, "AUDITEUR_INTERNE", null, LocalDate.now(), null);

        envoyer(post("/api/utilisateurs/%d/roles/%d/retrait".formatted(agent.getId(), a.getId())), admin,
                "{\"motif\":\"Fin de mission\"}")
                .andExpect(jsonPath("$.retiree").value(true));
        assertThat(droits.attributionsActives(agent.getId())).isEmpty();
        mvc.perform(get("/api/utilisateurs/" + agent.getId()).with(en(admin)))
                .andExpect(jsonPath("$.roles[0].retiree").value(true));
        assertThat(compterAudit(admin.getIdentifiant(), "RETRAIT_ROLE", "SUCCES")).isEqualTo(1);
        // Le même rôle peut être redonné ensuite (une attribution retirée ne compte plus dans RG-04).
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles"), admin,
                "{\"roleId\":%d}".formatted(idRole("AUDITEUR_INTERNE"))).andExpect(status().isCreated());
    }

    @Test
    void mutationTracee() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("mute"), "MotDePasse-2026", false);
        agent.setDirection(daf);
        agent = utilisateurs.save(agent);
        envoyer(put("/api/utilisateurs/" + agent.getId()), admin, """
                {"nom":"Testeur","prenom":"Jean","directionId":%d,"version":%d}""".formatted(dj.getId(), agent.getVersion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.directionId").value(dj.getId()));
        assertThat(jdbc.sql("SELECT resume FROM socle.journal_audit WHERE entite_type = 'utilisateur' AND entite_id = ? AND action = 'MODIFICATION'")
                .param(String.valueOf(agent.getId())).query(String.class).single()).startsWith("Mutation");
    }

    @Test
    void lesRolesDUnAgentMuteRestentARevoirJusquaLaConfirmation() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("revue"), "MotDePasse-2026", false);
        agent.setDirection(daf);
        agent = utilisateurs.save(agent);
        attribuer(agent, "AUDITEUR_INTERNE", daf, java.time.LocalDate.now().minusDays(1), null);
        Utilisateur autreAdmin = administrateur();
        String url = "/api/utilisateurs/" + agent.getId();
        envoyer(put(url), admin, """
                {"nom":"Testeur","prenom":"Jean","directionId":%d,"version":%d}""".formatted(dj.getId(), agent.getVersion()))
                .andExpect(status().isOk());

        // Le rôle n'a pas bougé ; l'autre administrateur est prévenu, pas l'auteur de la mutation.
        mvc.perform(get(url).with(en(admin)))
                .andExpect(jsonPath("$.roles[0].retiree").value(false))
                .andExpect(jsonPath("$.revue.ancienneDirection").value(daf.getLibelle()));
        assertThat(avisDeRevue(autreAdmin, agent)).isEqualTo(1);
        assertThat(avisDeRevue(admin, agent)).isZero();
        assertThat(aRevoir(agent)).isTrue();

        // Personne ne confirme ses propres rôles, et il faut le droit de les attribuer.
        envoyer(post(url + "/roles/revue"), agent, "{}").andExpect(status().isForbidden());
        envoyer(post(url + "/roles/revue"), admin, "{}").andExpect(status().isOk());
        assertThat(aRevoir(agent)).isFalse();
        mvc.perform(get(url).with(en(admin)))
                .andExpect(jsonPath("$.revue").isEmpty())
                .andExpect(jsonPath("$.roles[0].retiree").value(false));
    }

    @Test
    void laRevueTombeAvecLeDernierRoleEtNeConcernePasUnAgentSansRole() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("sansrole"), "MotDePasse-2026", false);
        agent.setDirection(daf);
        agent = utilisateurs.save(agent);
        muter(agent, dj);
        assertThat(aRevoir(agent)).isFalse();

        Long role = attribuer(agent, "AUDITEUR_INTERNE", dj, java.time.LocalDate.now().minusDays(1), null).getId();
        muter(agent, daf);
        assertThat(aRevoir(agent)).isTrue();
        // Retour dans l'entité que son rôle couvre avant la revue : la demande déjà ouverte reste.
        muter(agent, dj);
        assertThat(aRevoir(agent)).isTrue();
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles/" + role + "/retrait"), admin, "{}")
                .andExpect(status().isOk());
        assertThat(aRevoir(agent)).isFalse();
    }

    @Test
    void laDesactivationRetireLesRoles() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("parti"), "MotDePasse-2026", false);
        attribuer(agent, "AUDITEUR_INTERNE", null, java.time.LocalDate.now().minusDays(1), null);
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/statut"), admin, "{\"statut\":\"DESACTIVE\"}")
                .andExpect(status().isOk());
        mvc.perform(get("/api/utilisateurs/" + agent.getId()).with(en(admin)))
                .andExpect(jsonPath("$.roles[0].retiree").value(true));
        assertThat(compterAudit(admin.getIdentifiant(), "RETRAIT_ROLE", "SUCCES")).isEqualTo(1);
    }

    private void muter(Utilisateur agent, ht.arca.plateforme.socle.domaine.Direction vers) throws Exception {
        envoyer(put("/api/utilisateurs/" + agent.getId()), admin, """
                {"nom":"Testeur","prenom":"Jean","directionId":%d,"version":%d}""".formatted(vers.getId(),
                utilisateurs.findById(agent.getId()).orElseThrow().getVersion())).andExpect(status().isOk());
    }

    private boolean aRevoir(Utilisateur u) {
        return utilisateurs.findById(u.getId()).orElseThrow().getRolesARevoirDepuis() != null;
    }

    private long avisDeRevue(Utilisateur destinataire, Utilisateur concerne) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'ROLES_A_REVOIR' AND lien = ?")
                .params(destinataire.getId(), "/administration/comptes/" + concerne.getId()).query(Long.class).single();
    }

    @Test
    void suspensionReactivationEtDesactivationDefinitive() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("statut"), "MotDePasse-2026", false);
        String url = "/api/utilisateurs/" + agent.getId() + "/statut";
        envoyer(post(url), admin, "{\"statut\":\"SUSPENDU\"}").andExpect(jsonPath("$.statut").value("SUSPENDU"));
        envoyer(post(url), admin, "{\"statut\":\"ACTIF\"}").andExpect(jsonPath("$.statut").value("ACTIF"));
        envoyer(post(url), admin, "{\"statut\":\"DESACTIVE\",\"motif\":\"Départ\"}").andExpect(jsonPath("$.statut").value("DESACTIVE"));
        envoyer(post(url), admin, "{\"statut\":\"ACTIF\"}").andExpect(jsonPath("$.code").value("DESACTIVE"));
        assertThat(utilisateurs.findById(agent.getId())).isPresent();
    }

    @Test
    void personneNeSeSuspendSoiMeme() throws Exception {
        envoyer(post("/api/utilisateurs/" + admin.getId() + "/statut"), admin, "{\"statut\":\"SUSPENDU\"}")
                .andExpect(jsonPath("$.code").value("SOI_MEME"));
    }

    @Test
    void reinitialisationDuMotDePasseDebloqueLeCompte() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("oubli"), "MotDePasse-2026", false);
        agent.setVerrouilleJusqua(java.time.Instant.now().plusSeconds(600));
        utilisateurs.save(agent);
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/mot-de-passe-provisoire"), admin, "{}")
                .andExpect(jsonPath("$.motDePasseProvisoire").isString());
        Utilisateur apres = utilisateurs.findById(agent.getId()).orElseThrow();
        assertThat(apres.isDoitChangerMotDePasse()).isTrue();
        assertThat(apres.getVerrouilleJusqua()).isNull();
    }
}
