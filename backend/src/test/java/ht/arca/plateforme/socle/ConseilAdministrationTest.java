package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.OrganigrammeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * D-55 : le Conseil d'administration est la racine de l'organigramme, au-dessus de la Direction
 * générale qui lui rend compte. Ses membres n'ont pas de compte : aucun agent ni rôle ne s'y rattache.
 */
class ConseilAdministrationTest extends TestSocleBase {

    Utilisateur admin;

    @Autowired OrganigrammeService organigramme;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;

    @BeforeEach
    void preparer() {
        admin = administrateur();
    }

    private Direction conseil() {
        return directions.findAll().stream()
                .filter(d -> d.getType() == TypeDirection.CONSEIL_ADMINISTRATION).findFirst().orElseThrow();
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder r, String corps) throws Exception {
        return mvc.perform(r.with(en(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    @Test
    void leConseilEstLaRacineEtLaDgLuiEstRattachee() {
        Direction ca = conseil();
        assertThat(ca.getParent()).isNull();
        assertThat(ca.getLibelle()).startsWith("Conseil d'administration");  // un autre test le renomme
        Long parentDeLaDg = transactions.execute(t -> directions.findByCode("DG").orElseThrow().getParent().getId());
        assertThat(parentDeLaDg).isEqualTo(ca.getId());
        assertThat(jdbc.sql("SELECT count(*) FROM socle.direction WHERE parent_id IS NULL").query(Long.class).single())
                .isEqualTo(1L);
        // Le conseil ne figure dans aucun circuit de validation.
        assertThat(organigramme.entiteDeRangDirection(ca.getId())).isEmpty();
        assertThat(organigramme.entiteDeRangDirection(dg().getId())).isEmpty();
    }

    @Test
    void leConseilNeSeCreeNiNeSeRetireNiNeRecoitDEntite() throws Exception {
        Direction ca = conseil();
        envoyer(post("/api/directions"), """
                {"code":"CA2","libelle":"Autre conseil","type":"CONSEIL_ADMINISTRATION","parentId":null}""")
                .andExpect(jsonPath("$.code").value("CA_UNIQUE"));
        envoyer(post("/api/directions/" + ca.getId() + "/retrait"), "{\"version\":%d}".formatted(ca.getVersion()))
                .andExpect(jsonPath("$.code").value("CA_NON_RETIRABLE"));
        envoyer(post("/api/directions"), """
                {"code":"DX","libelle":"Direction","type":"DIRECTION","parentId":%d}""".formatted(ca.getId()))
                .andExpect(jsonPath("$.code").value("NIVEAU_INVALIDE"));
    }

    @Test
    void leLibelleDuConseilSeModifieMaisPasSaPlaceNiUnResponsable() throws Exception {
        Direction ca = conseil();
        envoyer(put("/api/directions/" + ca.getId()), """
                {"code":"%s","libelle":"Conseil d'administration de l'ARCA","type":"CONSEIL_ADMINISTRATION",
                 "parentId":null,"version":%d}""".formatted(ca.getCode(), ca.getVersion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titreResponsable").value("Président du conseil d'administration"));
        Direction apres = conseil();
        assertThat(apres.getParent()).isNull();
        envoyer(put("/api/directions/" + ca.getId()), """
                {"code":"%s","libelle":"Conseil","type":"CONSEIL_ADMINISTRATION","parentId":null,
                 "responsableId":%d,"version":%d}""".formatted(ca.getCode(), admin.getId(), apres.getVersion()))
                .andExpect(jsonPath("$.code").value("SANS_COMPTE"));
    }

    @Test
    void aucunCompteNiRoleNeSeRattacheAuConseil() throws Exception {
        Direction ca = conseil();
        envoyer(post("/api/utilisateurs"), """
                {"identifiant":"%s","nom":"Membre","prenom":"Conseil","directionId":%d,"roles":[]}"""
                .formatted(identifiantUnique("membre"), ca.getId()))
                .andExpect(jsonPath("$.code").value("SANS_COMPTE"));

        Utilisateur agent = creerUtilisateur(identifiantUnique("agent"), "MotDePasse1", false);
        long role = roles.findByCode("DIRECTION_GENERALE").map(Role::getId).orElseThrow();
        envoyer(post("/api/utilisateurs/" + agent.getId() + "/roles"), """
                {"roleId":%d,"directionId":%d}""".formatted(role, ca.getId()))
                .andExpect(jsonPath("$.code").value("SANS_COMPTE"));
    }
}
