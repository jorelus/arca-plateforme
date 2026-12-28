package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Factures de tous les achats et réparations du parc : ce qui manque, ce qui est joint, et leur conservation. */
class FacturesTest extends TestVehiculesBase {

    static final String FACTURES = "/api/vehicules/factures";

    long v;
    String fiche;
    String jour;

    /** La base de test est gardée : sans cela les autres tests manqueraient de bons. */
    @BeforeEach
    @AfterEach
    void viderLeStock() {
        jdbc.sql("DELETE FROM vehicules.lot_bons").update();
    }

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        jour = aujourdhui().toString();
        Map<String, Object> s = saisieVehicule(10_000);
        s.put("dateAcquisition", jour);
        s.put("valeurAcquisition", 2_000_000);
        s.put("fournisseur", "Concessionnaire");
        v = id(envoyer(parc, "/api/vehicules/parc", s).andExpect(status().isCreated()), "$.id");
        fiche = "/api/vehicules/parc/" + v;
    }

    @Test
    void chaqueAchatDuVehiculeAttendSaFacture() throws Exception {
        long piece = creer("/remplacements", Map.of("type", "BATTERIE", "date", jour, "cout", 9_000, "fournisseur", "Pièces Plus"));
        creer("/remplacements", Map.of("type", "BATTERIE", "date", jour));
        long papier = creer("/documents", Map.of("type", "ASSURANCE", "dateDebut", jour, "dateEcheance", aujourdhui().plusYears(1).toString(),
                "montant", 45_000, "numero", "POL-1"));
        long panne = creer("/incidents", Map.of("type", "PANNE", "date", jour, "circonstances", "Batterie à plat"));
        remplacer(parc, "/api/vehicules/incidents/" + panne + "/suivi", Map.of("cout", 1_500)).andExpect(status().isOk());
        String vidange = "/api/vehicules/entretiens/" + creer("/entretiens", Map.of("type", "VIDANGE", "travaux", "Vidange", "dateDebut", jour,
                "enCours", true));
        long entretien = Long.parseLong(vidange.substring(vidange.lastIndexOf('/') + 1));
        // Un entretien en cours n'est pas encore à payer.
        refuseIntrouvable(joindre(parc, "ENTRETIEN", entretien));
        envoyer(parc, vidange + "/fin", Map.of("dateFin", jour, "kilometrage", 10_010)).andExpect(status().isOk());

        // La pièce sans prix n'attend rien ; l'entretien sans prix, si.
        lire(directeurDa, registre()).andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[?(@.factures.length() > 0)]").isEmpty())
                .andExpect(jsonPath("$[?(@.nature == 'PAPIER')].objet").value("Assurance"))
                .andExpect(jsonPath("$[?(@.nature == 'ENTRETIEN')].objet").value("Vidange"))
                .andExpect(jsonPath("$[?(@.nature == 'PAPIER')].numero").value("POL-1"))
                .andExpect(jsonPath("$[?(@.nature == 'PIECE')].fournisseur").value("Pièces Plus"))
                .andExpect(jsonPath("$[?(@.nature == 'ACCIDENT')].objet").value("Frais de panne"));
        long manquantes = manquantes();

        for (Map.Entry<String, Long> a : Map.of("VEHICULE", v, "PIECE", piece, "PAPIER", papier, "ACCIDENT", panne, "ENTRETIEN", entretien)
                .entrySet()) {
            joindre(directeurDa, a.getKey(), a.getValue()).andExpect(status().isForbidden());
            long f = id(joindre(parc, a.getKey(), a.getValue()).andExpect(status().isCreated()).andExpect(jsonPath("$.retirable").value(true)), "$.id");
            lire(directeurDa, FACTURES + "/" + a.getKey() + "/" + a.getValue() + "/" + f).andExpect(status().isOk())
                    .andExpect(content().bytes(new byte[] {1, 2}));
            // La facture ne s'ouvre qu'à travers son achat.
            lire(directeurDa, FACTURES + "/" + a.getKey() + "/0/" + f).andExpect(status().isNotFound());
        }
        assertThat(manquantes()).isEqualTo(manquantes - 5);
        lire(directeurDa, registre()).andExpect(jsonPath("$[?(@.factures.length() == 0)]").isEmpty());

        refuse(supprimer(parc, "/api/vehicules/remplacements/" + piece), "FACTURE_ENREGISTREE");
        refuse(supprimer(parc, "/api/vehicules/documents/" + papier), "FACTURE_ENREGISTREE");
        refuse(supprimer(parc, "/api/vehicules/incidents/" + panne), "FACTURE_ENREGISTREE");
    }

    @Test
    void uneFactureNeSeRetireQueLeJourMeme() throws Exception {
        long piece = creer("/remplacements", Map.of("type", "BATTERIE", "date", jour, "cout", 9_000));
        String achat = FACTURES + "/PIECE/" + piece + "/";
        long erreur = id(joindre(parc, "PIECE", piece), "$.id");
        supprimer(directeurDa, achat + erreur).andExpect(status().isForbidden());
        supprimer(parc, achat + erreur).andExpect(status().isNoContent());
        long f = id(joindre(parc, "PIECE", piece), "$.id");
        jdbc.sql("UPDATE vehicules.facture SET cree_le = cree_le - interval '2 days' WHERE id = ?").param(f).update();
        lire(parc, registre()).andExpect(jsonPath("$[?(@.nature == 'PIECE')].factures[0].retirable").value(false));
        refuse(supprimer(parc, achat + f), "FACTURE_CONSERVEE");
    }

    @Test
    void laFactureDUneReparationVientDeSaDemande() throws Exception {
        String d = auGarage(v, Map.of("probleme", "Freins"), "Freins");
        long demande = Long.parseLong(d.substring(d.lastIndexOf('/') + 1));
        envoyer(parc, d + "/retour", Map.of("kilometrage", 10_010, "travaux", "Freins changés", "cout", 7_500)).andExpect(status().isOk());
        lire(parc, registre()).andExpect(jsonPath("$[?(@.nature == 'REPARATION')].objetId").value((int) demande))
                .andExpect(jsonPath("$[?(@.nature == 'REPARATION')].factures.length()").value(0))
                .andExpect(jsonPath("$[?(@.nature == 'ENTRETIEN')]").isEmpty());
        refuse(joindre(parc, "REPARATION", demande), "PASSER_PAR_LA_DEMANDE");
        long f = id(mvc.perform(multipart(d + "/fichiers").file(image()).param("categorie", "FACTURE").with(en(parc)).with(csrf()))
                .andExpect(status().isCreated()), "$.id");
        lire(parc, registre()).andExpect(jsonPath("$[?(@.nature == 'REPARATION')].factures[0].id").value((int) f));
        jdbc.sql("UPDATE vehicules.fichier_reparation SET cree_le = cree_le - interval '2 days' WHERE id = ?").param(f).update();
        refuse(supprimer(parc, d + "/fichiers/" + f), "FACTURE_CONSERVEE");
    }

    @Test
    void lesBonsEtLesGeneratricesOntAussiLeurFacture() throws Exception {
        long lot = id(envoyer(parc, "/api/vehicules/stock-bons/achats", Map.of("valeur", 500, "premier", "0001", "dernier", "0100",
                "dateAchat", jour, "fournisseur", "Station", "facture", "F-12")).andExpect(status().isCreated()), "$.id");
        long bon = id(envoyer(parc, "/api/vehicules/bons", Map.of("bienId", creerBien(patrimoine, "GEN"), "date", jour, "carburant", "DIESEL",
                "gallons", 10, "montant", 6_750)).andExpect(status().isCreated()), "$.id");
        // Les bons donnés pour un véhicule sont déjà payés : c'est la facture du paquet qui compte.
        envoyer(parc, "/api/vehicules/bons", Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "coupures", Map.of("500", 2)))
                .andExpect(status().isCreated());
        lire(parc, registre()).andExpect(jsonPath("$.length()").value(1));
        String tout = FACTURES + "?du=" + jour + "&au=" + jour;
        lire(parc, tout).andExpect(jsonPath("$[?(@.nature == 'BONS' && @.objetId == " + lot + ")].montant").value(50_000))
                .andExpect(jsonPath("$[?(@.nature == 'BONS' && @.objetId == " + lot + ")].numero").value("F-12"))
                .andExpect(jsonPath("$[?(@.nature == 'GENERATRICE' && @.objetId == " + bon + ")].montant").value(6_750.0));
        joindre(parc, "BONS", lot).andExpect(status().isCreated());
        refuse(supprimer(parc, "/api/vehicules/stock-bons/achats/" + lot), "FACTURE_ENREGISTREE");

        envoyer(parc, "/api/vehicules/bons/" + bon + "/annulation", Map.of("texte", "Erreur")).andExpect(status().isOk());
        lire(parc, tout).andExpect(jsonPath("$[?(@.nature == 'GENERATRICE' && @.objetId == " + bon + ")]").isEmpty());
        refuseIntrouvable(joindre(parc, "GENERATRICE", bon));
    }

    /** Orelus, 28 déc. 2026 : un plein payé à la station, sans bons, a sa facture et compte une seule fois. */
    @Test
    void unPleinPayeDirectementASaFactureEtCompteDansLeCout() throws Exception {
        Map<String, Object> s = new HashMap<>(Map.of("vehiculeId", v, "date", jour, "carburant", "DIESEL", "achatDirect", true,
                "gallons", 12.5, "montant", 8_437.5, "station", "Station Delmas"));
        refuse(envoyer(parc, "/api/vehicules/bons", s), "CHAMP_OBLIGATOIRE");
        s.put("kilometrage", 10_400);
        s.put("directionId", da.getId());
        refuse(envoyer(parc, "/api/vehicules/bons", s), "ACHAT_DIRECT_INVALIDE");
        s.remove("directionId");
        envoyer(directeurDj, "/api/vehicules/bons", s).andExpect(status().isForbidden());
        long plein = id(envoyer(parc, "/api/vehicules/bons", s).andExpect(status().isCreated()).andExpect(jsonPath("$.montant").value(8_437.5))
                .andExpect(jsonPath("$.achatDirect").value(true)).andExpect(jsonPath("$.coupures").isEmpty()), "$.id");
        lire(parc, fiche).andExpect(jsonPath("$.kilometrage").value(10_400));
        String ligne = "$[?(@.nature == 'PLEIN' && @.objetId == " + plein + ")]";
        lire(parc, registre()).andExpect(jsonPath(ligne + ".montant").value(8_437.5)).andExpect(jsonPath(ligne + ".fournisseur").value("Station Delmas"));
        joindre(parc, "PLEIN", plein).andExpect(status().isCreated());
        lire(parc, registre()).andExpect(jsonPath(ligne + ".factures.length()").value(1));
        // Le montant se corrige, mais il faut toujours les gallons.
        s.put("version", 0);
        s.put("montant", 8_500);
        remplacer(parc, "/api/vehicules/bons/" + plein, s).andExpect(status().isOk()).andExpect(jsonPath("$.montant").value(8_500));
        lire(parc, "/api/vehicules/rapport?du=" + jour + "&au=" + jour)
                .andExpect(jsonPath("$.parVehicule[?(@.id == " + v + ")].carburant.montant").value(8_500.0))
                .andExpect(jsonPath("$.parEntite[?(@.libelle == 'Payé directement à la station')].donnes.montant").isNotEmpty());
    }

    private String registre() {
        return FACTURES + "?du=" + jour + "&au=" + jour + "&vehiculeId=" + v;
    }

    private long creer(String suite, Map<String, Object> s) throws Exception {
        return id(envoyer(parc, fiche + suite, s).andExpect(status().isCreated()), "$.id");
    }

    private long manquantes() throws Exception {
        return ((Number) JsonPath.read(lire(directeurDa, "/api/vehicules/tableau-de-bord").andReturn().getResponse().getContentAsString(),
                "$.facturesManquantes")).longValue();
    }

    private void refuseIntrouvable(ResultActions r) throws Exception {
        r.andExpect(status().isNotFound());
    }

    private static MockMultipartFile image() {
        return new MockMultipartFile("fichier", "facture.png", "image/png", new byte[] {1, 2});
    }

    private ResultActions lire(Utilisateur u, String url) throws Exception {
        return mvc.perform(get(url).with(en(u)));
    }

    private ResultActions joindre(Utilisateur u, String nature, long objet) throws Exception {
        return mvc.perform(multipart(FACTURES + "/" + nature + "/" + objet).file(image()).with(en(u)).with(csrf()));
    }
}
