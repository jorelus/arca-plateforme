package ht.arca.plateforme.agrement;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.agrement.depot.TypeCompagnieDepot;
import ht.arca.plateforme.socle.TestSocleBase;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base des tests du module Certificats : une direction en charge de l'agrément (DCA) et une
 * autre direction pour vérifier le cloisonnement. Les noms de compagnie portent un suffixe
 * unique, car le registre n'est pas vidé entre deux tests.
 */
public abstract class TestAgrementBase extends TestSocleBase {

    @Autowired protected JsonMapper json;
    @Autowired protected TypeCompagnieDepot types;

    protected Direction dca;
    protected Direction autreDirection;
    protected Utilisateur agent;
    protected String suffixe;

    @BeforeEach
    void organigrammeAgrement() {
        dca = creerDirection("DCA", TypeDirection.DIRECTION, dg());
        autreDirection = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        agent = avecRole("cert", "AGENT_CERTIFICATS", dca);
        // Huit lettres tirées au hasard (A à Z) : avec l'ancien tirage (chiffres remplacés par Q),
        // « QQQQQQQQ » sortait une fois sur 40 et des noms revenaient (409 inattendus).
        java.util.concurrent.ThreadLocalRandom hasard = java.util.concurrent.ThreadLocalRandom.current();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            s.append((char) ('A' + hasard.nextInt(26)));
        }
        suffixe = s.toString();
    }

    protected Utilisateur avecRole(String prefixe, String role, Direction portee) {
        Utilisateur u = creerUtilisateur(identifiantUnique(prefixe), "MotDePasse-2026", false);
        u.setDirection(portee == null ? dg() : portee);
        u = utilisateurs.save(u);
        attribuer(u, role, portee, LocalDate.now().minusDays(1), null);
        return u;
    }

    protected Long type(String code) {
        return types.trouverParCode(code).orElseThrow().getId();
    }

    protected ResultActions envoyer(Utilisateur u, String url, Object corps) throws Exception {
        return mvc.perform(post(url).with(en(u)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
    }

    protected ResultActions remplacer(Utilisateur u, String url, Object corps) throws Exception {
        return mvc.perform(put(url).with(en(u)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
    }

    protected Map<String, Object> compagnie(String raisonSociale, String typeCode) {
        Map<String, Object> c = new HashMap<>();
        c.put("raisonSociale", raisonSociale);
        c.put("typeId", type(typeCode));
        return c;
    }

    protected Map<String, Object> approbation(String reference) {
        return Map.of("reference", reference, "dateDecision", LocalDate.now().minusDays(3).toString());
    }

    /** Enregistre une compagnie agréée par l'API et renvoie son identifiant. */
    protected long enregistrer(String raisonSociale, String typeCode) throws Exception {
        String corps = envoyer(agent, "/api/agrement/compagnies", Map.of(
                "compagnie", compagnie(raisonSociale, typeCode), "approbation", approbation("DEC-" + suffixe)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(corps).get("compagnie").get("id").asLong();
    }

    protected JsonNode lire(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
