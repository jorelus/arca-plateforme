package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** État du véhicule au départ et au retour d'une mission : qui le remplit, quand, comparaison, signalement, photos. */
class ControleMissionTest extends TestVehiculesBase {

    static final Duration H1 = Duration.ofHours(1);

    long v;
    long mission;
    String url;
    Utilisateur chauffeur;
    long dossier;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        chauffeur = agent("chf", logistique);
        dossier = dossierDe(chauffeur);
        v = creerVehicule(1000);
        mission = demandeValidee(H1.multipliedBy(2), H1.multipliedBy(30));
        attribuer(mission, v, dossier).andExpect(status().isOk());
        url = "/api/vehicules/demandes/" + mission;
    }

    @Test
    void leRetourMontreCeQuiEtaitBonAuDepart() throws Exception {
        mvc.perform(get("/api/vehicules/mes-vehicules").with(en(chauffeur))).andExpect(jsonPath("$.missions[0].controler").value(true));
        depart(chauffeur, Map.of("VITRES", "Pare-brise fissuré")).andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].moment").value("DEPART")).andExpect(jsonPath("$[0].apresDepart").value(false))
                .andExpect(jsonPath("$[0].points.length()").value(10)).andExpect(jsonPath("$[0].jauge").value(3));
        assertThat(notifications(parc, "PROBLEME_VEHICULE")).isEqualTo(1);
        refuse(depart(parc, Map.of()), "CONTROLE_DEJA_FAIT");
        mvc.perform(get(url).with(en(chauffeur))).andExpect(jsonPath("$.actions.controler").value(false))
                .andExpect(jsonPath("$.etapes[-1:].nature").value("CONTROLE_DEPART"));

        horloge.avancer(H1.multipliedBy(3));
        retour(chauffeur, 1200, Map.of("VITRES", "Pare-brise fissuré", "CARROSSERIE", "Portière rayée")).andExpect(status().isOk());
        lire(chauffeur, url + "/controles").andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].points[?(@.point == 'CARROSSERIE')].nouveau").value(true))
                .andExpect(jsonPath("$[1].points[?(@.point == 'VITRES')].nouveau").value(false));
        // Le pare-brise était déjà signalé et pas encore traité : un seul nouveau signalement, pour la portière.
        assertThat(notifications(parc, "PROBLEME_VEHICULE")).isEqualTo(2);
        assertThat(signalements()).hasSize(2);
        assertThat(signalements().getLast()).contains("Carrosserie (bon au départ) : Portière rayée").doesNotContain("Pare-brise");
        lire(parc, "/api/vehicules/parc/" + v + "/controles").andExpect(jsonPath("$[0].moment").value("RETOUR"))
                .andExpect(jsonPath("$[1].moment").value("DEPART"));
        lire(chauffeur, "/api/vehicules/parc/" + v + "/controles").andExpect(status().isForbidden());
    }

    @Test
    void unProblemeTraiteQuiRevientEstSignaleDeNouveau() throws Exception {
        depart(chauffeur, Map.of("HUILE", "Niveau bas")).andExpect(status().isCreated());
        long signalement = jdbc.sql("SELECT id FROM vehicules.signalement_vehicule WHERE vehicule_id = ?").params(v).query(Long.class).single();
        envoyer(parc, "/api/vehicules/signalements/" + signalement + "/traitement", Map.of("suite", "Huile ajoutée")).andExpect(status().isOk());
        horloge.avancer(H1.multipliedBy(3));
        retour(chauffeur, 1200, Map.of("HUILE", "Encore bas")).andExpect(status().isOk());
        assertThat(signalements()).hasSize(2);
    }

    @Test
    void leControleDuRetourEstObligatoireEtComplet() throws Exception {
        horloge.avancer(H1.multipliedBy(3));
        refuse(envoyer(chauffeur, url + "/retour", Map.of("kilometrage", 1200)), "CHAMP_OBLIGATOIRE");
        Map<String, Object> incomplet = new HashMap<>(controle(Map.of()));
        incomplet.put("points", List.of(Map.of("point", "PNEUS", "etat", "BON")));
        refuse(envoyer(chauffeur, url + "/retour", Map.of("kilometrage", 1200, "controle", incomplet)), "CHAMP_OBLIGATOIRE");
        Map<String, Object> sansRemarque = new HashMap<>(controle(Map.of("PNEUS", " ")));
        refuse(envoyer(chauffeur, url + "/retour", Map.of("kilometrage", 1200, "controle", sansRemarque)), "CHAMP_OBLIGATOIRE");
        // Sans contrôle au départ, le retour reste possible, mais rien n'est dit nouveau.
        retour(chauffeur, 1200, Map.of("PNEUS", "Pneu lisse")).andExpect(status().isOk());
        lire(chauffeur, url + "/controles").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].points[0].etat").value("A_SIGNALER")).andExpect(jsonPath("$[0].points[0].nouveau").value(false));
    }

    @Test
    void leControleSeFaitAuPlusTotLaVeilleEtUnRetardSeVoit() throws Exception {
        long lointaine = demandeValidee(Duration.ofDays(3), Duration.ofDays(4));
        attribuer(lointaine, v, dossier).andExpect(status().isOk());
        refuse(envoyer(chauffeur, "/api/vehicules/demandes/" + lointaine + "/controle-depart", controle(Map.of())), "CONTROLE_FERME");
        envoyer(agent("x", autreDirection), url + "/controle-depart", controle(Map.of())).andExpect(status().isNotFound());
        horloge.avancer(H1.multipliedBy(4));
        depart(chauffeur, Map.of()).andExpect(status().isCreated()).andExpect(jsonPath("$[0].apresDepart").value(true));
        assertThat(signalements()).isEmpty();
    }

    @Test
    void leVehiculeChangeAvantLeDepartADeNouveauSonControle() throws Exception {
        depart(chauffeur, Map.of()).andExpect(status().isCreated());
        attribuer(mission, creerVehicule(50), dossier).andExpect(status().isOk()).andExpect(jsonPath("$.actions.controler").value(true));
        depart(chauffeur, Map.of()).andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void seulCeluiQuiAFaitLeControleChangeSesPhotos() throws Exception {
        long c = id(depart(chauffeur, Map.of()), "$[0].id");
        String photos = url + "/controles/" + c + "/photos";
        long p = id(joindre(chauffeur, photos).andExpect(status().isCreated()), "$.id");
        refuse(joindre(parc, photos), "CONTROLE_FERME");
        lire(parc, photos + "/" + p).andExpect(status().isOk()).andExpect(content().bytes(new byte[] {1, 2, 3}));
        lire(agent("x", autreDirection), photos + "/" + p).andExpect(status().isNotFound());
        supprimer(chauffeur, photos + "/" + p).andExpect(status().isNoContent());
        joindre(chauffeur, photos).andExpect(status().isCreated());
        horloge.avancer(H1.multipliedBy(3));
        retour(chauffeur, 1200, Map.of()).andExpect(status().isOk());
        // La mission finie, les photos du départ ne bougent plus.
        refuse(joindre(chauffeur, photos), "CONTROLE_FERME");
        lire(chauffeur, url + "/controles").andExpect(jsonPath("$[0].photos.length()").value(1))
                .andExpect(jsonPath("$[1].photosOuvertes").value(true));
    }

    private ResultActions depart(Utilisateur u, Map<String, String> problemes) throws Exception {
        return envoyer(u, url + "/controle-depart", controle(problemes));
    }

    private ResultActions retour(Utilisateur u, int km, Map<String, String> problemes) throws Exception {
        return envoyer(u, url + "/retour", Map.of("kilometrage", km, "controle", controle(problemes)));
    }

    private ResultActions lire(Utilisateur u, String adresse) throws Exception {
        return mvc.perform(get(adresse).with(en(u)));
    }

    private ResultActions joindre(Utilisateur u, String adresse) throws Exception {
        return mvc.perform(multipart(adresse).file(new MockMultipartFile("fichier", "avant.png", "image/png", new byte[] {1, 2, 3}))
                .with(en(u)).with(csrf()));
    }

    private List<String> signalements() {
        return jdbc.sql("SELECT description FROM vehicules.signalement_vehicule WHERE vehicule_id = ? ORDER BY id").params(v)
                .query(String.class).list();
    }
}
