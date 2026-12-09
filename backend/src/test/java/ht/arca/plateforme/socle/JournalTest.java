package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.ActionAudit;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.EvenementAudit;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** SOC-10 : recherche et export du journal par l'administrateur et l'auditeur. */
class JournalTest extends TestSocleBase {

    @Autowired JournalAudit journal;

    private void tracer(Utilisateur u, ActionAudit action, String resume) {
        journal.enregistrer(EvenementAudit.de(Module.SOCLE, action, resume)
                .entite("test", u.getId()).auteur(u.getId(), u.getIdentifiant()).construire());
    }

    @Test
    void lAuditeurRechercheParUtilisateurEtAction() throws Exception {
        Utilisateur auditeur = creerUtilisateur(identifiantUnique("auditeur"), "MotDePasse-2026", false);
        attribuer(auditeur, "AUDITEUR_INTERNE", null, LocalDate.now(), null);
        Utilisateur agent = creerUtilisateur(identifiantUnique("agent"), "MotDePasse-2026", false);
        tracer(agent, ActionAudit.CREATION, "Création de test");
        tracer(agent, ActionAudit.MODIFICATION, "Modification de test");

        mvc.perform(get("/api/journal").param("identifiant", agent.getIdentifiant()).with(en(auditeur)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.lignes[0].resume").value("Modification de test"));
        mvc.perform(get("/api/journal").param("identifiant", agent.getIdentifiant())
                        .param("action", "CREATION").param("du", LocalDate.now().toString())
                        .param("au", LocalDate.now().toString()).with(en(auditeur)))
                .andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/journal").param("identifiant", agent.getIdentifiant())
                        .param("au", LocalDate.now().minusDays(2).toString()).with(en(auditeur)))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void unAgentOrdinaireNAPasAccesAuJournal() throws Exception {
        Utilisateur agent = creerUtilisateur(identifiantUnique("curieux"), "MotDePasse-2026", false);
        mvc.perform(get("/api/journal").with(en(agent))).andExpect(status().isForbidden());
        mvc.perform(get("/api/journal/export").with(en(agent))).andExpect(status().isForbidden());
    }

    @Test
    void unePorteeLimiteeNeMontreQueLesAgentsDeSaDirection() throws Exception {
        Direction daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        Utilisateur auditeurDaf = creerUtilisateur(identifiantUnique("audaf"), "MotDePasse-2026", false);
        attribuer(auditeurDaf, "AUDITEUR_INTERNE", daf, LocalDate.now(), null);
        Utilisateur agentDaf = creerUtilisateur(identifiantUnique("agdaf"), "MotDePasse-2026", false);
        agentDaf.setDirection(daf);
        agentDaf = utilisateurs.save(agentDaf);
        Utilisateur agentDg = creerUtilisateur(identifiantUnique("agdg"), "MotDePasse-2026", false);
        tracer(agentDaf, ActionAudit.CREATION, "Ligne DAF");
        tracer(agentDg, ActionAudit.CREATION, "Ligne DG");

        mvc.perform(get("/api/journal").param("taille", "200").param("du", LocalDate.now().toString()).with(en(auditeurDaf)))
                .andExpect(jsonPath("$.lignes[*].utilisateurId").value(everyItem(is(agentDaf.getId().intValue()))));
    }

    @Test
    void exportCsvTraceAuJournal() throws Exception {
        Utilisateur admin = administrateur();
        Utilisateur agent = creerUtilisateur(identifiantUnique("export"), "MotDePasse-2026", false);
        tracer(agent, ActionAudit.MODIFICATION, "=SOMME(A1) formule neutralisée; avec point-virgule");

        byte[] csv = mvc.perform(get("/api/journal/export").param("identifiant", agent.getIdentifiant()).with(en(admin)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn().getResponse().getContentAsByteArray();
        String texte = new String(csv, StandardCharsets.UTF_8);
        assertThat(texte).startsWith("﻿Date et heure;Identifiant");
        assertThat(texte).contains("\"'=SOMME(A1) formule neutralisée; avec point-virgule\"");
        assertThat(compterAudit(admin.getIdentifiant(), "EXPORT", "SUCCES")).isEqualTo(1);
    }

    @Test
    void consultationSensibleTracee() {
        Utilisateur agent = creerUtilisateur(identifiantUnique("rh"), "MotDePasse-2026", false);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                ht.arca.plateforme.socle.securite.Authentifications.pour(droits.charger(agent)));
        try {
            journal.tracerConsultation(Module.RH, "dossier_agent", 42, "Consultation du dossier RH n° 42");
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        assertThat(compterAudit(agent.getIdentifiant(), "CONSULTATION_SENSIBLE", "SUCCES")).isEqualTo(1);
    }
}
