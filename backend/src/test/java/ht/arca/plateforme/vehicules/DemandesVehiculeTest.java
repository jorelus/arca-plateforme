package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Demandes de véhicule : circuit D-51 et D-52, attribution sans double réservation (RG-29), retour (D-48). */
class DemandesVehiculeTest extends TestVehiculesBase {

    static final Duration H1 = Duration.ofHours(1);
    static final Duration J1 = Duration.ofDays(1);
    static final Duration J2 = Duration.ofDays(2);
    static final Duration J3 = Duration.ofDays(3);

    @BeforeEach
    void preparer() {
        organigrammeVehicules();
    }

    @Test
    void laDemandeDUnChefPasseParSonDirecteurPuisParLeDirecteurAdministratif() throws Exception {
        long d = demander(chef, J1, J2);
        String url = "/api/vehicules/demandes/" + d;
        assertThat(notifications(directeurDj, "DEMANDE_VEHICULE_A_VALIDER")).isEqualTo(1);
        assertThat(notifications(directeurDa, "DEMANDE_VEHICULE_A_VALIDER")).isZero();
        envoyer(chef, url + "/validation", Map.of()).andExpect(status().isForbidden());
        envoyer(directeurDa, url + "/validation", Map.of()).andExpect(status().isForbidden());
        refuse(attribuer(d, creerVehicule(100), null), "NON_ATTRIBUABLE");

        mvc.perform(get("/api/vehicules/demandes?vue=A_VALIDER").with(en(directeurDj)))
                .andExpect(jsonPath("$.elements[?(@.id == " + d + ")]").isNotEmpty());
        envoyer(directeurDj, url + "/validation", Map.of("texte", "D'accord"))
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE_DIRECTION"));
        envoyer(directeurDj, url + "/validation", Map.of()).andExpect(status().isForbidden());
        assertThat(notifications(directeurDa, "DEMANDE_VEHICULE_A_VALIDER")).isEqualTo(1);
        mvc.perform(get("/api/vehicules/demandes?vue=A_VALIDER").with(en(directeurDa)))
                .andExpect(jsonPath("$.elements[?(@.id == " + d + ")]").isNotEmpty());
        envoyer(directeurDa, url + "/validation", Map.of()).andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
        assertThat(notifications(parc, "VEHICULE_A_ATTRIBUER")).isEqualTo(1);
        assertThat(notifications(chef, "DEMANDE_VEHICULE_VALIDEE")).isEqualTo(1);
    }

    @Test
    void directeurEtAdjointSontValidesDOfficePourLeurDirectionSeulement() throws Exception {
        for (Utilisateur u : new Utilisateur[] {directeurDj, adjointDj}) {
            envoyer(u, "/api/vehicules/demandes", saisieDemande(J1, J2)).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.demande.statut").value("VALIDEE_DIRECTION"));
        }
        // Le directeur administratif : sa demande va droit au gestionnaire du parc.
        envoyer(directeurDa, "/api/vehicules/demandes", saisieDemande(J1, J2))
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
        Map<String, Object> ailleurs = saisieDemande(J1, J2);
        ailleurs.put("directionId", da.getId());
        envoyer(directeurDj, "/api/vehicules/demandes", ailleurs).andExpect(status().isForbidden());
    }

    @Test
    void leDirecteurAdministratifDonneLesDeuxValidationsPourSesServices() throws Exception {
        Utilisateur chefDa = avecRole("cda", "CHEF_SERVICE", comptabilite);
        long d = demander(chefDa, J1, J2);
        envoyer(directeurDa, "/api/vehicules/demandes/" + d + "/validation", Map.of())
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE"))
                .andExpect(jsonPath("$.etapes.length()").value(3));
    }

