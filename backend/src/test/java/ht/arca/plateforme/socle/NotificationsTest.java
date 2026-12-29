package ht.arca.plateforme.socle;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Module;
import ht.arca.plateforme.socle.domaine.Notification;
import ht.arca.plateforme.socle.domaine.Role;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.NotificationService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** SOC-12 et SOC-13 : notifications dans l'application et profil personnel. */
class NotificationsTest extends TestSocleBase {

    @Autowired NotificationService notifications;

    @Test
    void chacunVoitEtMarqueSesNotifications() throws Exception {
        Utilisateur moi = creerUtilisateur(identifiantUnique("moi"), "MotDePasse-2026", false);
        Utilisateur autre = creerUtilisateur(identifiantUnique("autre"), "MotDePasse-2026", false);
        Notification n1 = notifications.notifier(moi.getId(), Module.STOCK, "DEMANDE_A_VALIDER",
                "Demande de fournitures à valider", "Demande n° 12 du service logistique", "/stock/demandes/12");
        notifications.notifier(moi.getId(), Module.SOCLE, "INFO", "Deuxième", null, null);
        Notification chezAutre = notifications.notifier(autre.getId(), Module.SOCLE, "INFO", "Pas pour moi", null, null);

        mvc.perform(get("/api/notifications").with(en(moi)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(2))
                .andExpect(jsonPath("$.dernieres.length()").value(2))
                .andExpect(jsonPath("$.dernieres[1].lien").value("/stock/demandes/12"));

        mvc.perform(post("/api/notifications/" + n1.getId() + "/lue").with(en(moi)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications").with(en(moi))).andExpect(jsonPath("$.nonLues").value(1));

        // La notification d'un autre agent est introuvable.
        mvc.perform(post("/api/notifications/" + chezAutre.getId() + "/lue").with(en(moi)).with(csrf()))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/notifications/lues").with(en(moi)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications").with(en(moi))).andExpect(jsonPath("$.nonLues").value(0));
        mvc.perform(get("/api/notifications").with(en(autre))).andExpect(jsonPath("$.nonLues").value(1));
    }

    @Test
    void lAgentEstPrevenuDUnNouveauRoleEtLeVoitDansSonProfil() throws Exception {
        Utilisateur admin = administrateur();
        Utilisateur agent = avecDossier(creerUtilisateur(identifiantUnique("promu"), "MotDePasse-2026", false));
        long roleId = roles.findByCode("AUDITEUR_INTERNE").map(Role::getId).orElseThrow();
        LocalDate fin = LocalDate.now().plusDays(30);
        mvc.perform(post("/api/utilisateurs/" + agent.getId() + "/roles").with(en(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":%d,\"dateFin\":\"%s\"}".formatted(roleId, fin)))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/notifications").with(en(agent)))
                .andExpect(jsonPath("$.dernieres[0].titre").value("Nouveau rôle : Auditeur interne"));
        mvc.perform(get("/api/profil").with(en(agent)))
                .andExpect(jsonPath("$.utilisateur.identifiant").value(agent.getIdentifiant()))
                .andExpect(jsonPath("$.roles[0].roleCode").value("AUDITEUR_INTERNE"))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("SOCLE_AUDIT_LIRE")));
    }

    @Test
    void sansConnexionRienNEstAccessible() throws Exception {
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/profil")).andExpect(status().isUnauthorized());
    }
}
