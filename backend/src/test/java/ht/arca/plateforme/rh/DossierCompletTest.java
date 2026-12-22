package ht.arca.plateforme.rh;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Dossier complété (Orelus, 10 et 11 déc.) : consultant, niveau d'étude, photo, acte de naissance, NINU,
 * état civil, commune de naissance, courriel vérifié, banque et compte.
 */
class DossierCompletTest extends TestRhBase {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    Utilisateur gestionnaire;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("rh", "DIRECTEUR_RH", null);
    }

    @Test
    void le_niveau_d_etude_et_le_diplome_figurent_au_dossier() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("niveauEtude", "MASTER");
        s.put("diplome", "Master en sciences comptables");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.niveauEtude").value("MASTER"))
                .andExpect(jsonPath("$.agent.diplome").value("Master en sciences comptables"));
    }

    @Test
    void le_consultant_a_le_conge_annuel_de_son_contrat() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("statutEmploi", "CONSULTANT");
        String r = envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.congeAnnuelContrat").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(r, "$.agent.id")).longValue();
        int version = JsonPath.read(r, "$.agent.version");
        // Sans droit saisi : aucun jour.
        mvc.perform(get("/api/rh/agents/" + id + "/soldes").with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].acquis").value(0));

        s.put("congeAnnuelContrat", 12);
        remplacer(gestionnaire, "/api/rh/agents/" + id + "?version=" + version, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.congeAnnuelContrat").value(12));
        mvc.perform(get("/api/rh/agents/" + id + "/soldes").with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.type == 'Congé annuel')].acquis").value(12));
    }

    @Test
    void le_droit_du_contrat_ne_vaut_que_pour_un_consultant() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("congeAnnuelContrat", 30);
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.congeAnnuelContrat").doesNotExist());
        s.put("matricule", matricule());
        s.put("statutEmploi", "CONSULTANT");
        s.put("congeAnnuelContrat", 90);
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CONGE_CONTRAT_INVALIDE"));
    }

    @Test
    void la_date_du_contrat_ne_vaut_que_pour_un_contractuel() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("dateContrat", "2026-10-01");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.dateContrat").doesNotExist());
        s.put("matricule", matricule());
        s.put("statutEmploi", "CONTRACTUEL");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.dateContrat").value("2026-10-01"));
    }

    @Test
    void la_rh_pose_la_photo_d_un_agent_sans_compte() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        mvc.perform(get("/api/rh/agents/" + id + "/photo").with(en(gestionnaire))).andExpect(status().isNotFound());

        mvc.perform(multipart("/api/rh/agents/" + id + "/photo")
                        .file(new MockMultipartFile("fichier", "photo.png", "image/png", PNG))
                        .with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/rh/agents/" + id).with(en(gestionnaire)))
                .andExpect(jsonPath("$.agent.photoVersion").isNumber());
        mvc.perform(get("/api/rh/agents/" + id + "/photo").with(en(gestionnaire)))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG));

        // Un autre agent ne la voit pas ; un fichier qui n'est pas une image est refusé.
        Utilisateur autre = agent("autre", comptabilite);
        mvc.perform(get("/api/rh/agents/" + id + "/photo").with(en(autre))).andExpect(status().isNotFound());
        mvc.perform(multipart("/api/rh/agents/" + id + "/photo")
                        .file(new MockMultipartFile("fichier", "x.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                        .with(en(gestionnaire)).with(csrf()))
                .andExpect(jsonPath("$.code").value("PHOTO_FORMAT"));

        mvc.perform(delete("/api/rh/agents/" + id + "/photo").with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/rh/agents/" + id + "/photo").with(en(gestionnaire))).andExpect(status().isNotFound());
    }

    @Test
    void l_acte_de_naissance_se_range_dans_le_dossier() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        mvc.perform(multipart("/api/rh/agents/" + id + "/pieces")
                        .file(new MockMultipartFile("fichier", "acte.pdf", "application/pdf", "%PDF-1.4 acte".getBytes()))
                        .param("categorie", "ACTE_NAISSANCE").param("libelle", "Extrait des archives")
                        .with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categorie").value("ACTE_NAISSANCE"));
    }

    @Test
    void une_lettre_garde_sa_date_et_sa_reference() throws Exception {
        long id = creerDossier(gestionnaire, comptabilite);
        mvc.perform(multipart("/api/rh/agents/" + id + "/pieces")
                        .file(new MockMultipartFile("fichier", "lettre.pdf", "application/pdf", "%PDF-1.4 lettre".getBytes()))
                        .param("categorie", "CORRESPONDANCE").param("libelle", "Lettre de félicitations")
                        .param("dateDocument", "2026-03-03").param("reference", "DRH/2026/045")
                        .with(en(gestionnaire)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateDocument").value("2026-03-03"))
                .andExpect(jsonPath("$.reference").value("DRH/2026/045"));
        mvc.perform(get("/api/rh/agents/" + id + "/pieces").with(en(gestionnaire)))
                .andExpect(jsonPath("$[0].categorie").value("CORRESPONDANCE"))
                .andExpect(jsonPath("$[0].reference").value("DRH/2026/045"));
    }

    @Test
    void ninu_etat_civil_commune_de_naissance_et_compte_bancaire() throws Exception {
        String ref = mvc.perform(get("/api/rh/referentiels").with(en(gestionnaire))).andExpect(status().isOk())
                .andExpect(jsonPath("$.communes.length()").value(148))
                .andExpect(jsonPath("$.banques[?(@.code == 'UNIBANK')].libelle").value("Unibank"))
                .andReturn().getResponse().getContentAsString();
        Number petionVille = ((java.util.List<Number>) JsonPath.read(ref,
                "$.communes[?(@.libelle == 'Pétion-Ville')].id")).get(0);

        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("ninu", "0123456789");
        s.put("etatCivil", "PLACE");
        s.put("communeNaissanceId", petionVille);
        s.put("lieuNaissance", "ignoré quand la commune est choisie");
        s.put("courriel", "J.Pierre@ARCA.ht");
        s.put("banqueCode", "UNIBANK");
        s.put("numeroCompte", "1234-5678-90");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.ninu").value("0123456789"))
                .andExpect(jsonPath("$.agent.etatCivil").value("PLACE"))
                .andExpect(jsonPath("$.agent.lieuNaissance").doesNotExist())
                .andExpect(jsonPath("$.agent.communeNaissance.libelle").value("Pétion-Ville"))
                .andExpect(jsonPath("$.agent.communeNaissance.arrondissement").value("Port-au-Prince"))
                .andExpect(jsonPath("$.agent.communeNaissance.departementLibelle").value("Ouest"))
                .andExpect(jsonPath("$.agent.courriel").value("j.pierre@arca.ht"))
                .andExpect(jsonPath("$.agent.banque").value("Unibank"))
                .andExpect(jsonPath("$.agent.numeroCompte").value("1234-5678-90"));
    }

    @Test
    void le_salaire_est_paye_par_cheque_ou_par_virement_sur_un_compte() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("modePaiement", "VIREMENT");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COMPTE_OBLIGATOIRE"));
        s.put("banqueCode", "UNIBANK");
        s.put("numeroCompte", "1234-5678-90");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.modePaiement").value("VIREMENT"));

        Map<String, Object> cheque = saisieAgent(comptabilite);
        cheque.put("modePaiement", "CHEQUE");
        envoyer(gestionnaire, "/api/rh/agents", cheque).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.modePaiement").value("CHEQUE"));
    }

    @Test
    void un_courriel_sans_arobase_et_un_compte_sans_banque_sont_refuses() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("courriel", "jpierre.arca.ht");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COURRIEL_INVALIDE"));
        s.put("courriel", null);
        s.put("numeroCompte", "123456");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BANQUE_OBLIGATOIRE"));
        s.put("banqueCode", "INCONNUE");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BANQUE_INCONNUE"));
        s.put("banqueCode", null);
        s.put("numeroCompte", null);
        s.put("communeNaissanceId", 999999);
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COMMUNE_INCONNUE"));
    }

    @Test
    void le_nif_est_mis_au_format_et_le_telephone_exige_l_indicatif() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("nif", "12345678");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NIF_INVALIDE"));
        s.put("nif", "0012345678");
        s.put("telephone", "3712-3456");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TELEPHONE_INVALIDE"));
        s.put("telephone", "+509 3712-3456");
        s.put("telephoneUrgence", "+1 305 555 0100");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.nif").value("001-234-567-8"))
                .andExpect(jsonPath("$.agent.telephone").value("+509 3712-3456"))
                .andExpect(jsonPath("$.agent.telephoneUrgence").value("+1 305 555 0100"));
    }

    @Test
    void la_naissance_a_l_etranger_reste_en_texte_libre() throws Exception {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("lieuNaissance", "Miami, États-Unis");
        envoyer(gestionnaire, "/api/rh/agents", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.agent.lieuNaissance").value("Miami, États-Unis"))
                .andExpect(jsonPath("$.agent.communeNaissance").doesNotExist());
    }
}
