package ht.arca.plateforme.agrement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/** Certificats : CER-04, CER-07 à CER-09, RG-09 à RG-12, B.12. */
class CertificatsTest extends TestAgrementBase {

    @BeforeEach
    void signataire() {
        jdbc.sql("UPDATE agrement.parametres SET signataire_nom = 'Prénom Nom', signataire_fonction = 'Directeur général', "
                + "format_numero = '{AAAA}-{NNNN}'").update();
    }

    private MockHttpServletResponse generer(long compagnieId) throws Exception {
        return envoyer(agent, "/api/agrement/certificats", Map.of("compagnieId", compagnieId))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse();
    }

    private static String texte(byte[] pdf) throws Exception {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(d);
        }
    }

    @Test
    void leCertificatEstNumeroteDansLAnneeEtPretAImprimer() throws Exception {
        long id = enregistrer("Atlantique " + suffixe + " Assurances", "ASSUREUR");
        MockHttpServletResponse r = generer(id);
        String numero = r.getHeader("X-Certificat-Numero");
        int annee = LocalDate.now(java.time.ZoneId.of("America/Port-au-Prince")).getYear();
        assertThat(numero).matches(annee + "-\\d{4}");
        String contenu = texte(r.getContentAsByteArray());
        assertThat(contenu).contains("N° " + numero).contains("Atlantique " + suffixe + " Assurances")
                .contains("DEC-" + suffixe).contains("Directeur général").doesNotContain("DUPLICATA");

        long certificatId = Long.parseLong(r.getHeader("X-Certificat-Id"));
        mvc.perform(get("/api/agrement/certificats/" + certificatId).with(en(agent)))
                .andExpect(jsonPath("$.certificat.statut").value("VALIDE"))
                .andExpect(jsonPath("$.impressions.length()").value(1))
                .andExpect(jsonPath("$.impressions[0].nature").value("ORIGINAL"))
                .andExpect(jsonPath("$.impressions[0].empreinteSha256").isString());
        assertThat(compterAudit(identifiant(agent), "IMPRESSION", "SUCCES")).isEqualTo(1);
    }

    @Test
    void lesNumerosSeSuiventSansTrou_RG10() throws Exception {
        long a = enregistrer("Premier " + suffixe, "ASSUREUR");
        long b = enregistrer("Deuxième " + suffixe, "COURTIER");
        String n1 = generer(a).getHeader("X-Certificat-Numero");
        String n2 = generer(b).getHeader("X-Certificat-Numero");
        int r1 = Integer.parseInt(n1.substring(5));
        int r2 = Integer.parseInt(n2.substring(5));
        assertThat(r2).isEqualTo(r1 + 1);
    }

    @Test
    void uneSeuleFoisParApprobation_puisReimpressionEnDuplicata_CER07() throws Exception {
        long id = enregistrer("Unique " + suffixe, "ASSUREUR");
        long certificatId = Long.parseLong(generer(id).getHeader("X-Certificat-Id"));
        envoyer(agent, "/api/agrement/certificats", Map.of("compagnieId", id))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEJA_DELIVRE"))
                .andExpect(jsonPath("$.certificatId").value(certificatId));

        envoyer(agent, "/api/agrement/certificats/" + certificatId + "/reimpression", Map.of())
                .andExpect(status().isBadRequest());
        byte[] duplicata = envoyer(agent, "/api/agrement/certificats/" + certificatId + "/reimpression",
                Map.of("motif", "Original perdu par la compagnie"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("duplicata")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(texte(duplicata)).contains("DUPLICATA");
        mvc.perform(get("/api/agrement/certificats/" + certificatId).with(en(agent)))
                .andExpect(jsonPath("$.impressions[1].nature").value("DUPLICATA"))
                .andExpect(jsonPath("$.impressions[1].motif").value("Original perdu par la compagnie"));
    }

    @Test
    void annulation_RG11_leNumeroNEstJamaisReattribue() throws Exception {
        long id = enregistrer("Annulé " + suffixe, "ASSUREUR");
        MockHttpServletResponse premier = generer(id);
        long certificatId = Long.parseLong(premier.getHeader("X-Certificat-Id"));
        String numero = premier.getHeader("X-Certificat-Numero");

        envoyer(agent, "/api/agrement/certificats/" + certificatId + "/annulation", Map.of("motif", "Erreur de type"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificat.statut").value("ANNULE"))
                .andExpect(jsonPath("$.actions").isEmpty());
        envoyer(agent, "/api/agrement/certificats/" + certificatId + "/reimpression", Map.of("motif", "x"))
                .andExpect(status().isUnprocessableContent());

        String nouveau = generer(id).getHeader("X-Certificat-Numero");
        assertThat(nouveau).isNotEqualTo(numero);
        assertThatThrownBy(() -> jdbc.sql("UPDATE agrement.certificat SET numero = 'X' WHERE id = ?")
                .param(certificatId).update()).hasMessageContaining("ne se modifie pas");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM agrement.certificat WHERE id = ?")
                .param(certificatId).update()).hasMessageContaining("ne se supprime pas");
    }

    @Test
    void leCertificatSuitLesDecisions_B12() throws Exception {
        long id = enregistrer("Décisions " + suffixe, "COURTIER");
        long certificatId = Long.parseLong(generer(id).getHeader("X-Certificat-Id"));
        String url = "/api/agrement/compagnies/" + id + "/decisions";
        String hier = LocalDate.now().minusDays(1).toString();

        envoyer(agent, url, Map.of("nature", "SUSPENSION", "reference", "S1", "dateDecision", hier))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.complements.certificats[0].statut").value("SUSPENDU"));
        envoyer(agent, "/api/agrement/certificats/" + certificatId + "/reimpression", Map.of("motif", "x"))
                .andExpect(status().isUnprocessableContent());
        envoyer(agent, url, Map.of("nature", "LEVEE_SUSPENSION", "reference", "L1", "dateDecision", hier))
                .andExpect(jsonPath("$.complements.certificats[0].statut").value("VALIDE"));
        envoyer(agent, url, Map.of("nature", "RETRAIT", "reference", "R1", "dateDecision", hier))
                .andExpect(jsonPath("$.complements.certificats[0].statut").value("RETIRE"));

        // Nouvel agrément : nouvelle approbation, nouveau certificat.
        envoyer(agent, url, Map.of("nature", "APPROBATION", "reference", "A2", "dateDecision", hier))
                .andExpect(jsonPath("$.actions", org.hamcrest.Matchers.hasItem("GENERER_CERTIFICAT")));
        generer(id);
    }

    @Test
    void sansApprobationNiSignatairePasDeCertificat_RG09() throws Exception {
        long id = enregistrer("Signataire " + suffixe, "ASSUREUR");
        jdbc.sql("UPDATE agrement.parametres SET signataire_nom = NULL").update();
        try {
            envoyer(agent, "/api/agrement/certificats", Map.of("compagnieId", id))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("SIGNATAIRE_MANQUANT"));
        } finally {
            signataire();
        }
        envoyer(agent, "/api/agrement/compagnies/" + id + "/decisions", Map.of("nature", "RETRAIT",
                "reference", "R", "dateDecision", LocalDate.now().minusDays(1).toString())).andExpect(status().isCreated());
        envoyer(agent, "/api/agrement/certificats", Map.of("compagnieId", id))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COMPAGNIE_NON_AGREEE"));
    }

    @Test
    void uneFicheQuiARecuUnCertificatNeSAnnulePas() throws Exception {
        long id = enregistrer("Fiche " + suffixe, "ASSUREUR");
        generer(id);
        envoyer(agent, "/api/agrement/compagnies/" + id + "/annulation", Map.of("motif", "Erreur"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CERTIFICAT_DELIVRE"));
    }

    @Test
    void leRegistreSeFiltreSeConsulteAvecTraceEtSExporte_CER09() throws Exception {
        long id = enregistrer("Registre " + suffixe, "REASSUREUR");
        String numero = generer(id).getHeader("X-Certificat-Numero");
        Utilisateur auditeur = avecRole("audi", "AUDITEUR_INTERNE", null);

        mvc.perform(get("/api/agrement/certificats").param("q", "registre " + suffixe.toLowerCase()).with(en(auditeur)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.elements[0].numero").value(numero));
        mvc.perform(get("/api/agrement/certificats").param("q", numero).with(en(auditeur)))
                .andExpect(jsonPath("$.elements[0].numero").value(numero));
        assertThat(compterAudit(identifiant(auditeur), "CONSULTATION_SENSIBLE", "SUCCES")).isEqualTo(2);

        String csv = mvc.perform(get("/api/agrement/certificats/export").param("q", numero).with(en(auditeur)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿Numéro;").contains(numero + ";").contains("Registre " + suffixe);
        assertThat(compterAudit(identifiant(auditeur), "EXPORT", "SUCCES")).isEqualTo(1);

        // L'agent au guichet consulte mais n'exporte pas ; une autre direction ne voit rien.
        Utilisateur guichet = avecRole("gui", "AGENT_GUICHET_AGREMENT", dca);
        mvc.perform(get("/api/agrement/certificats/export").with(en(guichet))).andExpect(status().isForbidden());
        Utilisateur ailleurs = avecRole("aut", "AGENT_CERTIFICATS", autreDirection);
        mvc.perform(get("/api/agrement/certificats").param("q", numero).with(en(ailleurs)))
                .andExpect(jsonPath("$.total").value(0));
    }

    private String identifiant(Utilisateur u) {
        return utilisateurs.findById(u.getId()).orElseThrow().getIdentifiant();
    }
}
