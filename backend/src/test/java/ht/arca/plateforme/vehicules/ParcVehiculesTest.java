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
import ht.arca.plateforme.stock.depot.ArticleDepot;
import ht.arca.plateforme.stock.depot.CategorieArticleDepot;
import ht.arca.plateforme.stock.depot.MagasinDepot;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.vehicules.service.EcheanceVehicules;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Fiche d'un véhicule : affectations, compteur, entretiens et pièces, batteries et pneus, documents, échéances. */
class ParcVehiculesTest extends TestVehiculesBase {

    @Autowired EcheanceVehicules echeances;
    @Autowired MagasinDepot magasins;
    @Autowired ArticleDepot articles;
    @Autowired CategorieArticleDepot categoriesArticles;

    long v;
    String url;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        v = creerVehicule(10_000);
        url = "/api/vehicules/parc/" + v;
    }

    @Test
    void lePremierVehiculeRattacheLeParcAuServiceDuGestionnaire() throws Exception {
        rattacherLeParc(null);
        creerVehicule(5);
        mvc.perform(get("/api/vehicules/parametres").with(en(parc)))
                .andExpect(jsonPath("$.serviceGestionnaireId").value(logistique.getId()));
        Utilisateur autre = avecRole("autre", "GESTIONNAIRE_PARC", comptabilite);
        mvc.perform(get("/api/vehicules/parc").with(en(autre))).andExpect(status().isForbidden());
        mvc.perform(get("/api/vehicules/acces").with(en(autre))).andExpect(jsonPath("$.gerer").value(false))
                .andExpect(jsonPath("$.serviceDuParc").value(logistique.getLibelle()));
        mvc.perform(get("/api/vehicules/acces").with(en(parc))).andExpect(jsonPath("$.gerer").value(true))
                .andExpect(jsonPath("$.serviceDuParc").isEmpty());
        refuse(remplacer(parc, "/api/vehicules/parametres", Map.of("serviceGestionnaireId", comptabilite.getId(),
                "rappelKm", 500, "rappelJours", 14, "echeanceJours", 30)), "HORS_PERIMETRE");
        remplacer(parc, "/api/vehicules/parametres", Map.of("serviceGestionnaireId", logistique.getId(),
                "rappelKm", 800, "rappelJours", 10, "echeanceJours", 45)).andExpect(status().isOk())
                .andExpect(jsonPath("$.rappelKm").value(800));
    }

    @Test
    void modifierUnVehiculeEtRefuserUneDoublePlaque() throws Exception {
        Map<String, Object> s = saisieVehicule(10_000);
        s.put("couleur", "Blanc");
        s.put("version", 0);
        remplacer(parc, url, s).andExpect(status().isOk()).andExpect(jsonPath("$.couleur").value("Blanc"));
        Map<String, Object> double_ = saisieVehicule(0);
        double_.put("immatriculation", String.valueOf(s.get("immatriculation")).toLowerCase());
        refuse(envoyer(parc, "/api/vehicules/parc", double_), "IMMATRICULATION_PRISE");
        s.put("version", 0);
        remplacer(parc, url, s).andExpect(status().isConflict());
    }

    @Test
    void lAnneeNeDepassePasLAnneeEnCoursNiLAcquisitionAujourdhui() throws Exception {
        Map<String, Object> s = saisieVehicule(0);
        s.put("annee", aujourdhui().getYear() + 1);
        refuse(envoyer(parc, "/api/vehicules/parc", s), "NOMBRE_INVALIDE");
        s.put("annee", aujourdhui().getYear());
        s.put("dateAcquisition", aujourdhui().plusDays(1).toString());
        envoyer(parc, "/api/vehicules/parc", s).andExpect(status().isUnprocessableEntity());
        s.put("dateAcquisition", aujourdhui().toString());
        envoyer(parc, "/api/vehicules/parc", s).andExpect(status().isCreated());
    }

    @Test
    void unVehiculeAffecteBloqueLeDepartDeLAgentJusquALaRestitution() throws Exception {
        Utilisateur agent = agent("ag", logistique);
        long dossier = dossierDe(agent);
        envoyer(parc, url + "/affectation", Map.of("type", "AGENT", "agentId", dossier)).andExpect(status().isOk())
                .andExpect(jsonPath("$.affectation.beneficiaire").value("Marie Pierre"));
        assertThat(notifications(agent, "VEHICULE_AFFECTE")).isEqualTo(1);
        refuse(envoyer(parc, url + "/affectation", Map.of("type", "AGENT", "agentId", dossier)), "VEHICULE_AFFECTE");
        refuse(envoyer(parc, url + "/reforme", Map.of("date", aujourdhui().toString(), "decision", "D-1")), "VEHICULE_AFFECTE");
        mvc.perform(get("/api/vehicules/mes-vehicules").with(en(agent))).andExpect(jsonPath("$.vehicules[0].id").value(v));
        // L'agent relève lui-même le compteur (D-48), mais ne le corrige pas.
        envoyer(agent, url + "/releves", Map.of("kilometrage", 10_050)).andExpect(status().isCreated());
        envoyer(agent, url + "/correction-compteur", Map.of("kilometrage", 5, "motif", "x")).andExpect(status().isForbidden());

        envoyer(rh, "/api/rh/agents/" + dossier + "/depart", Map.of("date", aujourdhui().toString(), "motif", "DEMISSION"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/rh/agents/" + dossier + "/depart/biens").with(en(rh)))
                .andExpect(jsonPath("$[0].module").value("VEHICULES"));
        envoyer(rh, "/api/rh/agents/" + dossier + "/depart/cloture", Map.of()).andExpect(status().isUnprocessableContent());
        envoyer(parc, url + "/restitution", Map.of("observations", "Bon état")).andExpect(status().isOk());
        envoyer(rh, "/api/rh/agents/" + dossier + "/depart/cloture", Map.of()).andExpect(status().isOk());
        refuse(envoyer(parc, url + "/affectation", Map.of("type", "AGENT", "agentId", dossier)), "AGENT_INCONNU");
    }

    @Test
    void leCompteurNeReculeQueParUneCorrectionMotivee() throws Exception {
        envoyer(parc, url + "/releves", Map.of("kilometrage", 100_500)).andExpect(status().isCreated());
        refuse(envoyer(parc, url + "/releves", Map.of("kilometrage", 10_500)), "COMPTEUR_RECULE");
        refuse(envoyer(parc, url + "/correction-compteur", Map.of("kilometrage", 10_500)), "CHAMP_OBLIGATOIRE");
        envoyer(parc, url + "/correction-compteur", Map.of("kilometrage", 10_500, "motif", "Un zéro de trop")).andExpect(status().isOk());
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.kilometrage").value(10_500));
    }

    @Test
    void unEntretienRendLeVehiculeIndisponiblePuisFixeLeSuivant() throws Exception {
        String jour = aujourdhui().toString();
        long e = id(envoyer(parc, url + "/entretiens", Map.of("type", "VIDANGE", "travaux", "Vidange et filtres", "dateDebut", jour))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.statut").value("PLANIFIE")), "$.id");
        refuse(envoyer(parc, "/api/vehicules/entretiens/" + e + "/fin", Map.of("kilometrage", 10_020)), "PAS_EN_COURS");
        envoyer(parc, "/api/vehicules/entretiens/" + e + "/debut", Map.of()).andExpect(jsonPath("$.statut").value("EN_COURS"));
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.statut").value("EN_ENTRETIEN"));
        refuse(envoyer(parc, "/api/vehicules/entretiens/" + e + "/fin",
                Map.of("kilometrage", 10_020, "prochainKilometrage", 9_000)), "PROCHAIN_INVALIDE");
        envoyer(parc, "/api/vehicules/entretiens/" + e + "/fin", Map.of("kilometrage", 10_020, "cout", 7500.50,
                "prochainKilometrage", 15_000)).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("TERMINE"));
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.statut").value("EN_SERVICE"))
                .andExpect(jsonPath("$.kilometrage").value(10_020))
                .andExpect(jsonPath("$.echeances[0].etat").value("A_VENIR"));
        // À moins de 500 km : proche, puis dépassée (D-49).
        envoyer(parc, url + "/releves", Map.of("kilometrage", 14_600));
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.echeances[0].etat").value("PROCHE"));
        echeances.alerter();
        echeances.alerter();
        assertThat(notifications(parc, "ECHEANCE_VEHICULE")).isEqualTo(1);
        envoyer(parc, url + "/releves", Map.of("kilometrage", 15_000));
        echeances.alerter();
        assertThat(notifications(parc, "ECHEANCE_VEHICULE")).isEqualTo(2);
        supprimer(parc, "/api/vehicules/entretiens/" + e).andExpect(status().isUnprocessableContent());
    }

    @Test
    void pasDEntretienPrevuPendantUneMissionAttribuee() throws Exception {
        long d = demandeValidee(Duration.ofDays(2), Duration.ofDays(3));
        attribuer(d, v, null).andExpect(status().isOk());
        Map<String, Object> s = new HashMap<>(Map.of("type", "REVISION", "travaux", "Révision", "dateDebut", aujourdhui().plusDays(2).toString()));
        refuse(envoyer(parc, url + "/entretiens", s), "MISSION_PREVUE");
        refuse(envoyer(parc, url + "/affectation", Map.of("type", "DIRECTION", "directionId", da.getId())), "MISSION_PREVUE");
        s.put("dateDebut", aujourdhui().plusDays(10).toString());
        long e = id(envoyer(parc, url + "/entretiens", s).andExpect(status().isCreated()), "$.id");
        s.put("garage", "Garage central");
        remplacer(parc, "/api/vehicules/entretiens/" + e, s).andExpect(jsonPath("$.garage").value("Garage central"));
        supprimer(parc, "/api/vehicules/entretiens/" + e).andExpect(status().isNoContent());
        // Une panne avant la mission : l'accueil signale le véhicule à remplacer.
        envoyer(parc, url + "/statut", Map.of("statut", "HORS_SERVICE", "motif", "Panne")).andExpect(status().isOk());
        mvc.perform(get("/api/vehicules/tableau-de-bord").with(en(parc))).andExpect(status().isOk())
                .andExpect(jsonPath("$.missions[?(@.demande.id == " + d + ")].aReattribuer").value(true));
        long autre = creerVehicule(5);
        attribuer(d, autre, null).andExpect(status().isOk());
    }

    @Test
    void leDirecteurMetHorsServiceEtLuiSeulRevientSurSaDecision() throws Exception {
        String jour = aujourdhui().toString();
        Map<String, Object> retrait = Map.of("statut", "HORS_SERVICE", "motif", "Freins dangereux", "date", jour);
        Map<String, Object> retour = Map.of("statut", "EN_SERVICE");
        envoyer(directeurDj, url + "/statut", retrait).andExpect(status().isForbidden());
        refuse(envoyer(directeurDa, url + "/statut", Map.of("statut", "HORS_SERVICE")), "CHAMP_OBLIGATOIRE");
        refuse(envoyer(directeurDa, url + "/statut", Map.of("statut", "HORS_SERVICE", "motif", "x", "date",
                aujourdhui().plusDays(1).toString())), "DATE_FUTURE");
        envoyer(directeurDa, url + "/statut", retrait).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("HORS_SERVICE"))
                .andExpect(jsonPath("$.horsService.motif").value("Freins dangereux")).andExpect(jsonPath("$.horsService.parLeDirecteur").value(true))
                .andExpect(jsonPath("$.changeStatut").value(true)).andExpect(jsonPath("$.modifiable").value(false));
        assertThat(notifications(parc, "STATUT_VEHICULE")).isEqualTo(1);

        // Ni mission, ni bon ; un plein fait avant peut encore être saisi.
        Map<String, Object> bon = new HashMap<>(Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "coupures", Map.of("500", 1)));
        refuse(envoyer(parc, "/api/vehicules/bons", bon), "VEHICULE_HORS_SERVICE");
        bon.put("date", aujourdhui().minusDays(1).toString());
        envoyer(parc, "/api/vehicules/bons", bon).andExpect(status().isCreated());
        refuse(attribuer(demandeValidee(Duration.ofDays(1), Duration.ofDays(2)), v, null), "VEHICULE_INDISPONIBLE");

        // La logistique peut le faire réparer, mais pas le remettre en service.
        envoyer(parc, url + "/statut", retour).andExpect(status().isForbidden());
        long e = id(envoyer(parc, url + "/entretiens", Map.of("type", "REVISION", "travaux", "Freins", "dateDebut", jour, "enCours", true))
                .andExpect(status().isCreated()), "$.id");
        refuse(envoyer(directeurDa, url + "/statut", retour), "EN_ENTRETIEN");
        envoyer(parc, "/api/vehicules/entretiens/" + e + "/fin", Map.of("dateFin", jour, "kilometrage", 90_000)).andExpect(status().isOk());
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.statut").value("HORS_SERVICE")).andExpect(jsonPath("$.changeStatut").value(false));
        envoyer(directeurDa, url + "/statut", retour).andExpect(jsonPath("$.statut").value("EN_SERVICE")).andExpect(jsonPath("$.horsService").isEmpty());
        // Ce que la logistique décide, elle le défait.
        envoyer(parc, url + "/statut", retrait).andExpect(jsonPath("$.horsService.parLeDirecteur").value(false));
        envoyer(parc, url + "/statut", retour).andExpect(jsonPath("$.statut").value("EN_SERVICE"));
    }

    @Test
    void pneusBatteriesEtDocumentsSeModifientEtSeSuppriment() throws Exception {
        LocalDate jour = aujourdhui();
        refuse(envoyer(parc, url + "/remplacements", Map.of("type", "PNEU", "date", jour.toString())), "CHAMP_OBLIGATOIRE");
        long r = id(envoyer(parc, url + "/remplacements", Map.of("type", "BATTERIE", "date", jour.minusYears(2).toString(),
                "prochaineDate", jour.minusDays(1).toString())).andExpect(status().isCreated()), "$.id");
        long a = id(envoyer(parc, url + "/documents", Map.of("type", "ASSURANCE", "organisme", "OAVCT",
                "dateEcheance", jour.plusDays(20).toString())).andExpect(status().isCreated()), "$.id");
        mvc.perform(get("/api/vehicules/echeances").with(en(directeurDa)))
                .andExpect(jsonPath("$[?(@.nature == 'REMPLACEMENT' && @.objetId == " + r + ")].etat").value("DEPASSEE"))
                .andExpect(jsonPath("$[?(@.nature == 'DOCUMENT' && @.objetId == " + a + ")].etat").value("PROCHE"));
        // Une assurance renouvelée remplace l'ancienne.
        envoyer(parc, url + "/documents", Map.of("type", "ASSURANCE", "dateEcheance", jour.plusYears(1).toString()));
        mvc.perform(get("/api/vehicules/echeances").with(en(parc)))
                .andExpect(jsonPath("$[?(@.nature == 'DOCUMENT' && @.objetId == " + a + ")]").isEmpty());
        remplacer(parc, "/api/vehicules/remplacements/" + r, Map.of("type", "BATTERIE", "date", jour.toString(), "reference", "N70"))
                .andExpect(jsonPath("$.reference").value("N70"));
        remplacer(parc, "/api/vehicules/documents/" + a, Map.of("type", "ASSURANCE", "numero", "P-1", "dateEcheance", jour.toString()))
                .andExpect(jsonPath("$.numero").value("P-1"));
        supprimer(directeurDa, "/api/vehicules/documents/" + a).andExpect(status().isForbidden());
        supprimer(parc, "/api/vehicules/documents/" + a).andExpect(status().isNoContent());
        supprimer(parc, "/api/vehicules/remplacements/" + r).andExpect(status().isNoContent());
    }

    @Test
    void unPapierSeScanneSeConsulteEtSeRemplace() throws Exception {
        String papier = "/api/vehicules/documents/" + id(envoyer(parc, url + "/documents", Map.of("type", "VITRES_TEINTEES",
                "dateEcheance", aujourdhui().plusYears(1).toString())).andExpect(status().isCreated()), "$.id");
        refuse(scanner(parc, papier, "text/html"), "TYPE_REFUSE");
        scanner(directeurDa, papier, "application/pdf").andExpect(status().isForbidden());
        String scan = papier + "/scans/" + id(scanner(parc, papier, "application/pdf").andExpect(status().isCreated()), "$.id");
        scanner(parc, papier, "image/jpeg").andExpect(status().isCreated());
        mvc.perform(get(url).with(en(directeurDa))).andExpect(jsonPath("$.documents[0].scans.length()").value(2));

        mvc.perform(get(scan).with(en(directeurDa))).andExpect(status().isOk()).andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(new byte[] {1, 2, 3})).andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get(scan).with(en(agent("sansdroit", logistique)))).andExpect(status().isForbidden());

        supprimer(directeurDa, scan).andExpect(status().isForbidden());
        supprimer(parc, scan).andExpect(status().isNoContent());
        mvc.perform(get(scan).with(en(parc))).andExpect(status().isNotFound());
        // Le papier emporte les scans qui restent.
        supprimer(parc, papier).andExpect(status().isNoContent());
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.documents").isEmpty());
    }

    @Test
    void leVehiculeAUneSeulePhoto() throws Exception {
        String photo = url + "/photo";
        mvc.perform(get(photo).with(en(parc))).andExpect(status().isNotFound());
        refuse(envoyerFichier(parc, photo, "application/pdf"), "TYPE_REFUSE");
        long premiere = id(envoyerFichier(parc, photo, "image/png").andExpect(status().isCreated()), "$.id");
        long seconde = id(envoyerFichier(parc, photo, "image/jpeg").andExpect(status().isCreated()), "$.id");
        assertThat(seconde).isNotEqualTo(premiere);
        mvc.perform(get(url).with(en(directeurDa))).andExpect(jsonPath("$.photo.id").value(seconde));
        mvc.perform(get(photo).with(en(directeurDa))).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
        supprimer(directeurDa, photo).andExpect(status().isForbidden());
        supprimer(parc, photo).andExpect(status().isNoContent());
        mvc.perform(get(url).with(en(parc))).andExpect(jsonPath("$.photo").isEmpty());
    }

    private ResultActions scanner(Utilisateur u, String papier, String type) throws Exception {
        return envoyerFichier(u, papier + "/scans", type);
    }

    private ResultActions envoyerFichier(Utilisateur u, String adresse, String type) throws Exception {
        return mvc.perform(multipart(adresse).file(new MockMultipartFile("fichier", "assurance.pdf", type, new byte[] {1, 2, 3}))
                .with(en(u)).with(csrf()));
    }

    @Test
    void leCompteurNonReleveDepuisUnMoisEstRappeleAuGestionnaireEtALAgent() throws Exception {
        Utilisateur agent = agent("ag", logistique);
        envoyer(parc, url + "/affectation", Map.of("type", "AGENT", "agentId", dossierDe(agent))).andExpect(status().isOk());
        echeances.alerter();
        assertThat(notifications(agent, "RELEVE_A_FAIRE")).isZero();
        horloge.avancer(Duration.ofDays(33));
        echeances.alerter();
        assertThat(notifications(agent, "RELEVE_A_FAIRE")).isEqualTo(1);
        assertThat(notifications(parc, "ECHEANCE_VEHICULE")).isPositive();
    }

    @Test
    void laReceptionEstCompleteEtGardeSesPapiers() throws Exception {
        for (String champ : List.of("modeAcquisition", "dateReception", "etatReception", "recuParId")) {
            Map<String, Object> s = saisieVehicule(120);
            s.remove(champ);
            refuse(envoyer(parc, "/api/vehicules/parc", s), "CHAMP_OBLIGATOIRE");
        }
        Map<String, Object> s = saisieVehicule(120);
        s.put("modeAcquisition", "DON");
        s.put("dateAcquisition", aujourdhui().toString());
        s.put("dateReception", aujourdhui().minusDays(1).toString());
        refuse(envoyer(parc, "/api/vehicules/parc", s), "DATES_INVALIDES");
        s.remove("dateAcquisition");
        String fiche = "/api/vehicules/parc/" + id(envoyer(parc, "/api/vehicules/parc", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.reception.mode").value("DON")).andExpect(jsonPath("$.reception.kilometrage").value(120))
                .andExpect(jsonPath("$.reception.recuPar").isNotEmpty()), "$.id");
        String papiers = fiche + "/reception/fichiers";
        envoyerFichier(directeurDa, papiers, "application/pdf").andExpect(status().isCreated());
        String papier = papiers + "/" + id(envoyerFichier(parc, papiers, "application/pdf").andExpect(status().isCreated()), "$.id");
        mvc.perform(get(papier).with(en(directeurDa))).andExpect(status().isOk());
        mvc.perform(get(papier).with(en(directeurDj))).andExpect(status().isForbidden());
        supprimer(parc, papier).andExpect(status().isNoContent());

        // La logistique ou son directeur enregistre, l'un comme l'autre ; pas un autre directeur.
        envoyer(directeurDa, "/api/vehicules/parc", saisieVehicule(10)).andExpect(status().isCreated());
        envoyer(directeurDj, "/api/vehicules/parc", saisieVehicule(10)).andExpect(status().isForbidden());

        // Un véhicule d'avant SIGA s'enregistre même si personne ne connaît sa réception.
        Map<String, Object> ancien = saisieVehicule(90_000);
        List.of("dateReception", "etatReception", "recuParId").forEach(ancien::remove);
        ancien.put("modeAcquisition", "DEJA_AU_PARC");
        envoyer(parc, "/api/vehicules/parc", ancien).andExpect(status().isCreated()).andExpect(jsonPath("$.reception.kilometrage").isEmpty());
    }

    @Test
    void unVehiculeRecuSansPlaqueSEnregistreAvecSonChassis() throws Exception {
        Map<String, Object> s = saisieVehicule(5);
        s.put("plaqueEnAttente", true);
        refuse(envoyer(parc, "/api/vehicules/parc", s), "CHAMP_OBLIGATOIRE");
        String chassis = "JT" + UUID.randomUUID().toString().substring(0, 13);
        s.put("numeroChassis", chassis);
        String fiche = "/api/vehicules/parc/" + id(envoyer(parc, "/api/vehicules/parc", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.plaqueEnAttente").value(true))
                .andExpect(jsonPath("$.immatriculation").value("ATTENTE " + chassis.substring(7).toUpperCase())), "$.id");
        s.put("plaqueEnAttente", false);
        s.put("version", 0);
        remplacer(parc, fiche, s).andExpect(status().isOk()).andExpect(jsonPath("$.plaqueEnAttente").value(false))
                .andExpect(jsonPath("$.immatriculation").value(String.valueOf(s.get("immatriculation")).toUpperCase()));
    }

    @Test
    void laReformeFigeLaFiche() throws Exception {
        envoyer(parc, url + "/reforme", Map.of("date", aujourdhui().toString(), "decision", "Note 12", "motif", "Accident"))
                .andExpect(jsonPath("$.statut").value("REFORME")).andExpect(jsonPath("$.modifiable").value(false));
        refuse(remplacer(parc, url, saisieVehicule(1)), "VEHICULE_REFORME");
        refuse(envoyer(parc, url + "/releves", Map.of("kilometrage", 20_000)), "VEHICULE_REFORME");
    }

    @Test
    void lesPiecesDUnEntretienSortentDuStock() throws Exception {
        Magasin magasin = magasins.findFirstByActifTrueOrderById()
                .orElseGet(() -> magasins.save(new Magasin("MAG-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                        "Magasin principal", logistique.getId())));
        Utilisateur magasinier = avecRole("mag", "GESTIONNAIRE_STOCK", directions.findById(magasin.getDirectionId()).orElseThrow());
        Article filtre = articles.save(new Article("ART-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                "Filtre à huile", categoriesArticles.trouverParCode("BUREAU").orElseThrow(), "pièce", 0));
        envoyer(magasinier, "/api/stock/magasins/" + magasin.getId() + "/entrees", Map.of("fournisseur", "Auto Pièces",
                "dateReception", LocalDate.now().minusDays(1).toString(),
                "lignes", List.of(Map.of("articleId", filtre.getId(), "quantite", 3)))).andExpect(status().isCreated());
        long e = id(envoyer(parc, url + "/entretiens", Map.of("type", "VIDANGE", "travaux", "Vidange", "dateDebut",
                aujourdhui().toString(), "enCours", true)).andExpect(jsonPath("$.statut").value("EN_COURS")), "$.id");
        long p = id(envoyer(parc, "/api/vehicules/entretiens/" + e + "/pieces", Map.of("articleId", filtre.getId(), "quantite", 2))
                .andExpect(status().isCreated()), "$[0].id");
        assertThat(notifications(magasinier, "PIECE_A_SERVIR")).isEqualTo(1);
        mvc.perform(get("/api/vehicules/pieces-a-servir").with(en(magasinier)))
                .andExpect(jsonPath("$[?(@.id == " + p + ")].article").value("Filtre à huile"));
        envoyer(parc, "/api/vehicules/pieces/" + p + "/service", Map.of()).andExpect(status().isForbidden());
        envoyer(magasinier, "/api/vehicules/pieces/" + p + "/service", Map.of()).andExpect(status().isNoContent());
        refuse(envoyer(magasinier, "/api/vehicules/pieces/" + p + "/refus", Map.of("texte", "x")), "DEJA_TRAITEE");
        assertThat(jdbc.sql("SELECT quantite FROM stock.stock_article WHERE magasin_id = ? AND article_id = ?")
                .params(magasin.getId(), filtre.getId()).query(Integer.class).single()).isEqualTo(1);
        assertThat(notifications(parc, "PIECE_SERVIE")).isEqualTo(1);
        mvc.perform(get("/api/vehicules/entretiens/" + e + "/pieces").with(en(directeurDa)))
                .andExpect(jsonPath("$[0].statut").value("SERVIE"));
    }
}
