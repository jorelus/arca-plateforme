package ht.arca.plateforme.stock;

import static ht.arca.plateforme.socle.MatriceDroits.ligne;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.MatriceDroits;
import ht.arca.plateforme.rh.TestRhBase;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Ce que chaque rôle peut et ne peut pas faire dans le socle et le Stock, action par action.
 * Chaque rôle est donné à un agent neuf, avec sa portée habituelle : socle (DG, auditeur,
 * administrateur) sur toute l'ARCA ; demandeur et chef sur le service comptabilité ; directeur sur
 * la direction ; gestionnaire de stock sur le service logistique, qui gère le magasin.
 * L'administrateur n'a aucun droit métier : il ne fait ni demande, ni entrée, ni validation.
 */
class DroitsParRoleTest extends TestStockBase {

    static final List<String> ROLES = List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE",
            "DEMANDEUR_FOURNITURES", "CHEF_SERVICE", "DIRECTEUR", "GESTIONNAIRE_STOCK");

    static final String TOUS = String.join(" ", ROLES);

    static final List<MatriceDroits.Ligne> MATRICE = List.of(
            // Socle
            ligne("consulter l'organigramme", "ADMIN_PLATEFORME DIRECTION_GENERALE AUDITEUR_INTERNE"),
            ligne("modifier l'organigramme", "ADMIN_PLATEFORME"),
            ligne("consulter les comptes", "ADMIN_PLATEFORME AUDITEUR_INTERNE"),
            ligne("créer un compte", "ADMIN_PLATEFORME"),
            ligne("attribuer un rôle", "ADMIN_PLATEFORME"),
            ligne("voir la plateforme comme un agent", "ADMIN_PLATEFORME"),
            ligne("consulter les rôles", "ADMIN_PLATEFORME AUDITEUR_INTERNE"),
            ligne("créer un rôle", "ADMIN_PLATEFORME"),
            ligne("consulter le journal d'audit", "ADMIN_PLATEFORME AUDITEUR_INTERNE"),
            ligne("exporter le journal d'audit", "ADMIN_PLATEFORME AUDITEUR_INTERNE"),
            // Stock
            ligne("consulter le catalogue", TOUS),
            ligne("créer un article", "GESTIONNAIRE_STOCK"),
            ligne("créer un magasin", "GESTIONNAIRE_STOCK"),
            ligne("consulter l'état du stock", "ADMIN_PLATEFORME DIRECTION_GENERALE AUDITEUR_INTERNE GESTIONNAIRE_STOCK"),
            ligne("enregistrer une entrée", "GESTIONNAIRE_STOCK"),
            ligne("joindre la facture d'une livraison", "GESTIONNAIRE_STOCK"),
            ligne("consulter les factures d'une livraison", "ADMIN_PLATEFORME DIRECTION_GENERALE AUDITEUR_INTERNE GESTIONNAIRE_STOCK"),
            ligne("faire une demande de fournitures", "DEMANDEUR_FOURNITURES CHEF_SERVICE DIRECTEUR GESTIONNAIRE_STOCK"),
            ligne("valider une demande (1er niveau, service)", "CHEF_SERVICE"),
            ligne("valider une demande (2e niveau, direction)", "DIRECTEUR"),
            ligne("servir une demande validée", "GESTIONNAIRE_STOCK"),
            ligne("faire signer les articles remis", "GESTIONNAIRE_STOCK"),
            ligne("ouvrir un inventaire", "GESTIONNAIRE_STOCK"));

    static Stream<Arguments> cas() {
        return MatriceDroits.developper(ROLES, MATRICE);
    }

    Magasin magasin;
    Article article;
    Utilisateur magasinier, demandeurFixe, chefFixe, directeurFixe;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        magasin = magasin(logistique);
        article = article(0);
        magasinier = avecRole("mag", "GESTIONNAIRE_STOCK", logistique);
        entrer(magasinier, magasin, article, 50);
    }

    @ParameterizedTest(name = "{1} · {0} · autorisé : {2}")
    @MethodSource("cas")
    void chaqueRoleNeFaitQueCeQuiLuiRevient(String action, String role, boolean autorise) throws Exception {
        Utilisateur agent = agentAvec(role);
        MatriceDroits.verifier(faire(action, agent), action, role, autorise);
    }

    /** Un agent neuf qui n'a que ce rôle, avec sa portée habituelle. */
    private Utilisateur agentAvec(String role) {
        Direction portee = switch (role) {
            case "DEMANDEUR_FOURNITURES", "CHEF_SERVICE" -> comptabilite;
            case "DIRECTEUR" -> daf;
            case "GESTIONNAIRE_STOCK" -> logistique;
            default -> null;
        };
        Utilisateur u = agent(role.toLowerCase().replace('_', '-'), portee == null ? dg() : portee);
        attribuer(u, role, portee, LocalDate.now().minusDays(1), null);
        return u;
    }

    private ResultActions faire(String action, Utilisateur u) throws Exception {
        return switch (action) {
            case "consulter l'organigramme" -> mvc.perform(get("/api/directions").with(en(u)));
            case "modifier l'organigramme" -> envoyer(u, "/api/directions", Map.of(
                    "code", code("S"), "libelle", "Nouveau service", "type", "SERVICE", "parentId", daf.getId()));
            case "consulter les comptes" -> mvc.perform(get("/api/utilisateurs").with(en(u)));
            case "créer un compte" -> envoyer(u, "/api/utilisateurs", Map.of(
                    "identifiant", identifiantUnique("nouv"), "nom", "Nouveau", "prenom", "Agent",
                    "directionId", comptabilite.getId()));
            case "attribuer un rôle" -> envoyer(u, "/api/utilisateurs/" + agent("cible", comptabilite).getId() + "/roles",
                    Map.of("roleId", roles.findByCode("DEMANDEUR_FOURNITURES").orElseThrow().getId(),
                            "directionId", comptabilite.getId()));
            case "voir la plateforme comme un agent" -> envoyer(u,
                    "/api/utilisateurs/" + agent("cible", comptabilite).getId() + "/apercu", Map.of());
            case "consulter les rôles" -> mvc.perform(get("/api/roles").with(en(u)));
            case "créer un rôle" -> envoyer(u, "/api/roles", Map.of(
                    "code", code("ROLE_TEST").replace('-', '_'), "libelle", "Rôle d'essai", "module", "SOCLE"));
            case "consulter le journal d'audit" -> mvc.perform(get("/api/journal").with(en(u)));
            case "exporter le journal d'audit" -> mvc.perform(get("/api/journal/export").with(en(u)));
            case "consulter le catalogue" -> mvc.perform(get("/api/stock/articles").with(en(u)));
            case "créer un article" -> envoyer(u, "/api/stock/articles", Map.of(
                    "code", code("ART"), "libelle", "Agrafeuse", "unite", "pièce", "seuilAlerte", 0,
                    "categorieId", categories.trouverParCode("BUREAU").orElseThrow().getId()));
            case "créer un magasin" -> envoyer(u, "/api/stock/magasins", Map.of(
                    "code", code("MAG"), "libelle", "Magasin annexe", "directionId", logistique.getId()));
            case "consulter l'état du stock" -> mvc.perform(get("/api/stock/magasins/" + magasin.getId() + "/etat").with(en(u)));
            case "enregistrer une entrée" -> envoyer(u, "/api/stock/magasins/" + magasin.getId() + "/entrees", Map.of(
                    "fournisseur", "Papeterie du Centre", "dateReception", LocalDate.now().minusDays(1).toString(),
                    "lignes", List.of(Map.of("articleId", article.getId(), "quantite", 5))));
            case "joindre la facture d'une livraison" -> mvc.perform(multipart("/api/stock/entrees/" + livraison() + "/factures")
                    .file(new MockMultipartFile("fichier", "facture.pdf", "application/pdf", "%PDF".getBytes())).with(en(u)).with(csrf()));
            case "consulter les factures d'une livraison" -> mvc.perform(get("/api/stock/entrees/" + livraison() + "/factures").with(en(u)));
            case "faire une demande de fournitures" -> envoyer(u, "/api/stock/demandes", demande());
            case "valider une demande (1er niveau, service)" ->
                    envoyer(u, "/api/stock/demandes/" + demandeSoumise() + "/validation", Map.of());
            case "valider une demande (2e niveau, direction)" ->
                    envoyer(u, "/api/stock/demandes/" + demandeValideeParLeChef() + "/validation", Map.of());
            case "servir une demande validée" -> servir(u);
            case "faire signer les articles remis" -> {
                List<Integer> service = JsonPath.read(servir(magasinier).andReturn().getResponse().getContentAsString(),
                        "$.etapes[?(@.nature == 'SERVICE')].id");
                yield envoyer(u, "/api/receptions/services/" + service.get(0) + "/signature",
                        Map.of("nom", "Marie Joseph", "image", TestRhBase.dessin(true)));
            }
            case "ouvrir un inventaire" -> envoyer(u, "/api/stock/magasins/" + magasin.getId() + "/inventaires", Map.of("nature", "PERIODIQUE"));
            default -> throw new IllegalArgumentException("Action sans requête : " + action);
        };
    }

    /** Sert un article d'une demande validée. */
    private ResultActions servir(Utilisateur u) throws Exception {
        long id = demandeValidee();
        long ligne = ((Number) JsonPath.read(mvc.perform(get("/api/stock/demandes/" + id).with(en(magasinier)))
                .andReturn().getResponse().getContentAsString(), "$.lignes[0].id")).longValue();
        return envoyer(u, "/api/stock/demandes/" + id + "/service", Map.of("lignes", List.of(Map.of("ligneId", ligne, "quantite", 1))));
    }

    // ---- Demandes préparées par d'autres agents du même service -----------------------------------

    private Map<String, Object> demande() {
        return Map.of("magasinId", magasin.getId(), "objet", "Fournitures du mois",
                "lignes", List.of(Map.of("articleId", article.getId(), "quantite", 2)));
    }

    private long demandeSoumise() throws Exception {
        demandeurFixe = avecRole("dem", "DEMANDEUR_FOURNITURES", comptabilite);
        String corps = envoyer(demandeurFixe, "/api/stock/demandes", demande())
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corps, "$.demande.id")).longValue();
    }

    private long demandeValideeParLeChef() throws Exception {
        long id = demandeSoumise();
        chefFixe = avecRole("chef", "CHEF_SERVICE", comptabilite);
        envoyer(chefFixe, "/api/stock/demandes/" + id + "/validation", Map.of()).andExpect(status().isOk());
        return id;
    }

    private long demandeValidee() throws Exception {
        long id = demandeValideeParLeChef();
        directeurFixe = avecRole("dir", "DIRECTEUR", daf);
        envoyer(directeurFixe, "/api/stock/demandes/" + id + "/validation", Map.of()).andExpect(status().isOk());
        return id;
    }

    private long livraison() {
        return jdbc.sql("SELECT min(id) FROM stock.entree WHERE magasin_id = ?").param(magasin.getId()).query(Long.class).single();
    }

    private static String code(String prefixe) {
        return (prefixe + "-" + UUID.randomUUID().toString().substring(0, 6)).toUpperCase();
    }
}
