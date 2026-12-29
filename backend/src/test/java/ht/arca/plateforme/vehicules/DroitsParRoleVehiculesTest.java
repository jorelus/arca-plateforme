package ht.arca.plateforme.vehicules;

import static ht.arca.plateforme.socle.MatriceDroits.ligne;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import ht.arca.plateforme.socle.MatriceDroits;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Ce que chaque rôle peut faire dans le module Véhicules. La logistique gère le parc, le directeur
 * administratif voit tout, la DG et l'auditeur consultent ; directeurs, adjoints et chefs de service
 * demandent (Orelus, 22 déc. 2026). « AUTRE_DIRECTEUR » est un directeur d'une autre direction.
 */
class DroitsParRoleVehiculesTest extends TestVehiculesBase {

    static final String DA = "DIRECTEUR";
    static final String AUTRE = "AUTRE_DIRECTEUR";
    static final String PARC = "GESTIONNAIRE_PARC";

    static final List<String> ROLES = List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE", "CHEF_SERVICE",
            DA, AUTRE, "DIRECTEUR_ADJOINT", "GESTIONNAIRE_STOCK", "DIRECTEUR_RH", "GESTIONNAIRE_PATRIMOINE", "SECRETAIRE", PARC);

    static final String LECTEURS = "DIRECTION_GENERALE AUDITEUR_INTERNE " + DA + " " + PARC;

    /** Valeurs de départ (V4_05) : la base de test est gardée. */
    static final List<Map<String, Object>> INTERVALLES = List.of(
            Map.of("operation", "VIDANGE", "kilometres", 5000, "mois", 6), Map.of("operation", "FREINS", "kilometres", 20000, "mois", 12),
            Map.of("operation", "PNEUS", "kilometres", 40000, "mois", 48), Map.of("operation", "BATTERIE", "mois", 36));

    static final Map<String, Object> DEVIS = Map.of("garage", "Garage Central", "travaux", "Freins", "devis", 5000);

    static final List<MatriceDroits.Ligne> MATRICE = List.of(
            ligne("voir ses missions et véhicules", String.join(" ", ROLES)),
            ligne("voir l'accueil", LECTEURS),
            ligne("voir le parc", LECTEURS),
            ligne("ouvrir la fiche d'un véhicule", LECTEURS),
            ligne("voir les échéances", LECTEURS),
            ligne("voir les dotations de carburant", LECTEURS),
            ligne("voir les bons des génératrices", LECTEURS),
            ligne("voir le rapport", LECTEURS),
            ligne("voir le coût d'un véhicule", LECTEURS),
            ligne("voir le stock de bons", LECTEURS),
            ligne("contrôler le stock de bons", PARC),
            ligne("voir les accidents et pannes", LECTEURS),
            ligne("déclarer une panne", DA + " " + PARC),
            ligne("voir les factures", LECTEURS),
            ligne("joindre une facture", PARC),
            ligne("voir les permis", LECTEURS),
            ligne("enregistrer un permis", PARC),
            ligne("voir les paramètres", LECTEURS),
            ligne("enregistrer un véhicule", PARC + " " + DA),
            ligne("affecter un véhicule", PARC),
            ligne("mettre un véhicule hors service", DA + " " + PARC),
            ligne("relever un compteur", PARC),
            ligne("prévoir un entretien", PARC),
            ligne("ajouter un document", PARC),
            ligne("scanner un papier", PARC),
            ligne("changer la photo d'un véhicule", PARC),
            ligne("doter une direction", PARC),
            ligne("faire un bon de génératrice", PARC),
            ligne("remettre des bons pour un véhicule", PARC),
            ligne("acheter du carburant pour la réserve", PARC),
            ligne("voir la réserve de carburant", LECTEURS),
            ligne("voir ses bons", String.join(" ", ROLES)),
            ligne("donner des bons de son entité", "SECRETAIRE DIRECTEUR_ADJOINT " + AUTRE + " " + PARC),
            ligne("faire signer la remise à une direction", PARC),
            ligne("faire signer des bons de son entité", "SECRETAIRE DIRECTEUR_ADJOINT " + AUTRE + " " + PARC),
            ligne("chercher un chauffeur", "SECRETAIRE CHEF_SERVICE DIRECTEUR_ADJOINT " + DA + " " + AUTRE + " " + PARC),
            ligne("modifier les paramètres", PARC),
            ligne("joindre un papier de réception", PARC + " " + DA),
            ligne("régler les entretiens", PARC),
            ligne("voir les demandes de réparation", String.join(" ", ROLES)),
            ligne("demander une réparation pour un véhicule de son entité", "SECRETAIRE DIRECTEUR_ADJOINT " + AUTRE + " " + PARC),
            ligne("ouvrir la demande de réparation d'un autre", LECTEURS),
            ligne("chiffrer une réparation", PARC),
            ligne("valider une réparation", DA),
            ligne("valider une réparation en dernier", "DIRECTION_GENERALE"),
            ligne("régler les montants des réparations", DA),
            ligne("régler l'écart accepté dans la réserve", DA),
            ligne("voir les demandes à attribuer", PARC),
            ligne("attribuer un véhicule", PARC),
            ligne("contrôler un véhicule au départ", PARC),
            ligne("voir les contrôles d'un véhicule", LECTEURS),
            ligne("servir une pièce", "GESTIONNAIRE_STOCK"),
            ligne("demander un véhicule", "CHEF_SERVICE DIRECTEUR_ADJOINT " + DA + " " + AUTRE + " " + PARC),
            ligne("valider pour sa direction", AUTRE),
            ligne("valider en dernier", DA));

    static Stream<Arguments> cas() {
        return MatriceDroits.developper(ROLES, MATRICE);
    }

    long vehicule;
    long generatrice;

    @BeforeEach
    void preparer() throws Exception {
        organigrammeVehicules();
        vehicule = creerVehicule(1000);
        generatrice = creerBien(patrimoine, "GEN");
    }

    @ParameterizedTest(name = "{1} · {0} · autorisé : {2}")
    @MethodSource("cas")
    void chaqueRoleNeFaitQueCeQuiLuiRevient(String action, String role, boolean autorise) throws Exception {
        Utilisateur u = agentAvec(role);
        if (action.equals("servir une pièce")) {
            // Pièce inexistante : 404 pour le magasinier, 403 pour les autres.
            int statut = envoyer(u, "/api/vehicules/pieces/0/service", Map.of()).andReturn().getResponse().getStatus();
            assertThat(statut).isEqualTo(autorise ? 404 : 403);
            return;
        }
        MatriceDroits.verifier(faire(action, u), action, role, autorise);
    }

    private Utilisateur agentAvec(String role) {
        Direction portee = switch (role) {
            case "CHEF_SERVICE", "GESTIONNAIRE_STOCK" -> comptabilite;
            case DA -> da;
            case AUTRE, "DIRECTEUR_ADJOINT", "SECRETAIRE" -> autreDirection;
            case PARC, "GESTIONNAIRE_PATRIMOINE" -> logistique;
            default -> null;
        };
        Utilisateur u = agent("r", portee == null ? dg() : portee);
        attribuer(u, role.equals(AUTRE) ? "DIRECTEUR" : role, portee, LocalDate.now().minusDays(1), null);
        return u;
    }

    private ResultActions faire(String action, Utilisateur u) throws Exception {
        String fiche = "/api/vehicules/parc/" + vehicule;
        String jour = aujourdhui().toString();
        Duration j1 = Duration.ofDays(1);
        Duration j2 = Duration.ofDays(2);
        return switch (action) {
            case "voir ses missions et véhicules" -> lire(u, "/api/vehicules/mes-vehicules");
            case "voir l'accueil" -> lire(u, "/api/vehicules/tableau-de-bord");
            case "voir le parc" -> lire(u, "/api/vehicules/parc");
            case "ouvrir la fiche d'un véhicule" -> lire(u, fiche);
            case "voir les échéances" -> lire(u, "/api/vehicules/echeances");
            case "voir les dotations de carburant" -> lire(u, "/api/vehicules/dotations?mois=2026-12");
            case "voir les bons des génératrices" -> lire(u, "/api/vehicules/bons?du=2026-12-01&au=2026-12-31");
            case "voir le stock de bons" -> lire(u, "/api/vehicules/stock-bons");
            case "contrôler le stock de bons" -> envoyer(u, "/api/vehicules/stock-bons/controle", Map.of("valeur", 500));
            case "voir les accidents et pannes" -> lire(u, "/api/vehicules/incidents");
            case "déclarer une panne" -> envoyer(u, fiche + "/incidents", Map.of("type", "PANNE", "date", jour, "circonstances", "Panne"));
            case "voir les factures" -> lire(u, "/api/vehicules/factures?du=" + jour + "&au=" + jour);
            case "joindre une facture" -> {
                long piece = id(envoyer(parc, fiche + "/remplacements", Map.of("type", "BATTERIE", "date", jour, "cout", 100)), "$.id");
                yield joindre(u, "/api/vehicules/factures/PIECE/" + piece);
            }
            case "voir les permis" -> lire(u, "/api/vehicules/permis");
            case "enregistrer un permis" -> envoyer(u, "/api/vehicules/permis", Map.of("agentId", creerDossier(rh, logistique),
                    "numero", "P-1", "dateExpiration", aujourdhui().plusYears(1).toString()));
            case "voir le rapport" -> lire(u, "/api/vehicules/rapport?du=" + jour + "&au=" + jour);
            case "voir le coût d'un véhicule" -> lire(u, fiche + "/couts");
            case "voir les paramètres" -> lire(u, "/api/vehicules/parametres");
            case "enregistrer un véhicule" -> envoyer(u, "/api/vehicules/parc", saisieVehicule(10));
            case "affecter un véhicule" -> envoyer(u, fiche + "/affectation", Map.of("type", "DIRECTION", "directionId", da.getId()));
            case "mettre un véhicule hors service" -> envoyer(u, fiche + "/statut", Map.of("statut", "HORS_SERVICE", "motif", "Panne"));
            case "relever un compteur" -> envoyer(u, fiche + "/releves", Map.of("kilometrage", 1100));
            case "prévoir un entretien" -> envoyer(u, fiche + "/entretiens", Map.of("type", "VIDANGE", "travaux", "Vidange", "dateDebut", jour));
            case "ajouter un document" -> envoyer(u, fiche + "/documents", Map.of("type", "ASSURANCE", "dateEcheance", jour));
            case "scanner un papier" -> joindre(u, "/api/vehicules/documents/" + id(envoyer(parc, fiche + "/documents",
                    Map.of("type", "ASSURANCE", "dateEcheance", jour)), "$.id") + "/scans");
            case "joindre un papier de réception" -> joindre(u, fiche + "/reception/fichiers");
            case "changer la photo d'un véhicule" -> joindre(u, fiche + "/photo");
            case "doter une direction" -> envoyer(u, "/api/vehicules/dotations",
                    Map.of("mois", jour.substring(0, 7), "directionId", da.getId(), "coupures", Map.of("500", 3)));
            case "faire un bon de génératrice" -> envoyer(u, "/api/vehicules/bons", Map.of("bienId", generatrice, "date", jour,
                    "carburant", "DIESEL", "gallons", 10, "montant", 6750));
            case "remettre des bons pour un véhicule" -> envoyer(u, "/api/vehicules/bons", Map.of("vehiculeId", vehicule,
                    "date", jour, "carburant", "DIESEL", "coupures", Map.of("500", 2)));
            case "acheter du carburant pour la réserve" -> envoyer(u, "/api/vehicules/reserve/achats",
                    Map.of("date", jour, "carburant", "DIESEL", "gallons", 10, "montant", 7_000));
            case "voir la réserve de carburant" -> lire(u, "/api/vehicules/reserve?du=" + jour + "&au=" + jour);
            case "voir ses bons" -> lire(u, "/api/vehicules/mes-bons");
            case "donner des bons de son entité" -> {
                envoyer(parc, fiche + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId()));
                envoyer(parc, "/api/vehicules/dotations", Map.of("mois", jour.substring(0, 7), "directionId", autreDirection.getId(),
                        "coupures", Map.of("500", 3), "dateRemise", jour));
                yield envoyer(u, "/api/vehicules/bons", Map.of("vehiculeId", vehicule, "directionId", autreDirection.getId(),
                        "date", jour, "carburant", "DIESEL", "coupures", Map.of("500", 2), "retirePar", "Chauffeur"));
            }
            case "faire signer la remise à une direction" -> envoyer(u, "/api/vehicules/dotations/" + id(envoyer(parc, "/api/vehicules/dotations",
                    Map.of("mois", jour.substring(0, 7), "directionId", da.getId(), "coupures", Map.of("500", 3), "dateRemise", jour)), "$.id")
                    + "/signature", Map.of("nom", "Marie Joseph", "image", dessin(true)));
            case "faire signer des bons de son entité" -> envoyer(u, "/api/vehicules/bons/" + id(faire("donner des bons de son entité", parc), "$.id")
                    + "/signature", Map.of("nom", "Marie Joseph", "image", dessin(true)));
            case "chercher un chauffeur" -> lire(u, "/api/vehicules/agents");
            case "régler les entretiens" -> remplacer(u, "/api/vehicules/intervalles", INTERVALLES);
            case "modifier les paramètres" -> remplacer(u, "/api/vehicules/parametres", Map.of("serviceGestionnaireId",
                    logistique.getId(), "rappelKm", 500, "rappelJours", 14, "echeanceJours", 30));
            case "voir les demandes de réparation" -> lire(u, "/api/vehicules/reparations");
            case "demander une réparation pour un véhicule de son entité" -> {
                envoyer(parc, fiche + "/affectation", Map.of("type", "DIRECTION", "directionId", autreDirection.getId()));
                yield envoyer(u, fiche + "/reparations", Map.of("probleme", "Freins"));
            }
            case "ouvrir la demande de réparation d'un autre" -> lire(u, reparation());
            case "chiffrer une réparation" -> remplacer(u, reparation() + "/devis", DEVIS);
            case "valider une réparation", "valider une réparation en dernier" -> {
                boolean finale = action.endsWith("en dernier");
                if (finale) {
                    remplacer(directeurDa, "/api/vehicules/parametres/reparations", Map.of("limiteDab", 100));
                }
                String d = reparation();
                remplacer(parc, d + "/devis", DEVIS);
                if (finale) {
                    envoyer(directeurDa, d + "/validation", Map.of());
                }
                yield envoyer(u, d + "/validation", Map.of());
            }
            case "régler les montants des réparations" -> remplacer(u, "/api/vehicules/parametres/reparations", Map.of("limiteLogistique", 1000));
            case "régler l'écart accepté dans la réserve" -> remplacer(u, "/api/vehicules/parametres/reserve", Map.of("pourcent", 1, "gallons", 5));
            case "voir les demandes à attribuer" -> lire(u, "/api/vehicules/demandes?vue=A_ATTRIBUER");
            case "attribuer un véhicule" -> envoyer(u, "/api/vehicules/demandes/" + demandeValidee(j1, j2) + "/attribution",
                    Map.of("vehiculeId", vehicule));
            case "contrôler un véhicule au départ" -> {
                long d = demandeValidee(Duration.ofHours(2), j2);
                attribuer(d, vehicule, null);
                yield envoyer(u, "/api/vehicules/demandes/" + d + "/controle-depart", controle(Map.of()));
            }
            case "voir les contrôles d'un véhicule" -> lire(u, fiche + "/controles");
            case "demander un véhicule" -> envoyer(u, "/api/vehicules/demandes", saisieDemande(j1, j2));
            case "valider pour sa direction" -> envoyer(u, "/api/vehicules/demandes/" + demander(chef, j1, j2) + "/validation", Map.of());
            case "valider en dernier" -> envoyer(u, "/api/vehicules/demandes/" + demander(directeurDj, j1, j2) + "/validation", Map.of());
            default -> throw new IllegalArgumentException(action);
        };
    }

    private String reparation() throws Exception {
        return "/api/vehicules/reparations/" + id(envoyer(parc, "/api/vehicules/parc/" + vehicule + "/reparations", Map.of("probleme", "Freins")), "$.id");
    }

    private ResultActions joindre(Utilisateur u, String url) throws Exception {
        return mvc.perform(multipart(url).file(new MockMultipartFile("fichier", "photo.png", "image/png", new byte[] {1})).with(en(u)).with(csrf()));
    }

    private ResultActions lire(Utilisateur u, String url) throws Exception {
        return mvc.perform(get(url).with(en(u)));
    }
}
