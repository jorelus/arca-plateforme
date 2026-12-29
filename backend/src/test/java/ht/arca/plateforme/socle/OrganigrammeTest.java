package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Departement;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** SOC-06, D-07 : organigramme saisi dans l'interface, au plus 4 niveaux (DG ; directions et unités ; services ; sections), rien ne se supprime. */
class OrganigrammeTest extends TestSocleBase {

    Utilisateur admin;

    @Autowired OrganigrammeService organigramme;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;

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
    void creeUneDirectionUnServiceEtUneSection() throws Exception {
        String c1 = code("DAF");
        long daf = lireId(creer(c1, "DIRECTION", dg().getId()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(c1))
                .andExpect(jsonPath("$.titreResponsable").value("Directeur")));
        long sl = lireId(creer(code("SL"), "SERVICE", daf).andExpect(status().isCreated()));
        creer(code("MAG"), "SECTION", sl).andExpect(status().isCreated())
                .andExpect(jsonPath("$.titreResponsable").value("Chef de section"));

        mvc.perform(get("/api/directions").with(en(admin)))
                .andExpect(jsonPath("$[?(@.id == %d)].parentId".formatted(sl)).value((int) daf));
    }

    @Test
    void respecteLesNiveaux() throws Exception {
        creer(code("X"), "SERVICE", dg().getId())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Un service se rattache à une direction, une unité ou une cellule."));
        creer(code("X"), "SECTION", dg().getId())
                .andExpect(jsonPath("$.detail").value("Une section se rattache à un service."));
        creer(code("X"), "DIRECTION_GENERALE", null).andExpect(jsonPath("$.code").value("DG_UNIQUE"));
    }

