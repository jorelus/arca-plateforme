package ht.arca.plateforme.agrement;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** CER-02 (disponibilité d'un nom, D-27), CER-05 et CER-06 (paramétrage). */
class DisponibiliteEtParametresTest extends TestAgrementBase {

    @Test
    void unNomInconnuEstDisponible() throws Exception {
        Utilisateur guichet = avecRole("gui", "AGENT_GUICHET_AGREMENT", dca);
        mvc.perform(get("/api/agrement/disponibilite").param("nom", "Zzq" + suffixe + " Xwv" + suffixe).with(en(guichet)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultat").value("DISPONIBLE"));
    }

    @Test
    void unNomIdentiqueApresNormalisationEstIndisponible() throws Exception {
        long id = enregistrer("Assurances " + suffixe + " Unies", "ASSUREUR");
        Utilisateur guichet = avecRole("gui", "AGENT_GUICHET_AGREMENT", dca);
        mvc.perform(get("/api/agrement/disponibilite").param("nom", "assurances " + suffixe.toLowerCase() + " unies, s.a.")
                        .with(en(guichet)))
                .andExpect(jsonPath("$.resultat").value("INDISPONIBLE"))
                .andExpect(jsonPath("$.identiques[0].id").value(id));
    }

    @Test
    void unNomProcheEstAVerifier() throws Exception {
        long id = enregistrer(suffixe + " Prévoyance", "ASSUREUR");
        mvc.perform(get("/api/agrement/disponibilite").param("nom", suffixe + " Prevoyances").with(en(agent)))
                .andExpect(jsonPath("$.resultat").value("A_VERIFIER"))
                .andExpect(jsonPath("$.similaires[0].id").value(id));
    }

    @Test
    void unNomRetireResteIndisponible_D26() throws Exception {
        long id = enregistrer(suffixe + " Retirée", "COURTIER");
        envoyer(agent, "/api/agrement/compagnies/" + id + "/decisions", Map.of("nature", "RETRAIT",
                "reference", "R", "dateDecision", java.time.LocalDate.now().minusDays(1).toString()))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/agrement/disponibilite").param("nom", suffixe + " Retiree").with(en(agent)))
                .andExpect(jsonPath("$.resultat").value("INDISPONIBLE"))
                .andExpect(jsonPath("$.identiques[0].statut").value("RETIREE"));
    }

    @Test
    void sansPermissionPasDeRecherche() throws Exception {
        Utilisateur autre = avecRole("stk", "GESTIONNAIRE_STOCK", dca);
        mvc.perform(get("/api/agrement/disponibilite").param("nom", "x").with(en(autre))).andExpect(status().isForbidden());
    }

    @Test
    void leResponsableModifieLeModeleEtLeSignataire() throws Exception {
        Utilisateur resp = avecRole("resp", "RESPONSABLE_AGREMENT", dca);
        var modeles = lire(mvc.perform(get("/api/agrement/modeles").with(en(resp))));
        long modeleId = modeles.get(0).get("id").asLong();
        int version = modeles.get(0).get("version").asInt();
        remplacer(resp, "/api/agrement/modeles/" + modeleId, Map.of("titre", "CERTIFICAT",
                "texte", "Agrément de {raison_sociale} {inconnu}", "version", version))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CHAMP_INCONNU"));
        remplacer(resp, "/api/agrement/modeles/" + modeleId, Map.of("titre", "CERTIFICAT D'AGRÉMENT",
                "texte", "L'ARCA certifie que {raison_sociale} est agréée (décision {reference_decision}).",
                "version", version))
                .andExpect(status().isOk());

        var p = lire(mvc.perform(get("/api/agrement/parametres").with(en(resp))));
        remplacer(resp, "/api/agrement/parametres", Map.of("signataireNom", "Prénom Nom",
                "signataireFonction", "Directeur général", "seuilSimilarite", 0.5, "formatNumero", "{AAAA}-{NNNN}",
                "version", p.get("version").asInt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signataireFonction").value("Directeur général"));

        // L'agent habilité ne paramètre pas.
        remplacer(agent, "/api/agrement/parametres", Map.of("signataireNom", "X")).andExpect(status().isForbidden());
    }
}
