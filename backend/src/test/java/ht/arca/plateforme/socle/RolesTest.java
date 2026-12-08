package ht.arca.plateforme.socle;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Permission;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** A.4 et SOC-07 : un rôle regroupe des permissions, modifiable par l'administrateur. */
class RolesTest extends TestSocleBase {

    @Autowired ht.arca.plateforme.socle.depot.PermissionDepot permissions;

    private long idPermission(String code) {
        return permissions.findAll().stream().filter(p -> p.getCode().equals(code)).map(Permission::getId)
                .findFirst().orElseThrow();
    }

    @Test
    void creeUnRoleAvecSesPermissions() throws Exception {
        Utilisateur admin = administrateur();
        String code = "LECTEUR_" + identifiantUnique("R").toUpperCase().replace("-", "_");
        mvc.perform(post("/api/roles").with(en(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","libelle":"Lecteur des comptes","module":"SOCLE","permissionIds":[%d,%d]}"""
                                .formatted(code, idPermission("SOCLE_UTILISATEUR_LIRE"), idPermission("SOCLE_ORGANIGRAMME_LIRE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.permissions[*].code").value(
                        containsInAnyOrder("SOCLE_UTILISATEUR_LIRE", "SOCLE_ORGANIGRAMME_LIRE")));
        mvc.perform(get("/api/roles").with(en(admin))).andExpect(jsonPath("$[*].code").value(hasItem(code)));
    }

    @Test
    void lesPermissionsDeLAdministrateurNeChangentPas() throws Exception {
        Utilisateur admin = administrateur();
        Role r = roles.findByCode("ADMIN_PLATEFORME").orElseThrow();
        // Les modules ajoutent leurs permissions de consultation à l'administrateur : on compte en base.
        int avant = jdbc.sql("SELECT count(*) FROM socle.role_permission WHERE role_id = ?")
                .param(r.getId()).query(Integer.class).single();
        mvc.perform(put("/api/roles/" + r.getId()).with(en(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"libelle\":\"Administrateur de la plateforme\",\"permissionIds\":[],\"exige2fa\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exige2fa").value(true))
                .andExpect(jsonPath("$.permissions.length()").value(avant));
    }

    @Test
    void unRoleSystemeNeSeDesactivePas() throws Exception {
        Utilisateur admin = administrateur();
        Role r = roles.findByCode("AUDITEUR_INTERNE").orElseThrow();
        mvc.perform(put("/api/roles/" + r.getId()).with(en(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"libelle\":\"Auditeur interne\",\"actif\":false}"))
                .andExpect(jsonPath("$.code").value("ROLE_SYSTEME"));
    }
}
