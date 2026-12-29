package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Signature de l'agent au dossier RH (Orelus, 28 déc. 2026) : une seule en cours, les anciennes gardées avec leurs dates. */
class SignatureAgentTest extends TestRhBase {

    @Test
    void laNouvelleSignatureRemplaceLAncienneQuiReste() throws Exception {
        organigramme();
        Utilisateur chef = avecRole("chef-rh", "CHEF_SERVICE_RH", null);
        Utilisateur agent = agent("sig", da);
        long dossier = creerDossier(chef, da);
        jdbc.sql("UPDATE rh.agent SET utilisateur_id = ? WHERE id = ?").params(agent.getId(), dossier).update();
        String url = "/api/rh/agents/" + dossier + "/signatures";

        // Un cadre vide n'est pas une signature.
        envoyer(chef, url, Map.of("image", dessin(false))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SIGNATURE_OBLIGATOIRE"));
        envoyer(chef, url, Map.of("image", dessin(true))).andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(1));
        // L'agent la voit et il est prévenu ; il ne la change pas lui-même.
        mvc.perform(get(url).with(en(agent))).andExpect(status().isOk()).andExpect(jsonPath("$[0].image").value(dessin(true)));
        assertThat(jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = 'SIGNATURE_ENREGISTREE'")
                .param(agent.getId()).query(Long.class).single()).isEqualTo(1);
        envoyer(agent, url, Map.of("image", dessin(true), "motif", "x")).andExpect(status().isForbidden());
        mvc.perform(get(url).with(en(agent("autre", da)))).andExpect(status().isNotFound());

        envoyer(chef, url, Map.of("image", dessin(true))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(chef, url, Map.of("image", dessin(true), "motif", "Nouvelle signature")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].remplaceeLe").isEmpty())
                .andExpect(jsonPath("$[0].motif").value("Nouvelle signature")).andExpect(jsonPath("$[1].remplaceeLe").isNotEmpty());

        // Même la base refuse de changer ou d'effacer une signature.
        for (String ordre : new String[] {"DELETE FROM rh.signature_agent WHERE agent_id = " + dossier,
                "UPDATE rh.signature_agent SET motif = 'X' WHERE agent_id = " + dossier,
                "UPDATE rh.signature_agent SET remplacee_le = NULL WHERE agent_id = " + dossier}) {
            assertThatThrownBy(() -> jdbc.sql(ordre).update()).hasStackTraceContaining("ne change plus");
        }
    }
}
