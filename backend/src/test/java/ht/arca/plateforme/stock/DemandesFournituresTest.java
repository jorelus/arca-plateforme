package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** STK-03, D-31, D-43, RG-14, RG-15 : demande, validations, service total ou partiel. */
class DemandesFournituresTest extends TestStockBase {

    Utilisateur demandeur, chef, directeur, gestionnaire;
    Magasin magasin;
    Article ramette, stylo;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        demandeur = avecRole("dem", "DEMANDEUR_FOURNITURES", comptabilite);
        chef = avecRole("chef", "CHEF_SERVICE", comptabilite);
        directeur = avecRole("dir", "DIRECTEUR", daf);
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        magasin = magasin(logistique);
        ramette = article(0);
        stylo = article(0);
        entrer(gestionnaire, magasin, ramette, 20);
        entrer(gestionnaire, magasin, stylo, 3);
    }

    private long soumettre(Utilisateur u, int ramettes, int stylos) throws Exception {
        String corps = envoyer(u, "/api/stock/demandes", Map.of("magasinId", magasin.getId(),
                "objet", "Fournitures du mois",
                "lignes", List.of(Map.of("articleId", ramette.getId(), "quantite", ramettes),
                        Map.of("articleId", stylo.getId(), "quantite", stylos))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corps, "$.demande.id")).longValue();
    }

    private List<Long> lignes(long id) throws Exception {
        String corps = mvc.perform(get("/api/stock/demandes/" + id).with(en(gestionnaire)))
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(corps, "$.lignes[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    private String url(long id, String action) {
        return "/api/stock/demandes/" + id + "/" + action;
    }

    @Test
    void circuitCompletChefPuisDirecteurPuisServicePartielPuisComplet() throws Exception {
        long id = soumettre(demandeur, 5, 2);
        assertThat(notificationsRecues(chef, "DEMANDE_A_VALIDER")).isEqualTo(1);
        assertThat(notificationsRecues(directeur, "DEMANDE_A_VALIDER")).isZero();

        // RG-15 : rien n'est servi avant les deux validations.
        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(Map.of("ligneId", lignes(id).get(0), "quantite", 1))))
                .andExpect(jsonPath("$.code").value("NON_VALIDEE"));
        // Le directeur ne passe pas avant le chef de service.
        envoyer(directeur, url(id, "validation"), Map.of()).andExpect(status().isForbidden());

        envoyer(chef, url(id, "validation"), Map.of("texte", "D'accord"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE_CHEF"))
                .andExpect(jsonPath("$.etapes[1].nature").value("VALIDATION_CHEF"))
                .andExpect(jsonPath("$.etapes[1].commentaire").value("D'accord"));
        assertThat(notificationsRecues(directeur, "DEMANDE_A_VALIDER")).isEqualTo(1);
        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(Map.of("ligneId", lignes(id).get(0), "quantite", 1))))
                .andExpect(jsonPath("$.code").value("NON_VALIDEE"));

        envoyer(directeur, url(id, "validation"), Map.of())
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
        assertThat(notificationsRecues(gestionnaire, "DEMANDE_A_SERVIR")).isEqualTo(1);
        assertThat(notificationsRecues(demandeur, "DEMANDE_VALIDEE")).isEqualTo(1);

        List<Long> l = lignes(id);
        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(
                Map.of("ligneId", l.get(0), "quantite", 5), Map.of("ligneId", l.get(1), "quantite", 1))))
                .andExpect(jsonPath("$.demande.statut").value("PARTIELLEMENT_SERVIE"))
                .andExpect(jsonPath("$.lignes[1].reste").value(1));
        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(Map.of("ligneId", l.get(1), "quantite", 1))))
                .andExpect(jsonPath("$.demande.statut").value("SERVIE"));

        assertThat(quantite(magasin, ramette)).isEqualTo(15);
        assertThat(quantite(magasin, stylo)).isEqualTo(1);
        assertThat(notificationsRecues(demandeur, "DEMANDE_SERVIE")).isEqualTo(2);
        long sorties = jdbc.sql("""
                SELECT count(*) FROM stock.mouvement m JOIN stock.ligne_demande l ON l.id = m.ligne_demande_id
                WHERE l.demande_id = ? AND m.type = 'SORTIE' AND m.direction_beneficiaire_id = ?""")
                .params(id, comptabilite.getId()).query(Long.class).single();
        assertThat(sorties).isEqualTo(3);
        assertThat(compterAudit(chef.getIdentifiant(), "MODIFICATION", "SUCCES")).isEqualTo(1);
        assertThat(compterAudit(gestionnaire.getIdentifiant(), "MODIFICATION", "SUCCES")).isEqualTo(2);
    }

    @Test
    void unRefusExigeUnMotifEtPrevientLeDemandeur() throws Exception {
        long id = soumettre(demandeur, 1, 1);
        envoyer(chef, url(id, "refus"), Map.of("texte", " ")).andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(chef, url(id, "refus"), Map.of("texte", "Stock du service suffisant"))
                .andExpect(jsonPath("$.demande.statut").value("REFUSEE"))
                .andExpect(jsonPath("$.actions.valider").value(false));
        assertThat(notificationsRecues(demandeur, "DEMANDE_REFUSEE")).isEqualTo(1);
        envoyer(directeur, url(id, "validation"), Map.of()).andExpect(jsonPath("$.code").value("ETAT_INCOMPATIBLE"));
    }

    @Test
    void personneNeValideSaPropreDemande() throws Exception {
        // La demande du chef de service va directement au directeur.
        long duChef = soumettre(chef, 1, 1);
        mvc.perform(get("/api/stock/demandes/" + duChef).with(en(chef)))
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE_CHEF"))
                .andExpect(jsonPath("$.etapes[1].commentaire").value("Demande du chef de service : étape passée."))
                .andExpect(jsonPath("$.actions.valider").value(false));
        envoyer(chef, url(duChef, "validation"), Map.of()).andExpect(status().isForbidden());
        assertThat(notificationsRecues(directeur, "DEMANDE_A_VALIDER")).isEqualTo(1);

        // Un agent qui a les deux rôles ne valide pas non plus sa demande au second niveau.
        attribuer(chef, "DIRECTEUR", daf, java.time.LocalDate.now().minusDays(1), null);
        envoyer(chef, url(duChef, "validation"), Map.of())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Vous ne pouvez pas valider votre propre demande."));

        // La demande du directeur est acquise pour la direction et part au magasin.
        long duDirecteur = soumettre(directeur, 1, 1);
        mvc.perform(get("/api/stock/demandes/" + duDirecteur).with(en(directeur)))
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
    }

    @Test
    void lesAutresServicesNeVoientPasLaDemande() throws Exception {
        long id = soumettre(demandeur, 1, 1);
        Utilisateur chefAilleurs = avecRole("chef-dj", "CHEF_SERVICE", autreDirection);
        Utilisateur demandeurVoisin = avecRole("voisin", "DEMANDEUR_FOURNITURES", comptabilite);
        mvc.perform(get("/api/stock/demandes/" + id).with(en(chefAilleurs))).andExpect(status().isNotFound());
        envoyer(chefAilleurs, url(id, "validation"), Map.of()).andExpect(status().isNotFound());
        mvc.perform(get("/api/stock/demandes/" + id).with(en(demandeurVoisin))).andExpect(status().isNotFound());
        envoyer(demandeurVoisin, url(id, "annulation"), Map.of()).andExpect(status().isNotFound());
        assertThat(notificationsRecues(chefAilleurs, "DEMANDE_A_VALIDER")).isZero();

        mvc.perform(get("/api/stock/demandes").param("vue", "A_VALIDER").with(en(chef)))
                .andExpect(jsonPath("$.elements[?(@.id == " + id + ")]").isNotEmpty());
        mvc.perform(get("/api/stock/demandes").param("vue", "A_VALIDER").with(en(chefAilleurs)))
                .andExpect(jsonPath("$.elements[?(@.id == " + id + ")]").isEmpty());
        mvc.perform(get("/api/stock/demandes").param("vue", "MES_DEMANDES").with(en(demandeur)))
                .andExpect(jsonPath("$.elements[0].id").value(id))
                .andExpect(jsonPath("$.elements[0].nombreArticles").value(2));
        mvc.perform(get("/api/stock/demandes").with(en(demandeurVoisin)))
                .andExpect(jsonPath("$.elements[?(@.id == " + id + ")]").isEmpty());
    }

    @Test
    void leServiceNeDepassePasLeStockNiLaQuantiteDemandee() throws Exception {
        long id = soumettre(demandeur, 2, 5);
        envoyer(chef, url(id, "validation"), Map.of()).andExpect(status().isOk());
        envoyer(directeur, url(id, "validation"), Map.of()).andExpect(status().isOk());
        List<Long> l = lignes(id);

        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(Map.of("ligneId", l.get(0), "quantite", 3))))
                .andExpect(jsonPath("$.code").value("QUANTITE_INVALIDE"));
        // 3 stylos en stock pour 5 demandés : tout est annulé, ramettes comprises (RG-14).
        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(
                Map.of("ligneId", l.get(0), "quantite", 2), Map.of("ligneId", l.get(1), "quantite", 5))))
                .andExpect(jsonPath("$.code").value("STOCK_INSUFFISANT"));
        assertThat(quantite(magasin, ramette)).isEqualTo(20);
        assertThat(quantite(magasin, stylo)).isEqualTo(3);

        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(
                Map.of("ligneId", l.get(0), "quantite", 2), Map.of("ligneId", l.get(1), "quantite", 3))))
                .andExpect(jsonPath("$.demande.statut").value("PARTIELLEMENT_SERVIE"));
        envoyer(gestionnaire, url(id, "cloture"), Map.of()).andExpect(jsonPath("$.code").value("MOTIF_OBLIGATOIRE"));
        envoyer(gestionnaire, url(id, "cloture"), Map.of("texte", "Stylos en rupture chez le fournisseur"))
                .andExpect(jsonPath("$.demande.statut").value("CLOTUREE"));
        assertThat(notificationsRecues(demandeur, "DEMANDE_CLOTUREE")).isEqualTo(1);
        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(Map.of("ligneId", l.get(1), "quantite", 1))))
                .andExpect(jsonPath("$.code").value("NON_VALIDEE"));
    }

    @Test
    void leDemandeurAnnuleTantQueRienNEstServi() throws Exception {
        long id = soumettre(demandeur, 1, 1);
        envoyer(chef, url(id, "annulation"), Map.of()).andExpect(status().isForbidden());
        envoyer(demandeur, url(id, "annulation"), Map.of("texte", "Erreur de saisie"))
                .andExpect(jsonPath("$.demande.statut").value("ANNULEE"));
        envoyer(chef, url(id, "validation"), Map.of()).andExpect(jsonPath("$.code").value("ETAT_INCOMPATIBLE"));
    }

    @Test
    void unGestionnaireDUnAutreServiceNeSertPas() throws Exception {
        long id = soumettre(directeur, 1, 1);  // déjà validée pour la direction
        Utilisateur autreGestionnaire = avecRole("gest-dj", "GESTIONNAIRE_STOCK", autreDirection);
        envoyer(autreGestionnaire, url(id, "service"), Map.of("lignes", List.of(Map.of("ligneId", lignes(id).get(0), "quantite", 1))))
                .andExpect(status().isNotFound());
        assertThat(notificationsRecues(autreGestionnaire, "DEMANDE_A_SERVIR")).isZero();
        mvc.perform(get("/api/stock/demandes").param("vue", "A_SERVIR").with(en(gestionnaire)))
                .andExpect(jsonPath("$.elements[?(@.id == " + id + ")]").isNotEmpty());
    }

    @Test
    void uneDemandeDUneAutreDirectionAttendLaValidationFinaleDuDirecteurDuMagasin() throws Exception {
        // La DJ demande au magasin tenu par la logistique de la DAF (D-43).
        Utilisateur demandeurDj = avecRole("dem-dj", "DEMANDEUR_FOURNITURES", autreDirection);
        Utilisateur directeurDj = avecRole("dir-dj", "DIRECTEUR", autreDirection);
        long id = soumettre(demandeurDj, 1, 1);
        assertThat(notificationsRecues(directeurDj, "DEMANDE_A_VALIDER")).isEqualTo(1);
        assertThat(notificationsRecues(directeur, "DEMANDE_A_VALIDER")).isZero();
        // Le directeur du magasin ne passe pas avant celui de la direction demandeuse.
        envoyer(directeur, url(id, "validation"), Map.of()).andExpect(status().isForbidden());

        envoyer(directeurDj, url(id, "validation"), Map.of())
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE_DIRECTION"))
                .andExpect(jsonPath("$.actions.valider").value(false));
        assertThat(notificationsRecues(directeur, "DEMANDE_A_VALIDER")).isEqualTo(1);
        envoyer(gestionnaire, url(id, "service"), Map.of("lignes", List.of(Map.of("ligneId", lignes(id).get(0), "quantite", 1))))
                .andExpect(jsonPath("$.code").value("NON_VALIDEE"));
        mvc.perform(get("/api/stock/demandes").param("vue", "A_VALIDER").with(en(directeur)))
                .andExpect(jsonPath("$.elements[?(@.id == " + id + ")]").isNotEmpty());
        envoyer(directeurDj, url(id, "validation"), Map.of()).andExpect(status().isForbidden());

        envoyer(directeur, url(id, "validation"), Map.of("texte", "Accord DAF"))
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE"))
                .andExpect(jsonPath("$.etapes[2].nature").value("VALIDATION_FINALE"));
        assertThat(notificationsRecues(gestionnaire, "DEMANDE_A_SERVIR")).isEqualTo(1);
        assertThat(notificationsRecues(demandeurDj, "DEMANDE_VALIDEE")).isEqualTo(1);
    }

    @Test
    void laDemandeDUnDirecteurEstValideeDOfficePourSaDirectionSeulement() throws Exception {
        Utilisateur directeurDj = avecRole("dir-dj", "DIRECTEUR", autreDirection);
        long id = soumettre(directeurDj, 1, 1);
        mvc.perform(get("/api/stock/demandes/" + id).with(en(directeurDj)))
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE_DIRECTION"))
                .andExpect(jsonPath("$.etapes[1].nature").value("VALIDATION_DIRECTEUR"));
        assertThat(notificationsRecues(directeur, "DEMANDE_A_VALIDER")).isEqualTo(1);
        envoyer(directeur, url(id, "refus"), Map.of("texte", "Budget épuisé"))
                .andExpect(jsonPath("$.demande.statut").value("REFUSEE"));
        assertThat(notificationsRecues(directeurDj, "DEMANDE_REFUSEE")).isEqualTo(1);
    }

    @Test
    void uneUniteEstTraiteeCommeUneDirection() throws Exception {
        // D-44 : l'unité est de rang direction ; son coordonnateur valide pour elle, puis la DAF valide.
        var unite = creerDirection("UCP", ht.arca.plateforme.socle.domaine.TypeDirection.UNITE, dg());
        var serviceUnite = creerDirection("UCP-S", ht.arca.plateforme.socle.domaine.TypeDirection.SERVICE, unite);
        Utilisateur demandeurUcp = avecRole("dem-ucp", "DEMANDEUR_FOURNITURES", serviceUnite);
        Utilisateur chefUcp = avecRole("chef-ucp", "CHEF_SERVICE", serviceUnite);
        Utilisateur coordonnateur = avecRole("coord", "DIRECTEUR", unite);
        long id = soumettre(demandeurUcp, 1, 1);
        envoyer(chefUcp, url(id, "validation"), Map.of()).andExpect(jsonPath("$.demande.statut").value("VALIDEE_CHEF"));
        envoyer(coordonnateur, url(id, "validation"), Map.of())
                .andExpect(jsonPath("$.demande.statut").value("VALIDEE_DIRECTION"));
        envoyer(directeur, url(id, "validation"), Map.of()).andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
    }
}
