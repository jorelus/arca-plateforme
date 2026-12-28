package ht.arca.plateforme.vehicules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ht.arca.plateforme.commun.securite.Chiffreur;
import ht.arca.plateforme.commun.securite.Totp;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Réception signée des bons (Orelus, 28 déc. 2026) : à l'écran, ou avec le compte de la personne qui les reçoit. */
class SignatureBonsTest extends TestVehiculesBase {

    private static final String MDP = "MotDePasse-2026";

    @Autowired Chiffreur chiffreur;

    String mois;
    String jour;

    @BeforeEach
    void preparer() {
        organigrammeVehicules();
        jour = aujourdhui().toString();
        mois = jour.substring(0, 7);
    }

    private Map<String, Object> remise(String beneficiaire, Object valeur) {
        return new HashMap<>(Map.of("mois", mois, "coupures", Map.of("500", 2), "dateRemise", jour, beneficiaire, valeur));
    }

    private String doter(Map<String, Object> s) throws Exception {
        return "/api/vehicules/dotations/" + id(envoyer(parc, "/api/vehicules/dotations", s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.aSigner").value(true)), "$.id");
    }

    @Test
    void uneSignatureALEcranFigeLaRemise() throws Exception {
        Map<String, Object> s = remise("membreConseil", "Membre " + da.getId());
        String d = doter(s);
        refuse(envoyer(parc, d + "/signature", Map.of("nom", "Marie Joseph")), "SIGNATURE_OBLIGATOIRE");
        refuse(envoyer(parc, d + "/signature", Map.of("nom", "Marie Joseph", "image", dessin(false))), "SIGNATURE_OBLIGATOIRE");
        refuse(envoyer(parc, d + "/signature", Map.of("image", dessin(true))), "CHAMP_OBLIGATOIRE");
        envoyer(directeurDj, d + "/signature", Map.of("nom", "Marie Joseph", "image", dessin(true))).andExpect(status().isForbidden());
        // Personne sans compte ni dossier : n'importe qui peut recevoir et signer.
        envoyer(parc, d + "/signature", Map.of("nom", "Marie Joseph", "image", dessin(true), "version", 0)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.signataire").value("Marie Joseph")).andExpect(jsonPath("$.exterieur").value(true))
                .andExpect(jsonPath("$.avecCompte").value(false)).andExpect(jsonPath("$.montant").value(1000))
                .andExpect(jsonPath("$.bons").value("2 bons de 500 gourdes")).andExpect(jsonPath("$.remisPar").value("Jean Testeur"))
                .andExpect(jsonPath("$.signeLe").isNotEmpty());

        refuse(envoyer(parc, d + "/signature", Map.of("nom", "Autre", "image", dessin(true))), "DEJA_SIGNEE");
        refuse(remplacer(parc, d, s), "REMISE_SIGNEE");
        refuse(supprimer(parc, d), "REMISE_SIGNEE");
        mvc.perform(get(d + "/signature").with(en(directeurDa))).andExpect(status().isOk())
                .andExpect(jsonPath("$.image").value(dessin(true)));
        mvc.perform(get(d + "/signature").with(en(directeurDj))).andExpect(status().isNotFound());
        mvc.perform(get("/api/vehicules/dotations?mois=" + mois).with(en(parc)))
                .andExpect(jsonPath("$[?(@.membreConseil == 'Membre " + da.getId() + "')].recuPar").value("Marie Joseph"));
        for (String ordre : new String[] {"DELETE FROM vehicules.signature_bons", "UPDATE vehicules.signature_bons SET signataire = 'X'"}) {
            assertThatThrownBy(() -> jdbc.sql(ordre).update()).hasStackTraceContaining("Une signature ne change plus");
        }
        // D'autres bons le même mois sont une nouvelle remise, à signer elle aussi.
        doter(s);
    }

    @Test
    void laPersonneSigneAvecSonCompteSurLEcranDeCelleQuiRemet() throws Exception {
        String d = doter(remise("directionId", autreDirection.getId()));
        String url = d + "/signature/compte";
        Map<String, Object> s = new HashMap<>(Map.of("identifiant", directeurDj.getIdentifiant(), "motDePasse", "Faux-2026"));
        refuse(envoyer(parc, url, s), "SIGNATURE_INVALIDE");
        assertThat(utilisateurs.findById(directeurDj.getId()).orElseThrow().getTentativesEchouees()).isEqualTo(1);
        refuse(envoyer(parc, url, Map.of("identifiant", "inconnu", "motDePasse", MDP)), "SIGNATURE_INVALIDE");
        // Celle qui remet ne signe pas à la place de l'autre.
        envoyer(parc, url, Map.of("identifiant", parc.getIdentifiant(), "motDePasse", MDP)).andExpect(status().isForbidden());
        // Sans droit sur la remise, on ne peut pas s'en servir pour essayer des mots de passe.
        envoyer(chef, url, Map.of("identifiant", parc.getIdentifiant(), "motDePasse", "Faux-2026")).andExpect(status().isForbidden());
        assertThat(utilisateurs.findById(parc.getId()).orElseThrow().getTentativesEchouees()).isZero();

        // Mot de passe provisoire : un autre le connaît.
        Utilisateur provisoire = creerUtilisateur(identifiantUnique("prov"), MDP, true);
        refuse(envoyer(parc, url, Map.of("identifiant", provisoire.getIdentifiant(), "motDePasse", MDP)), "MOT_DE_PASSE_PROVISOIRE");

        // Double authentification : le code en plus du mot de passe.
        String secret = Totp.nouveauSecret();
        Utilisateur u = utilisateurs.findById(directeurDj.getId()).orElseThrow();
        u.setTotpSecretChiffre(chiffreur.chiffrer(secret));
        u.setTotpActif(true);
        utilisateurs.save(u);
        s.put("motDePasse", MDP);
        refuse(envoyer(parc, url, s), "CODE_REQUIS");
        s.put("code", "000000");
        refuse(envoyer(parc, url, s), "SIGNATURE_INVALIDE");
        s.put("code", Totp.code(secret, Totp.pas(horloge.instant())));
        envoyer(parc, url, s).andExpect(status().isCreated()).andExpect(jsonPath("$.avecCompte").value(true))
                .andExpect(jsonPath("$.image").isEmpty()).andExpect(jsonPath("$.signataire").value(u.getNomComplet()));
        // Ni le mot de passe ni le code ne sont gardés au journal.
        assertThat(jdbc.sql("SELECT count(*) FROM socle.journal_audit j WHERE j::text LIKE ?").param("%" + MDP + "%").query(Long.class).single()).isZero();
    }

    @Test
    void laPersonneConfirmeDepuisSaSession() throws Exception {
        long dossier = dossierDe(directeurDj);
        String perso = doter(remise("agentId", dossier));
        String entite = doter(remise("directionId", autreDirection.getId()));
        mvc.perform(get("/api/vehicules/mes-bons").with(en(directeurDj))).andExpect(jsonPath("$.personnels[0].peutConfirmer").value(true))
                .andExpect(jsonPath("$.recus[0].peutConfirmer").value(true));
        envoyer(chef, perso + "/confirmation", Map.of("signature", MDP)).andExpect(status().isForbidden());
        envoyer(parc, entite + "/confirmation", Map.of("signature", MDP)).andExpect(status().isForbidden());
        refuse(envoyer(directeurDj, perso + "/confirmation", Map.of("signature", "Faux-2026")), "SIGNATURE_INVALIDE");
        envoyer(directeurDj, perso + "/confirmation", Map.of("signature", MDP)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.avecCompte").value(true)).andExpect(jsonPath("$.remisPar").value("Jean Testeur"));
        envoyer(directeurDj, entite + "/confirmation", Map.of("signature", MDP)).andExpect(status().isCreated());
        mvc.perform(get("/api/vehicules/mes-bons").with(en(directeurDj))).andExpect(jsonPath("$.personnels[0].aSigner").value(false))
                .andExpect(jsonPath("$.personnels[0].signee").value(true));
        // Des bons seulement prévus ne se signent pas.
        Map<String, Object> prevue = remise("directionId", da.getId());
        prevue.remove("dateRemise");
        String p = "/api/vehicules/dotations/" + id(envoyer(parc, "/api/vehicules/dotations", prevue), "$.id");
        refuse(envoyer(parc, p + "/signature", Map.of("nom", "X", "image", dessin(true))), "RIEN_A_SIGNER");
    }

    @Test
    void leChauffeurDUneEntiteSigneSesBons() throws Exception {
        Utilisateur secretaire = avecRole("sec", "SECRETAIRE", autreDirection);
        Utilisateur chauffeur = agent("chauf", logistique);
        long dossier = dossierDe(chauffeur);
        long v = creerVehicule(10_000);
        envoyer(parc, "/api/vehicules/parc/" + v + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId()));
        doter(remise("directionId", autreDirection.getId()));
        mvc.perform(get("/api/vehicules/agents").with(en(secretaire))).andExpect(status().isOk());

        Map<String, Object> s = new HashMap<>(Map.of("vehiculeId", v, "directionId", autreDirection.getId(), "date", jour, "carburant", "DIESEL",
                "coupures", Map.of("500", 1), "retireParId", dossier));
        long id = id(envoyer(secretaire, "/api/vehicules/bons", s).andExpect(status().isCreated()).andExpect(jsonPath("$.aSigner").value(true))
                .andExpect(jsonPath("$.retireParId").value(dossier)).andExpect(jsonPath("$.retirePar").isNotEmpty()), "$.id");
        String b = "/api/vehicules/bons/" + id;
        assertThat(notifications(chauffeur, "BONS_A_CONFIRMER")).isEqualTo(1);
        mvc.perform(get("/api/vehicules/mes-bons").with(en(chauffeur))).andExpect(jsonPath("$.aConfirmer[0].id").value(id))
                .andExpect(jsonPath("$.aConfirmer[0].peutConfirmer").value(true));

        envoyer(chef, b + "/signature", Map.of("agentId", dossier, "image", dessin(true), "version", 5)).andExpect(status().isConflict());
        envoyer(secretaire, b + "/signature", Map.of("agentId", dossier, "image", dessin(true))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.exterieur").value(false));
        assertThat(notifications(chauffeur, "RECEPTION_SIGNEE")).isEqualTo(1);
        mvc.perform(get("/api/vehicules/mes-bons").with(en(chauffeur))).andExpect(jsonPath("$.aConfirmer").isEmpty());
        mvc.perform(get(b + "/signature").with(en(chauffeur))).andExpect(status().isOk());

        // Le retour et la station se complètent encore ; les bons signés, non.
        envoyer(secretaire, b + "/retour", Map.of("kilometrage", 10_100, "gallons", 1)).andExpect(status().isOk());
        s.put("kilometrage", 10_100);
        s.put("gallons", 1.1);
        remplacer(secretaire, b, s).andExpect(status().isOk());
        s.put("coupures", Map.of("500", 2));
        refuse(remplacer(secretaire, b, s), "REMISE_SIGNEE");
        // Un bon signé s'annule avec un motif ; la signature reste.
        envoyer(secretaire, b + "/annulation", Map.of("texte", "Bon rendu")).andExpect(status().isOk());
        mvc.perform(get(b + "/signature").with(en(secretaire))).andExpect(status().isOk());
    }

    @Test
    void celuiQuiRemetCompareAvecLaSignatureDuDossier() throws Exception {
        Utilisateur recoit = agent("recoit", logistique);
        long dossier = dossierDe(recoit);
        String d = doter(remise("agentId", dossier));
        String modele = d + "/signature/modele?agentId=" + dossier;
        mvc.perform(get(modele).with(en(parc))).andExpect(status().isOk()).andExpect(jsonPath("$.signature").isEmpty());
        envoyer(rh, "/api/rh/agents/" + dossier + "/signatures", Map.of("image", dessin(true))).andExpect(status().isCreated());
        // La signature d'un agent ne se montre qu'à celui qui lui remet des bons.
        mvc.perform(get(modele).with(en(directeurDj))).andExpect(status().isForbidden());
        long signature = id(mvc.perform(get(modele).with(en(parc))).andExpect(jsonPath("$.signature").value(dessin(true))), "$.signatureId");

        Map<String, Object> s = new HashMap<>(Map.of("agentId", dossier, "image", dessin(true)));
        refuse(envoyer(parc, d + "/signature", s), "COMPARAISON_OBLIGATOIRE");
        s.put("comparaison", "CONFORME");
        s.put("signatureRhId", signature - 1);
        refuse(envoyer(parc, d + "/signature", s), "COMPARAISON_OBLIGATOIRE");
        s.put("signatureRhId", signature);
        s.put("comparaison", "A_VERIFIER");
        refuse(envoyer(parc, d + "/signature", s), "MOTIF_OBLIGATOIRE");
        long avant = notifications(directeurDa, "SIGNATURE_A_VERIFIER");
        s.put("motif", "Mission urgente, badge vérifié");
        envoyer(parc, d + "/signature", s).andExpect(status().isCreated()).andExpect(jsonPath("$.aVerifier").value(true));
        assertThat(notifications(directeurDa, "SIGNATURE_A_VERIFIER")).isEqualTo(avant + 1);
        mvc.perform(get(d + "/signature").with(en(directeurDa))).andExpect(jsonPath("$.signatureDossier").value(dessin(true)))
                .andExpect(jsonPath("$.motifDoute").value("Mission urgente, badge vérifié"));
        mvc.perform(get(d + "/signature").with(en(recoit))).andExpect(status().isOk()).andExpect(jsonPath("$.signatureDossier").isEmpty());
        mvc.perform(get("/api/vehicules/dotations?mois=" + mois).with(en(parc)))
                .andExpect(jsonPath("$[?(@.agentId == " + dossier + ")].signatureAVerifier").value(true));

        // Signature conforme : rien à vérifier.
        String autre = doter(remise("agentId", dossier));
        s.put("comparaison", "CONFORME");
        envoyer(parc, autre + "/signature", s).andExpect(status().isCreated()).andExpect(jsonPath("$.aVerifier").value(false))
                .andExpect(jsonPath("$.motifDoute").isEmpty());
        assertThat(notifications(directeurDa, "SIGNATURE_A_VERIFIER")).isEqualTo(avant + 1);
    }

    @Test
    void sigaApposeLaSignatureDuDossierQuandLaPersonneConfirme() throws Exception {
        long dossier = dossierDe(directeurDj);
        envoyer(rh, "/api/rh/agents/" + dossier + "/signatures", Map.of("image", dessin(true))).andExpect(status().isCreated());
        String depuisSaSession = doter(remise("agentId", dossier));
        envoyer(directeurDj, depuisSaSession + "/confirmation", Map.of("signature", MDP)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.avecCompte").value(true)).andExpect(jsonPath("$.image").value(dessin(true)));
        String surLAutreEcran = doter(remise("directionId", autreDirection.getId()));
        envoyer(parc, surLAutreEcran + "/signature/compte", Map.of("identifiant", directeurDj.getIdentifiant(), "motDePasse", MDP))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.image").value(dessin(true)));
    }
}