    /** Une unité est de rang direction : rattachée à la DG, dirigée par un coordonnateur, avec des services. */
    @Test
    void uneUniteEstDeRangDirectionEtComprendDesServices() throws Exception {
        long ucp = lireId(creer(code("UCP"), "UNITE", dg().getId()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.titreResponsable").value("Coordonnateur")));
        long service = lireId(creer(code("SUI"), "SERVICE", ucp).andExpect(status().isCreated()));
        long section = lireId(creer(code("SEC"), "SECTION", service).andExpect(status().isCreated()));
        Direction daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        creer(code("X"), "UNITE", daf.getId())
                .andExpect(jsonPath("$.detail").value("Une unité se rattache à la Direction générale."));

        // Le « directeur » d'un circuit de validation est ici le coordonnateur de l'unité.
        assertThat(organigramme.entiteDeRangDirection(section)).get().extracting(Direction::getId).isEqualTo(ucp);
        assertThat(organigramme.entiteDeRangDirection(ucp)).get().extracting(Direction::getId).isEqualTo(ucp);
        assertThat(organigramme.entiteDeRangDirection(dg().getId())).isEmpty();
    }

    /** Une cellule se rattache à la DG, au rang d'une unité, et peut comprendre des services. */
    @Test
    void uneCelluleSeRattacheALaDgEtComprendDesServices() throws Exception {
        long cel = lireId(creer(code("CEL"), "CELLULE", dg().getId()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.titreResponsable").value("Responsable de cellule")));
        long service = lireId(creer(code("SCE"), "SERVICE", cel).andExpect(status().isCreated()));
        assertThat(organigramme.entiteDeRangDirection(service)).get().extracting(Direction::getId).isEqualTo(cel);
        Direction daf = creerDirection("DAF", TypeDirection.DIRECTION, dg());
        creer(code("X"), "CELLULE", daf.getId())
                .andExpect(jsonPath("$.detail").value("Une cellule se rattache à la Direction générale."));
    }

    private ResultActions modifierAdjoint(Direction d, Long adjointId) throws Exception {
        Direction a_jour = directions.findById(d.getId()).orElseThrow();
        return mvc.perform(put("/api/directions/" + d.getId()).with(en(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code":"%s","libelle":"%s","type":"%s","parentId":%s,"responsableId":%s,"adjointId":%s,"version":%d}"""
                        .formatted(a_jour.getCode(), a_jour.getLibelle(), a_jour.getType(),
                                a_jour.getParent() == null ? null : a_jour.getParent().getId(),
                                a_jour.getResponsableId(), adjointId, a_jour.getVersion())));
    }

    /** Le DGA est désigné à la Direction générale, sans niveau propre (choix d'Orelus, 15 déc. 2026). */
    @Test
    void leDirecteurGeneralAdjointSeDesigneALaDirectionGenerale() throws Exception {
        Utilisateur dga = avecDossier(creerUtilisateur(identifiantUnique("dga"), "MotDePasse-2026", false));
        try {
            modifierAdjoint(dg(), dga.getId()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.adjointId").value(dga.getId().intValue()))
                    .andExpect(jsonPath("$.titreAdjoint").value("Directeur général adjoint"));
            mvc.perform(get("/api/organigramme").with(en(admin)))
                    .andExpect(jsonPath("$[?(@.type == 'DIRECTION_GENERALE')].adjoint.id")
                            .value(org.hamcrest.Matchers.contains(dga.getId().intValue())))
                    .andExpect(jsonPath("$[?(@.type == 'DIRECTION_GENERALE')].titreAdjoint")
                            .value(org.hamcrest.Matchers.contains("Directeur général adjoint")));
            Direction dir = creerDirection("DIR", TypeDirection.DIRECTION, dg());
            modifierAdjoint(dir, dga.getId()).andExpect(jsonPath("$.code").value("ADJOINT_DG_SEULEMENT"));
        } finally {
            modifierAdjoint(dg(), null).andExpect(status().isOk());
        }
    }

    /** Des directions pourront s'ouvrir dans d'autres départements du pays. */
    @Test
    void uneEntitePeutEtreImplanteeDansUnDepartement() throws Exception {
        long dr = lireId(mvc.perform(post("/api/directions").with(en(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","libelle":"Direction régionale du Nord","type":"DIRECTION","parentId":%d,
                                 "departement":"NORD","localite":"Cap-Haïtien"}""".formatted(code("DRN"), dg().getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.departement").value("NORD"))
                .andExpect(jsonPath("$.localite").value("Cap-Haïtien")));
        long service = lireId(creer(code("SRN"), "SERVICE", dr).andExpect(jsonPath("$.departement").isEmpty()));
        // Un service sans implantation propre suit celle de sa direction.
        Departement duService = transactions.execute(t -> directions.findById(service).orElseThrow().departementEffectif());
        Departement duSiege = transactions.execute(t -> directions.findById(dg().getId()).orElseThrow().departementEffectif());
        assertThat(duService).isEqualTo(Departement.NORD);
        assertThat(duSiege).isNull();

        mvc.perform(post("/api/directions").with(en(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"X","libelle":"x","type":"DIRECTION","parentId":%d,"departement":"LUNE"}"""
                                .formatted(dg().getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uneDirectionDevientUneUniteAvecSesServices() throws Exception {
        Direction dir = creerDirection("DIR", TypeDirection.DIRECTION, dg());
        creerDirection("SRV", TypeDirection.SERVICE, dir);
        mvc.perform(put("/api/directions/" + dir.getId()).with(en(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","libelle":"Unité","type":"UNITE","parentId":%d,"version":%d}"""
                                .formatted(dir.getCode(), dg().getId(), dir.getVersion())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("UNITE"));
    }

    private ResultActions creerSansCode(String corps) throws Exception {
        return mvc.perform(post("/api/directions").with(en(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private String lireCode(ResultActions r) throws Exception {
        return com.jayway.jsonpath.JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.code");
    }

    /** Code laissé vide : attribué automatiquement à partir du libellé ou du sigle. */
    @Test
    void leCodeEstAttribueAutomatiquement() throws Exception {
        ResultActions r1 = creerSansCode("""
                {"libelle":"Direction administrative et financière","sigle":"DAF","type":"DIRECTION","parentId":%d}"""
                .formatted(dg().getId())).andExpect(status().isCreated());
        String dir = lireCode(r1);
        // Numéroté par niveau : ni le sigle ni le libellé (choix d'Orelus).
        assertThat(dir).matches("DIR-\\d{2,}");
        long dirId = lireId(r1);

        String dir2 = lireCode(creerSansCode("""
                {"code":"","libelle":"Direction administrative et financière","type":"DIRECTION","parentId":%d}"""
                .formatted(dg().getId())).andExpect(status().isCreated()));
        assertThat(dir2).matches("DIR-\\d{2,}").isNotEqualTo(dir);
        assertThat(lireCode(creer("", "UNITE", dg().getId()))).matches("UNI-\\d{2,}");
        assertThat(lireCode(creer("", "CELLULE", dg().getId()))).matches("CEL-\\d{2,}");

        // Un service reprend le code de sa direction (-S01, -S02), une section celui de son service (-01).
        ResultActions r3 = creerSansCode("""
                {"libelle":"Service de la comptabilité","type":"SERVICE","parentId":%d}""".formatted(dirId))
                .andExpect(status().isCreated());
        assertThat(lireCode(r3)).isEqualTo(dir + "-S01");
        assertThat(lireCode(creer("", "SERVICE", dirId))).isEqualTo(dir + "-S02");
        assertThat(lireCode(creer("", "SECTION", lireId(r3)))).isEqualTo(dir + "-S01-01");

        // En modification, un code vide garde le code actuel.
        int version = com.jayway.jsonpath.JsonPath.read(r1.andReturn().getResponse().getContentAsString(), "$.version");
        mvc.perform(put("/api/directions/" + dirId).with(en(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"libelle":"Direction des affaires financières","type":"DIRECTION","parentId":%d,"version":%d}"""
                                .formatted(dg().getId(), version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(dir));
    }

    private ResultActions modifierNiveau(Direction d, String type, Long parentId, String code) throws Exception {
        Direction a_jour = directions.findById(d.getId()).orElseThrow();
        return mvc.perform(put("/api/directions/" + d.getId()).with(en(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code":"%s","libelle":"%s","type":"%s","parentId":%d,"version":%d}"""
                        .formatted(code, a_jour.getLibelle(), type, parentId, a_jour.getVersion())));
    }

    /** Un service promu direction emmène ses sections, qui deviennent ses services ; son code est recalculé. */
    @Test
    void unServicePromuDirectionEmmeneSesSections() throws Exception {
        // Codes courts, comme dans la réalité (creerDirection donne des codes de 13 caractères).
        Direction daf = directions.findById(lireId(creerSansCode("""
                {"libelle":"Direction administrative et financière","type":"DIRECTION","parentId":%d}"""
                .formatted(dg().getId())))).orElseThrow();
        long sc = lireId(creerSansCode("""
                {"libelle":"Service de la comptabilité","type":"SERVICE","parentId":%d}""".formatted(daf.getId())));
        long paie = lireId(creerSansCode("""
                {"libelle":"Section paie","sigle":"PAIE","type":"SECTION","parentId":%d}""".formatted(sc)));
        Direction service = directions.findById(sc).orElseThrow();
        String ancien = service.getCode();
        assertThat(ancien).isEqualTo(daf.getCode() + "-S01");

        String nouveau = lireCode(modifierNiveau(service, "DIRECTION", dg().getId(), "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("DIRECTION"))
                .andExpect(jsonPath("$.parentId").value(dg().getId().intValue()))
                .andExpect(jsonPath("$.titreResponsable").value("Directeur")));
        assertThat(nouveau).matches("DIR-\\d{2,}");
        Direction section = directions.findById(paie).orElseThrow();
        assertThat(section.getType()).isEqualTo(TypeDirection.SERVICE);
        assertThat(section.getCode()).isEqualTo(nouveau + "-S01");

        // Et l'inverse : redevenir un service, sous une autre direction ; ses services redeviennent des sections.
        Direction dg2 = directions.findById(lireId(creerSansCode("""
                {"libelle":"Direction des ressources humaines","type":"DIRECTION","parentId":%d}"""
                .formatted(dg().getId())))).orElseThrow();
        modifierNiveau(directions.findById(sc).orElseThrow(), "SERVICE", dg2.getId(), "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(dg2.getCode() + "-S01"));
        assertThat(directions.findById(paie).orElseThrow().getType()).isEqualTo(TypeDirection.SECTION);
        assertThat(directions.findById(paie).orElseThrow().getCode()).isEqualTo(dg2.getCode() + "-S01-01");
    }

    @Test
    void changementDeNiveauRefuseAuDelaDeLaSectionOuEnBoucle() throws Exception {
        Direction dir = creerDirection("DIR", TypeDirection.DIRECTION, dg());
        Direction srv = creerDirection("SRV", TypeDirection.SERVICE, dir);
        creerDirection("SEC", TypeDirection.SECTION, srv);
        Direction autre = creerDirection("AUT", TypeDirection.DIRECTION, dg());
        modifierNiveau(dir, "SERVICE", autre.getId(), dir.getCode())
                .andExpect(jsonPath("$.code").value("TROP_DE_NIVEAUX"));
        modifierNiveau(dir, "SERVICE", dir.getId(), dir.getCode())
                .andExpect(jsonPath("$.code").value("RATTACHEMENT_CIRCULAIRE"));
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
        // On ne rattache plus rien à une entité retirée.
        creer(code("U"), "SECTION", sl.getId()).andExpect(jsonPath("$.code").value("PARENT_RETIRE"));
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
        assertThat(jdbc.sql("""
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