    @Test
    void leGestionnaireDuParcDemandePourLuiOuAuNomDUneEntite() throws Exception {
        // Pour lui-même : le directeur administratif, dont relève la logistique, donne les deux validations.
        long mienne = demander(parc, J1, J2);
        envoyer(parc, "/api/vehicules/demandes/" + mienne + "/validation", Map.of()).andExpect(status().isForbidden());
        envoyer(directeurDa, "/api/vehicules/demandes/" + mienne + "/validation", Map.of())
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE"));

        // Au nom d'une direction : son directeur d'abord, puis le directeur administratif.
        Map<String, Object> s = saisieDemande(J1, J2);
        s.put("directionId", autreDirection.getId());
        String url = "/api/vehicules/demandes/" + id(envoyer(parc, "/api/vehicules/demandes", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.statut").value("SOUMISE")), "$.demande.id");
        assertThat(notifications(directeurDj, "DEMANDE_VEHICULE_A_VALIDER")).isEqualTo(1);
        envoyer(directeurDa, url + "/validation", Map.of()).andExpect(status().isForbidden());
        envoyer(directeurDj, url + "/validation", Map.of()).andExpect(jsonPath("$.demande.statut").value("VALIDEE_DIRECTION"));
        envoyer(directeurDa, url + "/validation", Map.of()).andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
    }

    @Test
    void sansDirecteurDesigneLaDemandeDuParcVaAuDirecteurAdministratif() throws Exception {
        Map<String, Object> s = saisieDemande(J1, J2);
        s.put("directionId", dg().getId());
        String url = "/api/vehicules/demandes/" + id(envoyer(parc, "/api/vehicules/demandes", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE_DIRECTION"))
                .andExpect(jsonPath("$.etapes.length()").value(1)), "$.demande.id");
        assertThat(notifications(directeurDa, "DEMANDE_VEHICULE_A_VALIDER")).isEqualTo(1);
        envoyer(directeurDa, url + "/validation", Map.of()).andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
    }

    @Test
    void unVehiculeNEstJamaisReserveDeuxFois() throws Exception {
        long v = creerVehicule(1000);
        long premiere = demandeValidee(J1, J2);
        attribuer(premiere, v, null).andExpect(status().isOk()).andExpect(jsonPath("$.demande.statut").value("ATTRIBUEE"));
        assertThat(notifications(directeurDj, "VEHICULE_ATTRIBUE")).isEqualTo(1);

        long chevauche = demandeValidee(J1.plus(H1), J3);
        refuse(attribuer(chevauche, v, null), "VEHICULE_INDISPONIBLE");
        mvc.perform(get("/api/vehicules/demandes/" + chevauche + "/vehicules").with(en(parc)))
                .andExpect(jsonPath("$[?(@.id == " + v + " && @.empechement != null)]").isNotEmpty());
        long suivante = demandeValidee(J2, J3);
        attribuer(suivante, v, null).andExpect(status().isOk());

        // Annulée avant le départ, la première libère le véhicule.
        envoyer(directeurDj, "/api/vehicules/demandes/" + premiere + "/annulation", Map.of("texte", "Reportée"))
                .andExpect(jsonPath("$.demande.statut").value("ANNULEE"));
        assertThat(notifications(parc, "MISSION_ANNULEE")).isEqualTo(1);
        attribuer(demandeValidee(J1, J1.plus(H1)), v, null).andExpect(status().isOk());
    }

    @Test
    void unRetourEnRetardOccupeEncoreLeVehicule() throws Exception {
        long v = creerVehicule(1000);
        long mission = demandeValidee(H1, H1.multipliedBy(2));
        attribuer(mission, v, null).andExpect(status().isOk());
        long suivante = demandeValidee(H1.multipliedBy(3), H1.multipliedBy(5));
        horloge.avancer(H1.multipliedBy(4));
        refuse(attribuer(suivante, v, null), "VEHICULE_INDISPONIBLE");
    }

    @Test
    void lesEmpechementsDuVehicule() throws Exception {
        long d = demandeValidee(J1, J2);
        long affecte = creerVehicule(10);
        envoyer(parc, "/api/vehicules/parc/" + affecte + "/affectation", Map.of("type", "DIRECTION", "directionId", da.getId()))
                .andExpect(status().isOk());
        refuse(attribuer(d, affecte, null), "VEHICULE_INDISPONIBLE");
        long horsService = creerVehicule(10);
        envoyer(parc, "/api/vehicules/parc/" + horsService + "/statut", Map.of("statut", "HORS_SERVICE", "motif", "Panne")).andExpect(status().isOk());
        refuse(attribuer(d, horsService, null), "VEHICULE_INDISPONIBLE");
        long auGarage = creerVehicule(10);
        envoyer(parc, "/api/vehicules/parc/" + auGarage + "/entretiens", Map.of("type", "VIDANGE", "travaux", "Vidange",
                "dateDebut", aujourdhui().plusDays(1).toString())).andExpect(status().isCreated());
        refuse(attribuer(d, auGarage, null), "VEHICULE_INDISPONIBLE");
        Map<String, Object> moto = saisieVehicule(10);
        moto.put("places", 2);
        refuse(attribuer(d, id(envoyer(parc, "/api/vehicules/parc", moto), "$.id"), null), "VEHICULE_INDISPONIBLE");
    }

    @Test
    void leChauffeurEstObligatoireSiDemandeEtNeConduitQuUneMissionALaFois() throws Exception {
        Utilisateur chauffeur = agent("chf", logistique);
        long dossier = dossierDe(chauffeur);
        Map<String, Object> s = saisieDemande(J1, J2);
        s.put("avecChauffeur", true);
        long d = id(envoyer(directeurDa, "/api/vehicules/demandes", s).andExpect(status().isCreated()), "$.demande.id");
        refuse(attribuer(d, creerVehicule(10), null), "CHAUFFEUR_OBLIGATOIRE");
        attribuer(d, creerVehicule(10), dossier).andExpect(status().isOk());
        assertThat(notifications(chauffeur, "MISSION_CONFIEE")).isEqualTo(1);
        refuse(attribuer(demandeValidee(J1, J2), creerVehicule(10), dossier), "CHAUFFEUR_INDISPONIBLE");
        mvc.perform(get("/api/vehicules/mes-vehicules").with(en(chauffeur)))
                .andExpect(jsonPath("$.missions[0].demande.id").value(d))
                .andExpect(jsonPath("$.missions[0].retour").value(false));
        mvc.perform(get("/api/vehicules/demandes/" + d).with(en(chauffeur))).andExpect(status().isOk());
    }

    @Test
    void leChauffeurReleveLeKilometrageAuRetour() throws Exception {
        Utilisateur chauffeur = agent("chf", logistique);
        long v = creerVehicule(1000);
        long d = demandeValidee(H1, J1);
        attribuer(d, v, dossierDe(chauffeur)).andExpect(status().isOk());
        String url = "/api/vehicules/demandes/" + d + "/retour";
        refuse(envoyer(chauffeur, url, Map.of("kilometrage", 1200)), "PAS_EN_MISSION");
        horloge.avancer(H1.multipliedBy(3));
        refuse(envoyer(directeurDj, "/api/vehicules/demandes/" + d + "/annulation", Map.of()), "ANNULATION_IMPOSSIBLE");
        refuse(attribuer(d, creerVehicule(10), null), "MISSION_COMMENCEE");
        envoyer(agent("x", autreDirection), url, Map.of("kilometrage", 1200)).andExpect(status().isNotFound());
        refuse(envoyer(chauffeur, url, Map.of("kilometrage", 900, "controle", controle(Map.of()))), "COMPTEUR_RECULE");
        envoyer(chauffeur, url, Map.of("kilometrage", 1230, "probleme", "Frein qui grince", "controle", controle(Map.of()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("CLOTUREE"))
                .andExpect(jsonPath("$.kilometrageDepart").value(1000)).andExpect(jsonPath("$.kilometrageRetour").value(1230));
        assertThat(notifications(parc, "PROBLEME_VEHICULE")).isEqualTo(1);
        mvc.perform(get("/api/vehicules/parc/" + v).with(en(parc))).andExpect(jsonPath("$.kilometrage").value(1230))
                .andExpect(jsonPath("$.releves[0].origine").value("MISSION"));
    }

    @Test
    void leDemandeurModifieTantQuePersonneNaExamine() throws Exception {
        long d = demander(chef, J1, J2);
        Map<String, Object> s = saisieDemande(J1, J3);
        s.put("destination", "Jacmel");
        remplacer(chef, "/api/vehicules/demandes/" + d, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.destination").value("Jacmel"));
        remplacer(directeurDj, "/api/vehicules/demandes/" + d, s).andExpect(status().isForbidden());
        envoyer(directeurDj, "/api/vehicules/demandes/" + d + "/validation", Map.of()).andExpect(status().isOk());
        refuse(remplacer(chef, "/api/vehicules/demandes/" + d, s), "DEJA_TRAITEE");
    }

    @Test
    void leRefusEstMotiveEtLesDatesSontControlees() throws Exception {
        long d = demander(chef, J1, J2);
        refuse(envoyer(directeurDj, "/api/vehicules/demandes/" + d + "/refus", Map.of()), "CHAMP_OBLIGATOIRE");
        envoyer(directeurDj, "/api/vehicules/demandes/" + d + "/refus", Map.of("texte", "Mission reportée"))
                .andExpect(jsonPath("$.demande.statut").value("REFUSEE"));
        assertThat(notifications(chef, "DEMANDE_VEHICULE_REFUSEE")).isEqualTo(1);
        refuse(envoyer(chef, "/api/vehicules/demandes", saisieDemande(J2, J1)), "DATES_INVALIDES");
        refuse(envoyer(chef, "/api/vehicules/demandes", saisieDemande(J1.negated(), J1)), "DATE_PASSEE");
        rattacherLeParc(null);
        refuse(envoyer(chef, "/api/vehicules/demandes", new HashMap<>(saisieDemande(J1, J2))), "PARC_NON_CONFIGURE");
    }

    @Test
    void chacunNeVoitQueLesDemandesDeSaDirection() throws Exception {
        long d = demander(chef, J1, J2);
        Utilisateur chefDa = avecRole("cda", "CHEF_SERVICE", comptabilite);
        mvc.perform(get("/api/vehicules/demandes/" + d).with(en(chefDa))).andExpect(status().isNotFound());
        for (Utilisateur u : new Utilisateur[] {directeurDj, adjointDj, directeurDa, parc}) {
            mvc.perform(get("/api/vehicules/demandes/" + d).with(en(u))).andExpect(status().isOk());
            mvc.perform(get("/api/vehicules/demandes?vue=TOUTES&statut=SOUMISE&taille=100").with(en(u)))
                    .andExpect(jsonPath("$.elements[?(@.id == " + d + ")]").isNotEmpty());
        }
        mvc.perform(get("/api/vehicules/demandes?vue=TOUTES").with(en(chefDa)))
                .andExpect(jsonPath("$.elements[?(@.id == " + d + ")]").isEmpty());
    }
}
