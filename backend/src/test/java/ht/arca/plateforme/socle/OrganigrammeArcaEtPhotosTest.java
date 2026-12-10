package ht.arca.plateforme.socle;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** D-56 : page « Organigramme de l'ARCA » ouverte à tous les agents, photo des agents. */
class OrganigrammeArcaEtPhotosTest extends TestSocleBase {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};

    private static MockMultipartFile fichier(byte[] contenu) {
        return new MockMultipartFile("fichier", "photo.jpg", "image/jpeg", contenu);
    }

    /** Agent sans aucun rôle, rattaché à un service. */
    private Utilisateur agentSansRole(Direction d) {
        Utilisateur u = creerUtilisateur(identifiantUnique("agent"), "MotDePasse-2026", false);
        u.setDirection(d);
        return utilisateurs.save(u);
    }

    @Test
    void unAgentSansRoleVoitLeSchemaAvecLesResponsables() throws Exception {
        Direction dir = creerDirection("DIR", TypeDirection.DIRECTION, dg());
        Utilisateur directeur = agentSansRole(dir);
        dir.setResponsableId(directeur.getId());
        directions.save(dir);
        Utilisateur agent = agentSansRole(creerDirection("SRV", TypeDirection.SERVICE, dir));

        mvc.perform(get("/api/organigramme").with(en(agent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.type == 'CONSEIL_ADMINISTRATION')].parentId").value(org.hamcrest.Matchers.contains((Object) null)))
                .andExpect(jsonPath("$[?(@.id == %d)].responsable.nom".formatted(dir.getId())).value(directeur.getNom()))
                .andExpect(jsonPath("$[?(@.id == %d)].responsable.photoVersion".formatted(dir.getId()))
                        .value(org.hamcrest.Matchers.contains((Object) null)));
        // La liste d'administration, elle, reste réservée.
        mvc.perform(get("/api/directions").with(en(agent))).andExpect(status().isForbidden());

        mvc.perform(multipart("/api/profil/photo").file(fichier(JPEG)).with(en(directeur)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/organigramme").with(en(agent)))
                .andExpect(jsonPath("$[?(@.id == %d)].responsable.photoVersion".formatted(dir.getId())).isNotEmpty());
        mvc.perform(get("/api/utilisateurs/" + directeur.getId() + "/photo").with(en(agent)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(JPEG));
    }

    @Test
    void chacunPoseEtRetireSaPhotoMaisPasCelleDUnAutre() throws Exception {
        Utilisateur agent = agentSansRole(dg());
        Utilisateur autre = agentSansRole(dg());
        mvc.perform(multipart("/api/profil/photo").file(fichier(JPEG)).with(en(agent)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/profil").with(en(agent))).andExpect(jsonPath("$.photoVersion").isNumber());
        mvc.perform(multipart("/api/utilisateurs/" + autre.getId() + "/photo").file(fichier(JPEG)).with(en(agent)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/profil/photo").with(en(agent)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/utilisateurs/" + agent.getId() + "/photo").with(en(autre))).andExpect(status().isNotFound());
    }

    @Test
    void lAdministrateurPoseLaPhotoDUnAgentDeSonPerimetre() throws Exception {
        Utilisateur admin = administrateur();
        Utilisateur agent = agentSansRole(dg());
        mvc.perform(multipart("/api/utilisateurs/" + agent.getId() + "/photo").file(fichier(JPEG)).with(en(admin)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/utilisateurs/" + agent.getId()).with(en(admin))).andExpect(jsonPath("$.photoVersion").isNumber());

        // Un administrateur limité à une direction ne touche pas aux agents d'ailleurs (404, comme
        // pour tout objet hors du périmètre).
        Direction dir = creerDirection("DIR", TypeDirection.DIRECTION, dg());
        Utilisateur adminLocal = creerUtilisateur(identifiantUnique("adm"), "MotDePasse-2026", false);
        attribuer(adminLocal, "ADMIN_PLATEFORME", dir, LocalDate.now().minusDays(1), null);
        mvc.perform(delete("/api/utilisateurs/" + agent.getId() + "/photo").with(en(adminLocal)).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void seulesLesImagesSontAcceptees() throws Exception {
        Utilisateur agent = agentSansRole(dg());
        mvc.perform(multipart("/api/profil/photo").file(fichier("<svg onload=alert(1)>".getBytes())).with(en(agent)).with(csrf()))
                .andExpect(jsonPath("$.code").value("PHOTO_FORMAT"));
    }
}
