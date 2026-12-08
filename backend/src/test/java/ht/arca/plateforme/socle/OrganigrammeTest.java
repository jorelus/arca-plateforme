package ht.arca.plateforme.socle;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** SOC-06, D-07 : organigramme saisi dans l'interface, au plus 4 niveaux, rien ne se supprime. */
class OrganigrammeTest extends TestSocleBase {

    Utilisateur admin;

    @BeforeEach
    void preparer() {
        admin = administrateur();
    }

    private ResultActions creer(String code, String type, Long parentId) throws Exception {
        return mvc.perform(post("/api/directions").with(en(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code":"%s","libelle":"Libellé %s","type":"%s","parentId":%s}"""
                        .formatted(code, code, type, parentId)));
    }

    private String code(String prefixe) {
        String c = identifiantUnique(prefixe).toUpperCase();
        return c.substring(0, Math.min(c.length(), 20));
    }

    @Test
    void creeUneDirectionUnServiceEtUneUnite() throws Exception {
        String c1 = code("DAF");
        long daf = lireId(creer(c1, "DIRECTION", dg().getId()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(c1)));
        long sl = lireId(creer(code("SL"), "SERVICE", daf).andExpect(status().isCreated()));
        creer(code("MAG"), "UNITE", sl).andExpect(status().isCreated());

        mvc.perform(get("/api/directions").with(en(admin)))
                .andExpect(jsonPath("$[?(@.id == %d)].parentId".formatted(sl)).value((int) daf));
    }

    @Test
    void respecteLesNiveaux() throws Exception {
        creer(code("X"), "SERVICE", dg().getId())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Un service se rattache à une direction."));
        creer(code("X"), "DIRECTION_GENERALE", null).andExpect(jsonPath("$.code").value("DG_UNIQUE"));
    }

    @Test
    void codeUniqueSansTenirCompteDeLaCasse() throws Exception {
        String c = code("DUP");
        creer(c, "DIRECTION", dg().getId()).andExpect(status().isCreated());
        creer(c.toLowerCase(), "DIRECTION", dg().getId()).andExpect(jsonPath("$.code").value("CODE_PRIS"));
    }

    @Test
    void retraitRefuseTantQueDesSousUnitesOuDesAgentsYSontRattaches() throws Exception {
        Direction daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        Direction sl = creerDirection("SL", TypeDirection.SERVICE, daf);
        Utilisateur agent = creerUtilisateur(identifiantUnique("agent"), "MotDePasse-2026", false);
        agent.setDirection(sl);
        agent = utilisateurs.save(agent);

        retirer(daf.getId()).andExpect(jsonPath("$.code").value("ENFANTS_ACTIFS"));
        retirer(sl.getId()).andExpect(jsonPath("$.code").value("AGENTS_RATTACHES"));

        agent = utilisateurs.findById(agent.getId()).orElseThrow();
        agent.setDirection(daf);
        utilisateurs.save(agent);
        retirer(sl.getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false))
                .andExpect(jsonPath("$.dateFin").value(LocalDate.now().toString()));
        // Toujours en base (RG-06) et visible avec sa date de fin.
        mvc.perform(get("/api/directions").with(en(admin)))
                .andExpect(jsonPath("$[?(@.id == %d)].actif".formatted(sl.getId())).value(false));
        // On ne rattache plus rien à une unité retirée.
        creer(code("U"), "UNITE", sl.getId()).andExpect(jsonPath("$.code").value("PARENT_RETIRE"));
    }

    @Test
    void reorganisationDeplaceUnServiceEtEstTracee() throws Exception {
        Direction daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        Direction dj = creerDirection("DJ", TypeDirection.DIRECTION, dg());
        Direction sl = creerDirection("SL", TypeDirection.SERVICE, daf);
        mvc.perform(put("/api/directions/" + sl.getId()).with(en(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","libelle":"Service déplacé","type":"SERVICE","parentId":%d,"version":%d}"""
                                .formatted(sl.getCode(), dj.getId(), sl.getVersion())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentId").value(dj.getId()));
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                SELECT count(*) FROM socle.journal_audit
                WHERE entite_type = 'direction' AND entite_id = ? AND action = 'MODIFICATION'
                  AND valeurs_avant->>'parent_id' = ? AND valeurs_apres->>'parent_id' = ?""")
                .params(String.valueOf(sl.getId()), String.valueOf(daf.getId()), String.valueOf(dj.getId()))
                .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void versionPerimeeRefusee() throws Exception {
        Direction daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        mvc.perform(put("/api/directions/" + daf.getId()).with(en(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","libelle":"x","type":"DIRECTION","parentId":%d,"version":99}"""
                                .formatted(daf.getCode(), dg().getId())))
                .andExpect(status().isConflict());
    }

    @Test
    void sansPermissionDeGestionRefuse() throws Exception {
        Utilisateur dgLecteur = creerUtilisateur(identifiantUnique("dg"), "MotDePasse-2026", false);
        attribuer(dgLecteur, "DIRECTION_GENERALE", null, LocalDate.now(), null);
        mvc.perform(get("/api/directions").with(en(dgLecteur))).andExpect(status().isOk());
        mvc.perform(post("/api/directions").with(en(dgLecteur)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"X\",\"libelle\":\"X\",\"type\":\"DIRECTION\",\"parentId\":1}"))
                .andExpect(status().isForbidden());
    }

    private ResultActions retirer(Long id) throws Exception {
        return mvc.perform(post("/api/directions/" + id + "/retrait").with(en(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
    }

    private long lireId(ResultActions r) throws Exception {
        String corps = r.andReturn().getResponse().getContentAsString();
        return Long.parseLong(corps.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }
}
