package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Accidents et pannes : déclaration par celui qui conduit, photos, assurance, réparation, coût. */
class IncidentsVehiculeTest extends TestVehiculesBase {

    long v;
    String fiche;
    Utilisateur chauffeur;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        v = creerVehicule(10_000);
        fiche = "/api/vehicules/parc/" + v;
        chauffeur = agent("ch", logistique);
    }

    @Test
    void leChauffeurDeclareUnAccidentEtLaLogistiqueLeSuitJusquAuBout() throws Exception {
        envoyer(chauffeur, fiche + "/incidents", accident()).andExpect(status().isNotFound());
        long dossier = dossierDe(chauffeur);
        envoyer(parc, fiche + "/affectation", Map.of("type", "AGENT", "agentId", dossier)).andExpect(status().isOk());
        Map<String, Object> s = accident();
        s.put("immobilise", true);
        String i = "/api/vehicules/incidents/" + id(envoyer(chauffeur, fiche + "/incidents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.conducteurId").value(dossier)).andExpect(jsonPath("$.assurance").value("A_DECLARER")), "$.id");
        assertThat(notifications(parc, "INCIDENT_VEHICULE")).isEqualTo(1);
        mvc.perform(get(fiche).with(en(parc))).andExpect(jsonPath("$.statut").value("HORS_SERVICE"))
                .andExpect(jsonPath("$.echeances[?(@.nature == 'INCIDENT')].libelle").value("Accident à déclarer à l'assurance"));

        // Photos : le déclarant les ajoute et les revoit ; un autre agent ne voit rien.
        String photo = i + "/photos/" + id(joindre(chauffeur, i, "image/png").andExpect(status().isCreated()), "$.id");
        refuse(joindre(chauffeur, i, "image/svg+xml"), "TYPE_REFUSE");
        joindre(chef, i, "image/png").andExpect(status().isNotFound());
        mvc.perform(get(photo).with(en(chauffeur))).andExpect(status().isOk()).andExpect(content().bytes(new byte[] {1, 2, 3}))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get(photo).with(en(chef))).andExpect(status().isNotFound());
        mvc.perform(get("/api/vehicules/mes-incidents").with(en(chauffeur))).andExpect(jsonPath("$.length()").value(1));
        supprimer(chauffeur, photo).andExpect(status().isForbidden());

        // Assurance, réparation au garage, puis clôture.
        remplacer(chauffeur, i + "/suivi", Map.of()).andExpect(status().isForbidden());
        refuse(envoyer(parc, i + "/cloture", Map.of("suite", "Réparé")), "ASSURANCE_A_DECLARER");
        refuse(remplacer(parc, i + "/suivi", Map.of("assurance", "DECLAREE")), "CHAMP_OBLIGATOIRE");
        String jour = aujourdhui().toString();
        remplacer(parc, i + "/suivi", Map.of("assurance", "DECLAREE", "declareeLe", jour, "referenceAssurance", "S-12", "indemnite", 20_000,
                "cout", 1_500)).andExpect(status().isOk());
        long dossierId = Long.parseLong(i.substring(i.lastIndexOf('/') + 1));
        String reparation = auGarage(v, Map.of("probleme", "Pare-chocs", "incidentId", dossierId), "Pare-chocs");
        mvc.perform(get("/api/vehicules/incidents?vehiculeId=" + v).with(en(parc))).andExpect(jsonPath("$[0].reparation.statut").value("EN_COURS"))
                .andExpect(jsonPath("$[0].demande.statut").value("EN_REPARATION"));
        envoyer(parc, reparation + "/retour", Map.of("dateFin", jour, "kilometrage", 10_010, "travaux", "Pare-chocs changé", "cout", 30_000))
                .andExpect(status().isOk());
        refuse(envoyer(parc, fiche + "/reparations", Map.of("probleme", "Encore", "incidentId", dossierId)), "REPARATION_EXISTANTE");
        envoyer(parc, i + "/cloture", Map.of("suite", "Réparé")).andExpect(status().isOk()).andExpect(jsonPath("$.coutTotal").value(31_500.0));
        assertThat(notifications(chauffeur, "INCIDENT_CLOS")).isEqualTo(1);
        mvc.perform(get(fiche).with(en(directeurDa))).andExpect(jsonPath("$.statut").value("EN_SERVICE"))
                .andExpect(jsonPath("$.echeances[?(@.nature == 'INCIDENT')]").isEmpty());

        // Clos, le dossier ne change plus, sauf s'il est rouvert.
        refuse(joindre(chauffeur, i, "image/png"), "DOSSIER_CLOS");
        refuse(supprimer(parc, i), "DOSSIER_CLOS");
        envoyer(parc, i + "/reouverture", Map.of()).andExpect(status().isOk());
        supprimer(parc, i).andExpect(status().isNoContent());
        mvc.perform(get(photo).with(en(parc))).andExpect(status().isNotFound());
    }

    @Test
    void unePanneResteAReparerTantQuElleNAPasDeReparation() throws Exception {
        String jour = aujourdhui().toString();
        Map<String, Object> panne = Map.of("type", "PANNE", "date", jour, "circonstances", "Ne démarre plus", "conducteurNom", "Jean Louis");
        String i = "/api/vehicules/incidents/" + id(envoyer(parc, fiche + "/incidents", panne).andExpect(status().isCreated())
                .andExpect(jsonPath("$.conducteur").value("Jean Louis")).andExpect(jsonPath("$.assurance").isEmpty()), "$.id");
        mvc.perform(get(fiche).with(en(parc))).andExpect(jsonPath("$.statut").value("EN_SERVICE"))
                .andExpect(jsonPath("$.echeances[?(@.nature == 'INCIDENT')].libelle").value("Panne à réparer : Ne démarre plus"));
        auGarage(v, Map.of("probleme", "Démarreur", "incidentId", Long.parseLong(i.substring(i.lastIndexOf('/') + 1))), "Démarreur");
        mvc.perform(get(fiche).with(en(parc))).andExpect(jsonPath("$.echeances[?(@.nature == 'INCIDENT')]").isEmpty());

        refuse(envoyer(parc, fiche + "/incidents", Map.of("type", "ACCIDENT", "date", jour, "circonstances", "Choc")), "CHAMP_OBLIGATOIRE");
        Map<String, Object> demain = accident();
        demain.put("date", aujourdhui().plusDays(1).toString());
        refuse(envoyer(parc, fiche + "/incidents", demain), "DATE_FUTURE");
        // Devenue un accident, la panne se déclare à l'assurance.
        remplacer(parc, i, accident()).andExpect(status().isOk()).andExpect(jsonPath("$.assurance").value("A_DECLARER"));
    }

    /** Orelus, 28 déc. 2026 : la logistique relève de lui, il déclare donc pour tout le parc ; elle garde le suivi. */
    @Test
    void leDirecteurDeLaLogistiqueDeclarePourToutLeParcSansSuivreLeDossier() throws Exception {
        mvc.perform(get("/api/vehicules/acces").with(en(directeurDa))).andExpect(jsonPath("$.declarer").value(true))
                .andExpect(jsonPath("$.gerer").value(false));
        mvc.perform(get("/api/vehicules/acces").with(en(directeurDj))).andExpect(jsonPath("$.declarer").value(false));
        mvc.perform(get("/api/vehicules/agents").with(en(directeurDa))).andExpect(status().isOk());
        mvc.perform(get("/api/vehicules/agents").with(en(directeurDj))).andExpect(status().isOk());
        mvc.perform(get("/api/vehicules/agents").with(en(agent("simple", autreDirection)))).andExpect(status().isForbidden());

        // Il ne conduisait pas : sans chauffeur indiqué, le dossier n'en porte aucun.
        String i = "/api/vehicules/incidents/" + id(envoyer(directeurDa, fiche + "/incidents", accident()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.conducteur").isEmpty()), "$.id");
        assertThat(notifications(parc, "INCIDENT_VEHICULE")).isEqualTo(1);
        joindre(directeurDa, i, "image/png").andExpect(status().isCreated());
        remplacer(directeurDa, i, accident()).andExpect(status().isForbidden());
        envoyer(directeurDa, i + "/cloture", Map.of("suite", "Réparé")).andExpect(status().isForbidden());
        envoyer(directeurDj, fiche + "/incidents", accident()).andExpect(status().isNotFound());
    }

    /** Règle confirmée par Orelus le 28 déc. 2026 : hors logistique et son directeur, chacun déclare pour son entité. */
    @Test
    void lesAutresNeDeclarentQuePourLeurDirectionOuLeurService() throws Exception {
        Utilisateur secretaire = avecRole("sec", "SECRETAIRE", autreDirection);
        Utilisateur chefCompta = avecRole("cc", "CHEF_SERVICE", comptabilite);
        // Véhicule d'une direction : son directeur, l'adjoint et le secrétaire, pas le chef de service d'une autre.
        affecter(autreDirection.getId());
        for (Utilisateur u : List.of(directeurDj, adjointDj, secretaire, directeurDa, parc)) {
            envoyer(u, fiche + "/incidents", accident()).andExpect(status().isCreated());
        }
        envoyer(chefCompta, fiche + "/incidents", accident()).andExpect(status().isNotFound());
        // Véhicule de la direction du chef de service : il ne déclare pas au-dessus de son service.
        reaffecter(da.getId());
        envoyer(chefCompta, fiche + "/incidents", accident()).andExpect(status().isNotFound());
        // Véhicule de son service : lui, mais pas une autre direction.
        reaffecter(comptabilite.getId());
        envoyer(chefCompta, fiche + "/incidents", accident()).andExpect(status().isCreated());
        for (Utilisateur u : List.of(directeurDj, adjointDj, secretaire)) {
            envoyer(u, fiche + "/incidents", accident()).andExpect(status().isNotFound());
        }
    }

    private void reaffecter(Long direction) throws Exception {
        envoyer(parc, fiche + "/restitution", Map.of()).andExpect(status().isOk());
        affecter(direction);
    }

    private void affecter(Long direction) throws Exception {
        envoyer(parc, fiche + "/affectation", Map.of("type", "DIRECTION", "directionId", direction)).andExpect(status().isOk());
    }

    private Map<String, Object> accident() {
        return new HashMap<>(Map.of("type", "ACCIDENT", "date", aujourdhui().toString(), "lieu", "Delmas 33",
                "circonstances", "Choc à l'arrêt", "degats", "Pare-chocs avant"));
    }

    private ResultActions joindre(Utilisateur u, String incident, String type) throws Exception {
        return mvc.perform(multipart(incident + "/photos").file(new MockMultipartFile("fichier", "avant.png", type, new byte[] {1, 2, 3}))
                .with(en(u)).with(csrf()));
    }
}
