package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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

/** Demande de réparation : de la demande du chauffeur au retour du garage, et qui décide selon le devis. */
class ReparationsTest extends TestVehiculesBase {

    static final String MONTANTS = "/api/vehicules/parametres/reparations";

    long v;
    String fiche;
    Utilisateur dg;
    Utilisateur dga;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        v = creerVehicule(10_000);
        fiche = "/api/vehicules/parc/" + v;
        dg = avecRole("dg", "DIRECTION_GENERALE", null);
        dga = avecRole("dga", "DGA", null);
        deleguerLaSignature(dg, dga, "VEHICULES_REPARATION_DECIDER");
    }

    @Test
    void leChauffeurDemandeEtLeVehiculeRevientDuGarageAvecSonCout() throws Exception {
        Utilisateur chauffeur = agent("ch", logistique);
        long dossier = dossierDe(chauffeur);
        envoyer(chauffeur, fiche + "/reparations", Map.of("probleme", "Freins")).andExpect(status().isNotFound());
        envoyer(parc, fiche + "/affectation", Map.of("type", "AGENT", "agentId", dossier)).andExpect(status().isOk());
        lire(chauffeur, "/api/vehicules/reparations/vehicules").andExpect(jsonPath("$.length()").value(1));
        refuse(envoyer(chauffeur, fiche + "/reparations", Map.of()), "CHAMP_OBLIGATOIRE");
        String d = demande(chauffeur, Map.of("probleme", "Freins", "immobilise", true));
        lire(parc, fiche).andExpect(jsonPath("$.statut").value("HORS_SERVICE"));
        assertThat(notifications(parc, "REPARATION_A_EXAMINER")).isEqualTo(1);
        refuse(envoyer(parc, fiche + "/reparations", Map.of("probleme", "Encore")), "DEMANDE_OUVERTE");
        lire(chef, d).andExpect(status().isNotFound());
        remplacer(chauffeur, d, Map.of("probleme", "Freins et bruit", "immobilise", true)).andExpect(jsonPath("$.probleme").value("Freins et bruit"));

        // Photo du demandeur, devis de la logistique : chacun joint ce qui lui revient.
        joindre(chauffeur, d, "PHOTO").andExpect(status().isCreated());
        refuse(joindre(chauffeur, d, "DEVIS"), "FICHIER_IMPOSSIBLE");
        joindre(parc, d, "DEVIS").andExpect(status().isCreated());
        refuse(joindre(parc, d, "FACTURE"), "FICHIER_IMPOSSIBLE");

        // Aucun montant réglé : le directeur administratif valide tout.
        remplacer(chauffeur, d + "/devis", devis(5_000)).andExpect(status().isForbidden());
        remplacer(parc, d + "/devis", devis(5_000)).andExpect(jsonPath("$.statut").value("A_VALIDER_DAB"));
        assertThat(notifications(directeurDa, "REPARATION_A_VALIDER")).isEqualTo(1);
        refuse(remplacer(chauffeur, d, Map.of("probleme", "Autre")), "ETAPE_IMPOSSIBLE");
        envoyer(parc, d + "/validation", Map.of()).andExpect(status().isForbidden());
        refuse(envoyer(parc, d + "/garage", Map.of()), "ETAPE_IMPOSSIBLE");
        envoyer(directeurDa, d + "/validation", Map.of()).andExpect(jsonPath("$.statut").value("VALIDEE"));
        refuse(joindre(parc, d, "DEVIS"), "FICHIER_IMPOSSIBLE");
        refuse(remplacer(parc, d + "/devis", devis(90_000)), "ETAPE_IMPOSSIBLE");

        envoyer(parc, d + "/garage", Map.of("sortiePrevue", aujourdhui().plusDays(3).toString())).andExpect(jsonPath("$.statut").value("EN_REPARATION"))
                .andExpect(jsonPath("$.statutVehicule").value("EN_ENTRETIEN"));
        refuse(attribuer(demandeValidee(Duration.ofDays(1), Duration.ofDays(2)), v, null), "VEHICULE_INDISPONIBLE");
        joindre(parc, d, "FACTURE").andExpect(status().isCreated());
        Map<String, Object> retour = new HashMap<>(Map.of("kilometrage", 10_020, "travaux", "Freins changés",
                "pieces", List.of(Map.of("type", "FREINS", "quantite", 4))));
        refuse(envoyer(parc, d + "/retour", retour), "CHAMP_OBLIGATOIRE");
        retour.put("cout", 7_500);
        envoyer(parc, d + "/retour", retour).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("TERMINEE"))
                .andExpect(jsonPath("$.statutVehicule").value("EN_SERVICE")).andExpect(jsonPath("$.auGarage.cout").value(7_500.0))
                .andExpect(jsonPath("$.photos.length()").value(1)).andExpect(jsonPath("$.factures.length()").value(1));
        assertThat(notifications(chauffeur, "REPARATION_TERMINEE")).isEqualTo(1);
        assertThat(notifications(directeurDa, "REPARATION_DEPASSE_DEVIS")).isEqualTo(1);
        // Le coût ne se compte qu'une fois, avec les pièces.
        lire(parc, fiche + "/couts").andExpect(jsonPath("$[0].cout.total").value(7_500.0));
        lire(parc, fiche).andExpect(jsonPath("$.remplacements[0].type").value("FREINS"));
        demande(chauffeur, Map.of("probleme", "Climatisation"));
    }

    @Test
    void lesMontantsDuDirecteurDisentQuiDecide() throws Exception {
        remplacer(parc, MONTANTS, Map.of("limiteLogistique", 10_000)).andExpect(status().isForbidden());
        refuse(remplacer(directeurDa, MONTANTS, Map.of("limiteLogistique", 10_000, "limiteDab", 9_000)), "LIMITES_INVALIDES");
        String ancienne = demande(parc, Map.of("probleme", "Déposée avant"));
        remplacer(directeurDa, MONTANTS, Map.of("limiteLogistique", 10_000, "limiteDab", 100_000)).andExpect(status().isOk())
                .andExpect(jsonPath("$.limiteDab").value(100_000)).andExpect(jsonPath("$.regleLimites").value(true));
        // Une demande déposée avant garde les anciens montants.
        remplacer(parc, ancienne + "/devis", devis(500)).andExpect(jsonPath("$.statut").value("A_VALIDER_DAB"));
        refuse(envoyer(directeurDa, ancienne + "/refus", Map.of()), "CHAMP_OBLIGATOIRE");
        envoyer(directeurDa, ancienne + "/refus", Map.of("texte", "Pas urgent")).andExpect(jsonPath("$.statut").value("REFUSEE"));

        String petite = demande(parc, Map.of("probleme", "Ampoule"));
        remplacer(parc, petite + "/devis", devis(10_000)).andExpect(jsonPath("$.statut").value("VALIDEE"));
        envoyer(parc, petite + "/annulation", Map.of("texte", "Fait sur place")).andExpect(jsonPath("$.statut").value("ANNULEE"));

        String moyenne = demande(parc, Map.of("probleme", "Embrayage"));
        remplacer(parc, moyenne + "/devis", devis(100_000)).andExpect(jsonPath("$.statut").value("A_VALIDER_DAB"));
        envoyer(dg, moyenne + "/validation", Map.of()).andExpect(status().isForbidden());
        envoyer(directeurDa, moyenne + "/validation", Map.of()).andExpect(jsonPath("$.statut").value("VALIDEE"));
        envoyer(parc, moyenne + "/annulation", Map.of("texte", "Trop cher")).andExpect(status().isOk());

        String grosse = demande(parc, Map.of("probleme", "Moteur"));
        remplacer(parc, grosse + "/devis", devis(100_001));
        envoyer(directeurDa, grosse + "/validation", Map.of()).andExpect(jsonPath("$.statut").value("A_VALIDER_DG"));
        assertThat(notifications(dga, "REPARATION_A_VALIDER")).isEqualTo(1);
        envoyer(directeurDa, grosse + "/validation", Map.of()).andExpect(status().isForbidden());
        envoyer(dg, grosse + "/validation", Map.of()).andExpect(jsonPath("$.statut").value("VALIDEE"));
        // Personne ne revient sur la décision du DG.
        refuse(envoyer(parc, grosse + "/annulation", Map.of("texte", "Non")), "ETAPE_IMPOSSIBLE");
        envoyer(directeurDa, grosse + "/revision", Map.of("texte", "Non")).andExpect(status().isForbidden());
        envoyer(dga, grosse + "/revision", Map.of("texte", "Non")).andExpect(status().isForbidden());
    }

    @Test
    void leDgReserveSaDecisionOuRevientSurCelleDuDga() throws Exception {
        remplacer(directeurDa, MONTANTS, Map.of("limiteDab", 0)).andExpect(status().isOk());
        String d = demande(parc, Map.of("probleme", "Moteur"));
        remplacer(parc, d + "/devis", devis(200_000));
        envoyer(directeurDa, d + "/validation", Map.of());
        // Sans la signature du DG, le DGA ne voit ni ne décide la demande.
        retirerLaSignatureDuDga();
        lire(dga, d).andExpect(status().isNotFound());
        envoyer(dga, d + "/validation", Map.of()).andExpect(status().is4xxClientError());
        deleguerLaSignature(dg, dga, "VEHICULES_REPARATION_DECIDER");
        lire(dga, d).andExpect(jsonPath("$.actions.valider").value(true)).andExpect(jsonPath("$.actions.reserver").value(false));
        envoyer(dg, d + "/reserve", Map.of()).andExpect(jsonPath("$.reservee").value(true));
        envoyer(dga, d + "/validation", Map.of()).andExpect(status().isForbidden());
        supprimer(dg, d + "/reserve").andExpect(status().isOk());
        envoyer(dga, d + "/validation", Map.of()).andExpect(jsonPath("$.statut").value("VALIDEE"));
        assertThat(notifications(dg, "REPARATION_DECIDEE")).isEqualTo(1);
        envoyer(dg, d + "/revision", Map.of("texte", "Véhicule trop vieux")).andExpect(jsonPath("$.statut").value("REFUSEE"));
        envoyer(dg, d + "/revision", Map.of("texte", "Encore")).andExpect(status().isForbidden());
    }

    /** Orelus, 29 déc. 2026 : l'intérimaire extérieur signe sur papier, la logistique enregistre avec le document. */
    @Test
    void laLogistiqueEnregistreLaDecisionDeLInterimaireExterieur() throws Exception {
        remplacer(directeurDa, MONTANTS, Map.of("limiteDab", 0)).andExpect(status().isOk());
        String d = demande(parc, Map.of("probleme", "Moteur"));
        interimaireExterieur(rh, aujourdhui().minusDays(1), aujourdhui().plusDays(3));
        Map<String, String> accord = Map.of("accorder", "true", "signeeLe", aujourdhui().toString());
        decisionPapier(parc, d, true, accord).andExpect(status().isForbidden()); // pas encore chez le DG
        remplacer(parc, d + "/devis", devis(200_000));
        envoyer(directeurDa, d + "/validation", Map.of());
        lire(dg, d).andExpect(jsonPath("$.actions.papier").isEmpty());
        lire(parc, d).andExpect(jsonPath("$.actions.papier.nom").value("Paul Michel"));
        decisionPapier(dga, d, true, accord).andExpect(status().isForbidden());
        refuse(decisionPapier(parc, d, false, accord), "DOCUMENT_OBLIGATOIRE");
        refuse(decisionPapier(parc, d, true, Map.of("accorder", "false", "signeeLe", aujourdhui().toString())), "CHAMP_OBLIGATOIRE");
        decisionPapier(parc, d, true, accord).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("VALIDEE"))
                .andExpect(jsonPath("$.papier.signataire").value("Paul Michel, Directeur général du Trésor, MEF"))
                .andExpect(jsonPath("$.papier.enregistreePar").value(parc.getNomComplet()))
                .andExpect(jsonPath("$.actions.annuler").value(false));
        lire(parc, d + "/decision-papier").andExpect(status().isOk());
        assertThat(notifications(dg, "REPARATION_DECIDEE")).isEqualTo(1);
    }

    @Test
    void leDirecteurNeValidePasSaPropreDemande() throws Exception {
        envoyer(parc, fiche + "/affectation", Map.of("type", "DIRECTION", "directionId", da.getId())).andExpect(status().isOk());
        String d = demande(directeurDa, Map.of("probleme", "Freins"));
        remplacer(parc, d + "/devis", devis(5_000)).andExpect(jsonPath("$.statut").value("A_VALIDER_DG"));
        envoyer(directeurDa, d + "/validation", Map.of()).andExpect(status().isForbidden());
        envoyer(dga, d + "/validation", Map.of()).andExpect(jsonPath("$.statut").value("VALIDEE"));
    }

    @Test
    void uneReparationPasseToujoursParUneDemande() throws Exception {
        String jour = aujourdhui().toString();
        refuse(envoyer(parc, fiche + "/entretiens", Map.of("type", "REPARATION", "dateDebut", jour, "travaux", "Freins")), "PASSER_PAR_UNE_DEMANDE");
        long s = id(envoyer(parc, fiche + "/signalements", Map.of("type", "BRUIT", "description", "Bruit aux freins")).andExpect(status().isCreated()), "$.id");
        long autre = creerVehicule(5);
        envoyer(parc, "/api/vehicules/parc/" + autre + "/reparations", Map.of("probleme", "Bruit", "signalementId", s)).andExpect(status().isNotFound());
        String d = auGarage(v, Map.of("probleme", "Bruit aux freins", "signalementId", s), "Freins");
        String e = "/api/vehicules/entretiens/" + id(lire(parc, fiche), "$.entretiens[0].id");
        refuse(envoyer(parc, e + "/fin", Map.of("dateFin", jour, "kilometrage", 10_010)), "PASSER_PAR_LA_DEMANDE");
        envoyer(parc, d + "/retour", Map.of("kilometrage", 10_010, "travaux", "Freins changés", "cout", 5_000)).andExpect(status().isOk());
        lire(parc, fiche).andExpect(jsonPath("$.signalements[0].suite").value("Réparé : Freins changés"))
                .andExpect(jsonPath("$.entretiens[0].reparationId").isNumber());
    }

    private String demande(Utilisateur u, Map<String, Object> s) throws Exception {
        return "/api/vehicules/reparations/" + id(envoyer(u, fiche + "/reparations", s).andExpect(status().isCreated()), "$.id");
    }

    private static Map<String, Object> devis(int montant) {
        return Map.of("garage", "Garage Central", "travaux", "Travaux", "devis", montant);
    }

    private ResultActions lire(Utilisateur u, String url) throws Exception {
        return mvc.perform(get(url).with(en(u)));
    }

    private ResultActions joindre(Utilisateur u, String demande, String categorie) throws Exception {
        return mvc.perform(multipart(demande + "/fichiers").file(new MockMultipartFile("fichier", "f.png", "image/png", new byte[] {1, 2}))
                .param("categorie", categorie).with(en(u)).with(csrf()));
    }
}
