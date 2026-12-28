package ht.arca.plateforme.patrimoine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Réception signée des biens (Orelus, 28 déc. 2026), avec la signature du dossier RH. */
class ReceptionBiensTest extends TestPatrimoineBase {

    private static final String MDP = "MotDePasse-2026";
    private static final String URL = "/api/receptions/affectations/";

    Utilisateur rh;
    Utilisateur employe;
    Utilisateur directeur;
    long dossier;
    long ordinateur;

    @BeforeEach
    void preparer() throws Exception {
        organigrammePatrimoine();
        rh = avecRole("rh", "DIRECTEUR_RH", null);
        directeur = avecRole("dir", "DIRECTEUR", da);
        employe = agent("employe", comptabilite);
        dossier = creerDossier(rh, comptabilite);
        remplacer(rh, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", employe.getId())).andExpect(status().isOk());
        ordinateur = creerBien(parcInfo, "INF");
    }

    private ResultActions etat(Utilisateur u, long affectation) throws Exception {
        return mvc.perform(get("/api/receptions/affectations?ids=" + affectation).with(en(u))).andExpect(status().isOk());
    }

    private static void refuse(ResultActions r, String code) throws Exception {
        r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));
    }

    private long notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?").params(u.getId(), type)
                .query(Long.class).single();
    }

    private void enregistrerSignature() throws Exception {
        envoyer(rh, "/api/rh/agents/" + dossier + "/signatures", Map.of("image", dessin(true))).andExpect(status().isCreated());
    }

    @Test
    void lAgentConfirmeDansMesBiensEtSigaApposeSaSignature() throws Exception {
        enregistrerSignature();
        long a = affecterAgent(parcInfo, ordinateur, dossier);
        mvc.perform(get("/api/patrimoine/mes-biens").with(en(employe))).andExpect(jsonPath("$[0].affectationId").value(a));
        etat(employe, a).andExpect(jsonPath("$[0].confirmer").value(true)).andExpect(jsonPath("$[0].remettre").value(false));
        etat(parcInfo, a).andExpect(jsonPath("$[0].remettre").value(true)).andExpect(jsonPath("$[0].confirmer").value(false))
                .andExpect(jsonPath("$[0].agentId").value(dossier));
        etat(agent("autre", comptabilite), a).andExpect(jsonPath("$").isEmpty());

        refuse(envoyer(employe, URL + a + "/confirmation", Map.of("signature", "Faux-2026")), "SIGNATURE_INVALIDE");
        envoyer(parcInfo, URL + a + "/confirmation", Map.of("signature", MDP)).andExpect(status().isForbidden());
        envoyer(employe, URL + a + "/signature", Map.of("nom", "X", "image", dessin(true))).andExpect(status().isForbidden());
        envoyer(employe, URL + a + "/confirmation", Map.of("signature", MDP)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.avecCompte").value(true));
        refuse(envoyer(employe, URL + a + "/confirmation", Map.of("signature", MDP)), "DEJA_SIGNEE");

        mvc.perform(get(URL + a + "/signature").with(en(employe))).andExpect(status().isOk())
                .andExpect(jsonPath("$.avecCompte").value(true)).andExpect(jsonPath("$.image").value(dessin(true)))
                .andExpect(jsonPath("$.contenu").isNotEmpty()).andExpect(jsonPath("$.remisPar").value("Jean Testeur"));
        mvc.perform(get(URL + a + "/signature").with(en(agent("autre", comptabilite)))).andExpect(status().isNotFound());
        etat(parcInfo, a).andExpect(jsonPath("$[0].signee").value(true)).andExpect(jsonPath("$[0].aSigner").value(false));
        for (String ordre : new String[] {"DELETE FROM rh.reception_signee", "UPDATE rh.reception_signee SET signataire = 'X'"}) {
            assertThatThrownBy(() -> jdbc.sql(ordre).update()).hasStackTraceContaining("Une signature ne change plus");
        }
    }

    @Test
    void unDouteSurLaSignaturePrevientLeDirecteur() throws Exception {
        enregistrerSignature();
        long a = affecterAgent(parcInfo, ordinateur, dossier);
        String modele = URL + a + "/signature/modele?agentId=" + dossier;
        mvc.perform(get(modele).with(en(directeur))).andExpect(status().is4xxClientError());
        mvc.perform(get(URL + a + "/agents").with(en(employe))).andExpect(status().isForbidden());
        mvc.perform(get(URL + a + "/agents").with(en(parcInfo))).andExpect(status().isOk());
        String r = mvc.perform(get(modele).with(en(parcInfo))).andExpect(jsonPath("$.signature").value(dessin(true)))
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> s = new HashMap<>(Map.of("agentId", dossier, "image", dessin(true)));
        refuse(envoyer(parcInfo, URL + a + "/signature", s), "COMPARAISON_OBLIGATOIRE");
        s.put("signatureRhId", JsonPath.read(r, "$.signatureId"));
        s.put("comparaison", "A_VERIFIER");
        refuse(envoyer(parcInfo, URL + a + "/signature", s), "MOTIF_OBLIGATOIRE");
        s.put("motif", "Badge vérifié");
        envoyer(parcInfo, URL + a + "/signature", s).andExpect(status().isCreated()).andExpect(jsonPath("$.aVerifier").value(true));

        assertThat(notifications(directeur, "SIGNATURE_A_VERIFIER")).isEqualTo(1);
        assertThat(notifications(employe, "RECEPTION_SIGNEE")).isEqualTo(1);
        etat(parcInfo, a).andExpect(jsonPath("$[0].aVerifier").value(true));
        // Le directeur prévenu ouvre le reçu et compare avec la signature du dossier ; l'agent ne la voit pas.
        mvc.perform(get(URL + a + "/signature").with(en(directeur))).andExpect(status().isOk())
                .andExpect(jsonPath("$.signatureDossier").value(dessin(true))).andExpect(jsonPath("$.motifDoute").value("Badge vérifié"));
        mvc.perform(get(URL + a + "/signature").with(en(employe))).andExpect(status().isOk()).andExpect(jsonPath("$.signatureDossier").isEmpty());
    }

    @Test
    void unBienDUnServiceSeSigneMaisPasUnBienPoseDansUnLieuNiRendu() throws Exception {
        String r = envoyer(parcInfo, "/api/patrimoine/biens/" + ordinateur + "/affectations",
                Map.of("type", "DIRECTION", "beneficiaireId", comptabilite.getId())).andReturn().getResponse().getContentAsString();
        long a = ((Number) JsonPath.read(r, "$.id")).longValue();
        String compte = URL + a + "/signature/compte";
        // Celui qui remet ne signe pas ; sans droit sur le bien, on ne peut pas essayer des mots de passe.
        envoyer(parcInfo, compte, Map.of("identifiant", parcInfo.getIdentifiant(), "motDePasse", MDP)).andExpect(status().isForbidden());
        envoyer(employe, compte, Map.of("identifiant", parcInfo.getIdentifiant(), "motDePasse", "Faux-2026")).andExpect(status().isNotFound());
        assertThat(utilisateurs.findById(parcInfo.getId()).orElseThrow().getTentativesEchouees()).isZero();
        envoyer(parcInfo, compte, Map.of("identifiant", employe.getIdentifiant(), "motDePasse", MDP)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.avecCompte").value(true));
        mvc.perform(get(URL + a + "/signature").with(en(employe))).andExpect(status().isOk()).andExpect(jsonPath("$.image").isEmpty());

        long rendu = affecterAgent(patrimoine, creerBien(patrimoine, "MOB"), dossier);
        envoyer(patrimoine, "/api/patrimoine/affectations/" + rendu + "/restitution", Map.of()).andExpect(status().isOk());
        etat(patrimoine, rendu).andExpect(jsonPath("$[0].aSigner").value(false));
        refuse(envoyer(patrimoine, URL + rendu + "/signature", Map.of("nom", "X", "image", dessin(true))), "RIEN_A_SIGNER");

        String lieu = envoyer(patrimoine, "/api/patrimoine/lieux", Map.of("libelle", "Salle " + System.nanoTime(), "batiment", "Siège"))
                .andReturn().getResponse().getContentAsString();
        String pose = envoyer(patrimoine, "/api/patrimoine/biens/" + creerBien(patrimoine, "MOB") + "/affectations",
                Map.of("type", "LIEU", "beneficiaireId", JsonPath.<Object>read(lieu, "$.id"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        etat(patrimoine, ((Number) JsonPath.read(pose, "$.id")).longValue()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/receptions/inconnu?ids=1").with(en(patrimoine))).andExpect(status().isNotFound());
    }
}
