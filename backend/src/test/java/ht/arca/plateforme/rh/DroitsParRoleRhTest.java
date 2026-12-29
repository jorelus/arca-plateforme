package ht.arca.plateforme.rh;

import static ht.arca.plateforme.socle.MatriceDroits.ligne;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import ht.arca.plateforme.socle.MatriceDroits;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.HashMap;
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
 * Ce que chaque rôle peut faire dans le module RH, action par action. RG-20 : seuls les
 * gestionnaires RH ouvrent le dossier d'un autre ; la DG, l'auditeur et l'administrateur n'y ont pas
 * accès. Chacun ouvre son propre dossier.
 */
class DroitsParRoleRhTest extends TestRhBase {

    static final List<String> ROLES = List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE",
            "CHEF_SERVICE", "DIRECTEUR", "DGA", "GESTIONNAIRE_STOCK", "GESTIONNAIRE_RH",
            "CHEF_SERVICE_RH", "DIRECTEUR_RH");

    static final String TOUS = String.join(" ", ROLES);

    static final List<MatriceDroits.Ligne> MATRICE = List.of(
            ligne("consulter son propre dossier", TOUS),
            ligne("chercher dans les dossiers", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ouvrir le dossier d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("créer un dossier", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier un dossier", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("relier un compte à un dossier", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("déposer une pièce", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("poser la photo d'un dossier", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("voir la signature d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("enregistrer la signature d'un agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("remplacer la signature d'un agent", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("lister les pièces d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ouvrir un départ", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("retirer une période de service", "DIRECTEUR_RH"),
            ligne("demander une modification de dossier", "GESTIONNAIRE_RH"),
            ligne("voir la famille d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ajouter un proche", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier un proche", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("retirer un proche", "DIRECTEUR_RH"),
            ligne("voir la carrière d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ajouter un événement de carrière", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier un événement de carrière", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("retirer un événement de carrière", "DIRECTEUR_RH"),
            ligne("voir la discipline d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ajouter une sanction", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier une sanction", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("retirer une sanction", "DIRECTEUR_RH"),
            ligne("voir les formations d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ajouter une formation", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier une formation", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("retirer une formation", "DIRECTEUR_RH"),
            ligne("voir l'assurance et la retraite d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("remplir l'assurance et la retraite", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier l'assurance et la retraite", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("voir les prêts d'un autre agent", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ajouter un prêt", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier un prêt", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("retirer un prêt", "DIRECTEUR_RH"),
            ligne("voir les prêts internes à décider", "DIRECTEUR_RH DIRECTION_GENERALE DGA"),
            ligne("voir les décisions du DGA sur les prêts", "DIRECTION_GENERALE DGA"),
            // Postes prévus et demandes de poste : la direction demande, la RH vérifie, le DG ou le DGA décide
            ligne("voir les postes vacants", TOUS),
            ligne("voir le tableau des postes", "CHEF_SERVICE DIRECTEUR DGA DIRECTION_GENERALE GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ajouter un poste prévu", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("modifier un poste prévu", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("supprimer un poste prévu", "DIRECTEUR_RH"),
            ligne("demander un poste", "DIRECTEUR DIRECTEUR_RH"),
            ligne("vérifier une demande de poste", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("décider d'une demande de poste", "DIRECTION_GENERALE DGA"),
            // Plan de formation : la direction propose, la RH compose, le DG ou le DGA approuve
            ligne("voir le plan de formation", "CHEF_SERVICE DIRECTEUR DGA DIRECTION_GENERALE GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("proposer une formation", "DIRECTEUR CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("voir les besoins de formation relevés", "DIRECTEUR CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("retenir une formation", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("soumettre le plan de formation", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("approuver le plan de formation", "DIRECTION_GENERALE DGA"),
            ligne("voir les modifications à valider", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            // Congés (D-41 : la DRH contrôle et approuve, la DG décide en dernier)
            ligne("demander un congé pour soi", TOUS),
            ligne("saisir un congé pour un agent sans compte", "CHEF_SERVICE DIRECTEUR GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("donner l'avis du supérieur immédiat", "CHEF_SERVICE"),
            ligne("donner l'avis du directeur", "DIRECTEUR"),
            ligne("donner l'avis du DGA", "DGA"),
            ligne("contrôler et approuver un congé (DRH)", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("décider d'un congé (DG)", "DGA DIRECTION_GENERALE"),
            ligne("ajuster le droit à congé d'un agent", "CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("ajouter un jour férié", "DIRECTEUR_RH"),
            ligne("voir le calendrier des absences", "CHEF_SERVICE DIRECTEUR DGA DIRECTION_GENERALE GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            // Intérims (Orelus, 29 déc. 2026)
            ligne("voir les intérims à organiser", "ADMIN_PLATEFORME DGA DIRECTION_GENERALE"),
            // Présences (RH-03)
            ligne("consulter la feuille de présence", "CHEF_SERVICE DIRECTEUR GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"),
            ligne("saisir les présences", "GESTIONNAIRE_RH CHEF_SERVICE_RH DIRECTEUR_RH"));

    static Stream<Arguments> cas() {
        return MatriceDroits.developper(ROLES, MATRICE);
    }

    Utilisateur gestionnaire, chefFixe, directeurFixe, dgaFixe, employe;
    long dossier;
    long annuel;

    @BeforeEach
    void preparer() throws Exception {
        organigramme();
        gestionnaire = avecRole("rh", "DIRECTEUR_RH", null);
        dossier = creerDossier(gestionnaire, comptabilite);
        annuel = jdbc.sql("SELECT id FROM rh.type_conge WHERE code = 'ANNUEL'").query(Long.class).single();
    }

    /** Une période de service du dossier, créée par le DRH. */
    private long periode() throws Exception {
        String r = envoyer(gestionnaire, "/api/rh/agents/" + dossier + "/periodes",
                Map.of("statutEmploi", "CONTRACTUEL", "dateDebut", "2020-01-01")).andReturn().getResponse()
                .getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(r, "$.id")).longValue();
    }

    private static final Map<String, Object> PROCHE = Map.of("lien", "ENFANT", "nom", "Pierre", "prenom", "Anna");
    private static final Map<String, Object> PROMOTION = Map.of("type", "PROMOTION", "dateEffet", "2025-10-01",
            "poste", "Chef comptable");

    private static final Map<String, Object> SANCTION = Map.of("type", "BLAME", "dateDecision", "2026-10-01",
            "motif", "Absences répétées");
    private static final Map<String, Object> FORMATION = Map.of("intitule", "Comptabilité publique",
            "dateDebut", "2025-03-03");
    private static final Map<String, Object> PRET = Map.of("type", "INTERNE", "montant", 40000);
    private static final Map<String, Object> PROTECTION = Map.of("assureur", "OFATMA");

    private String sousDossier(String rubrique) {
        return "/api/rh/agents/" + dossier + "/" + rubrique;
    }

    /** Une ligne d'une rubrique du dossier (proche, événement, sanction…), ajoutée par la RH. */
    private long ajoute(String rubrique, Map<String, Object> corps) throws Exception {
        String r = envoyer(gestionnaire, sousDossier(rubrique), corps).andReturn().getResponse().getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(r, "$.id")).longValue();
    }

    private Map<String, Object> posteAPrevoir() {
        return Map.of("directionId", comptabilite.getId(), "intitule", "Caissier", "nombre", 2);
    }

    private Map<String, Object> creationDemandee() {
        return Map.of("nature", "CREER", "directionId", comptabilite.getId(), "intitule", "Auditeur", "nombre", 1,
                "motif", "Nouvelles missions", "profil", "Licence en gestion");
    }

    private long poste() throws Exception {
        return identifiant(envoyer(gestionnaire, "/api/rh/postes", posteAPrevoir()));
    }

    private long demandePoste() throws Exception {
        return identifiant(envoyer(gestionnaire, "/api/rh/demandes-poste", creationDemandee()));
    }

    private ResultActions verifierPoste(Utilisateur u, long id) throws Exception {
        return envoyer(u, "/api/rh/demandes-poste/" + id + "/verification",
                Map.of("accepter", true, "recrutement", "INTERNE", "budgetPrevu", true));
    }

    /** Plan de l'exercice en cours, vidé puis préparé avec une formation : retenue par le DRH ou proposée par le directeur. */
    private long formation(boolean retenue) throws Exception {
        jdbc.sql("DELETE FROM rh.formation_prevue").update();
        jdbc.sql("DELETE FROM rh.plan_formation").update();
        Utilisateur auteur = retenue ? gestionnaire : avecRole("fdir", "DIRECTEUR", da);
        return identifiant(envoyer(auteur, planFormation() + "/formations", formationPrevue(comptabilite.getId())));
    }

    private String planFormation() {
        LocalDate jour = LocalDate.now(horloge);
        return "/api/rh/plans-formation/" + (jour.getMonthValue() >= 10 ? jour.getYear() : jour.getYear() - 1);
    }

    private static Map<String, Object> formationPrevue(Long directionId) {
        return Map.of("directionId", directionId, "intitule", "Excel", "objectif", "Mieux tenir les comptes", "nature",
                "PERFECTIONNEMENT", "etranger", false, "trimestre", 2, "nombre", 3, "cout", 45000);
    }

    private static long identifiant(ResultActions r) throws Exception {
        return ((Number) com.jayway.jsonpath.JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private int semaine = 0;

    /** Demande de l'employé, avancée jusqu'à l'étape voulue par les titulaires fixes. */
    private long demandeA(String etape) throws Exception {
        // Titulaires fixes de chaque étape et employé demandeur, créés seulement pour les cas de congé.
        chefFixe = avecRole("chef", "CHEF_SERVICE", comptabilite);
        directeurFixe = avecRole("dir", "DIRECTEUR", da);
        dgaFixe = avecRole("dga", "DGA", null);
        employe = agent("employe", comptabilite);
        remplacer(gestionnaire, "/api/rh/agents/" + dossier + "/compte", Map.of("utilisateurId", employe.getId()));
        LocalDate lundi = LocalDate.of(2027, 1, 4).plusWeeks(semaine++);
        String r = envoyer(employe, "/api/rh/conges", Map.of("typeId", annuel, "dateDebut", lundi.toString(),
                "dateFin", lundi.plusDays(1).toString(), "signature", "MotDePasse-2026")).andReturn().getResponse().getContentAsString();
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(r, "$.demande.id")).longValue();
        List<Utilisateur> avant = switch (etape) {
            case "AVIS_SUPERIEUR" -> List.of();
            case "AVIS_DIRECTEUR" -> List.of(chefFixe);
            case "AVIS_DGA" -> List.of(chefFixe, directeurFixe);
            case "CONTROLE_DRH" -> List.of(chefFixe, directeurFixe);
            default -> List.of(chefFixe, directeurFixe, gestionnaire);
        };
        for (Utilisateur u : avant) {
            envoyer(u, "/api/rh/conges/" + id + "/traitement", Map.of("avis", "FAVORABLE", "signature", "MotDePasse-2026"));
        }
        return id;
    }

    private void activerEtapeDga(boolean actif) {
        jdbc.sql("UPDATE rh.etape_circuit_conge SET actif = ? WHERE code = 'AVIS_DGA'").param(actif).update();
    }

    private ResultActions avis(Utilisateur u, long id) throws Exception {
        return envoyer(u, "/api/rh/conges/" + id + "/traitement", Map.of("avis", "FAVORABLE", "signature", "MotDePasse-2026"));
    }

    @ParameterizedTest(name = "{1} · {0} · autorisé : {2}")
    @MethodSource("cas")
    void chaqueRoleNeFaitQueCeQuiLuiRevient(String action, String role, boolean autorise) throws Exception {
        MatriceDroits.verifier(faire(action, agentAvec(role)), action, role, autorise);
    }

    private Utilisateur agentAvec(String role) {
        Direction portee = switch (role) {
            case "CHEF_SERVICE", "GESTIONNAIRE_STOCK" -> comptabilite;
            case "DIRECTEUR" -> da;
            default -> null;
        };
        Utilisateur u = agent(role.toLowerCase().replace('_', '-'), portee == null ? dg() : portee);
        attribuer(u, role, portee, LocalDate.now().minusDays(1), null);
        return u;
    }

    private ResultActions faire(String action, Utilisateur u) throws Exception {
        return switch (action) {
            case "consulter son propre dossier" -> {
                long sien = creerDossier(gestionnaire, comptabilite);
                remplacer(gestionnaire, "/api/rh/agents/" + sien + "/compte", Map.of("utilisateurId", u.getId()));
                yield mvc.perform(get("/api/rh/agents/" + sien).with(en(u)));
            }
            case "chercher dans les dossiers" -> mvc.perform(get("/api/rh/agents").with(en(u)));
            case "ouvrir le dossier d'un autre agent" -> mvc.perform(get("/api/rh/agents/" + dossier).with(en(u)));
            case "créer un dossier" -> envoyer(u, "/api/rh/agents", saisieAgent(comptabilite));
            case "modifier un dossier" -> {
                Map<String, Object> s = saisieAgent(comptabilite);
                s.remove("matricule"); // le matricule ne change pas
                yield remplacer(u, "/api/rh/agents/" + dossier, s);
            }
            case "relier un compte à un dossier" -> remplacer(u, "/api/rh/agents/" + dossier + "/compte",
                    Map.of("utilisateurId", agent("cible", comptabilite).getId()));
            case "déposer une pièce" -> mvc.perform(multipart("/api/rh/agents/" + dossier + "/pieces")
                    .file(new MockMultipartFile("fichier", "cv.pdf", "application/pdf", "%PDF".getBytes()))
                    .param("categorie", "AUTRE").param("libelle", "CV").with(en(u)).with(csrf()));
            case "poser la photo d'un dossier" -> mvc.perform(multipart("/api/rh/agents/" + dossier + "/photo")
                    .file(new MockMultipartFile("fichier", "photo.png", "image/png", DossierCompletTest.PNG))
                    .with(en(u)).with(csrf()));
            case "voir la signature d'un autre agent" -> mvc.perform(get("/api/rh/agents/" + dossier + "/signatures").with(en(u)));
            case "enregistrer la signature d'un agent" -> envoyer(u, "/api/rh/agents/" + creerDossier(gestionnaire, da) + "/signatures",
                    Map.of("image", dessin(true)));
            case "remplacer la signature d'un agent" -> {
                String url = "/api/rh/agents/" + creerDossier(gestionnaire, da) + "/signatures";
                envoyer(gestionnaire, url, Map.of("image", dessin(true)));
                yield envoyer(u, url, Map.of("image", dessin(true), "motif", "Nouvelle signature"));
            }
            case "lister les pièces d'un autre agent" -> mvc.perform(get("/api/rh/agents/" + dossier + "/pieces").with(en(u)));
            case "retirer une période de service" -> mvc.perform(delete("/api/rh/agents/" + dossier + "/periodes/"
                    + periode()).with(en(u)).with(csrf()));
            case "voir la famille d'un autre agent" -> mvc.perform(get(sousDossier("proches")).with(en(u)));
            case "ajouter un proche" -> envoyer(u, sousDossier("proches"), PROCHE);
            case "modifier un proche" -> remplacer(u, sousDossier("proches") + "/" + ajoute("proches", PROCHE), PROCHE);
            case "retirer un proche" -> mvc.perform(delete(sousDossier("proches") + "/" + ajoute("proches", PROCHE))
                    .with(en(u)).with(csrf()));
            case "voir la carrière d'un autre agent" -> mvc.perform(get(sousDossier("carriere")).with(en(u)));
            case "ajouter un événement de carrière" -> envoyer(u, sousDossier("carriere"), PROMOTION);
            case "modifier un événement de carrière" -> remplacer(u,
                    sousDossier("carriere") + "/" + ajoute("carriere", PROMOTION), PROMOTION);
            case "retirer un événement de carrière" -> mvc.perform(delete(sousDossier("carriere") + "/"
                    + ajoute("carriere", PROMOTION)).with(en(u)).with(csrf()));
            case "voir la discipline d'un autre agent" -> mvc.perform(get(sousDossier("sanctions")).with(en(u)));
            case "ajouter une sanction" -> envoyer(u, sousDossier("sanctions"), SANCTION);
            case "modifier une sanction" -> remplacer(u, sousDossier("sanctions") + "/" + ajoute("sanctions", SANCTION), SANCTION);
            case "retirer une sanction" -> mvc.perform(delete(sousDossier("sanctions") + "/" + ajoute("sanctions", SANCTION))
                    .with(en(u)).with(csrf()));
            case "voir les formations d'un autre agent" -> mvc.perform(get(sousDossier("formations")).with(en(u)));
            case "ajouter une formation" -> envoyer(u, sousDossier("formations"), FORMATION);
            case "modifier une formation" -> remplacer(u, sousDossier("formations") + "/" + ajoute("formations", FORMATION), FORMATION);
            case "retirer une formation" -> mvc.perform(delete(sousDossier("formations") + "/" + ajoute("formations", FORMATION))
                    .with(en(u)).with(csrf()));
            case "voir l'assurance et la retraite d'un autre agent" -> mvc.perform(get(sousDossier("protection")).with(en(u)));
            case "remplir l'assurance et la retraite" -> envoyer(u,
                    "/api/rh/agents/" + creerDossier(gestionnaire, comptabilite) + "/protection", PROTECTION);
            case "modifier l'assurance et la retraite" -> {
                envoyer(gestionnaire, sousDossier("protection"), PROTECTION);
                yield remplacer(u, sousDossier("protection"), PROTECTION);
            }
            case "voir les prêts d'un autre agent" -> mvc.perform(get(sousDossier("prets")).with(en(u)));
            case "ajouter un prêt" -> envoyer(u, sousDossier("prets"), PRET);
            case "modifier un prêt" -> remplacer(u, sousDossier("prets") + "/" + ajoute("prets", PRET), PRET);
            case "voir les postes vacants" -> mvc.perform(get("/api/rh/postes/vacants").with(en(u)));
            case "voir le tableau des postes" -> mvc.perform(get("/api/rh/postes").with(en(u)));
            case "ajouter un poste prévu" -> envoyer(u, "/api/rh/postes", posteAPrevoir());
            case "modifier un poste prévu" -> remplacer(u, "/api/rh/postes/" + poste(), posteAPrevoir());
            case "supprimer un poste prévu" -> mvc.perform(delete("/api/rh/postes/" + poste()).with(en(u)).with(csrf()));
            case "demander un poste" -> envoyer(u, "/api/rh/demandes-poste", creationDemandee());
            case "vérifier une demande de poste" -> verifierPoste(u, demandePoste());
            case "décider d'une demande de poste" -> {
                long id = demandePoste();
                verifierPoste(gestionnaire, id);
                yield envoyer(u, "/api/rh/demandes-poste/" + id + "/decision", Map.of("accorder", true));
            }
            case "voir le plan de formation" -> mvc.perform(get(planFormation()).with(en(u)));
            case "proposer une formation" -> envoyer(u, planFormation() + "/formations", formationPrevue(comptabilite.getId()));
            case "voir les besoins de formation relevés" -> mvc.perform(get(planFormation() + "/besoins").with(en(u)));
            case "retenir une formation" -> envoyer(u, "/api/rh/formations-prevues/" + formation(false) + "/retenue", Map.of());
            case "soumettre le plan de formation" -> {
                formation(true);
                yield envoyer(u, planFormation() + "/soumission", Map.of());
            }
            case "approuver le plan de formation" -> {
                formation(true);
                envoyer(gestionnaire, planFormation() + "/soumission", Map.of());
                yield envoyer(u, planFormation() + "/decision", Map.of("approuver", true));
            }
            case "voir les prêts internes à décider" -> mvc.perform(get("/api/rh/demandes-pret").with(en(u)));
            case "voir les décisions du DGA sur les prêts" -> mvc.perform(get("/api/rh/demandes-pret/revisables").with(en(u)));
            case "retirer un prêt" -> mvc.perform(delete(sousDossier("prets") + "/" + ajoute("prets", PRET))
                    .with(en(u)).with(csrf()));
            case "demander une modification de dossier" -> envoyer(u, "/api/rh/agents/" + dossier
                    + "/demandes-modification", Map.of("saisie", sansMatricule(saisieAgent(comptabilite)), "motif", "Erreur de saisie"));
            case "voir les modifications à valider" -> mvc.perform(get("/api/rh/demandes-modification").with(en(u)));
            case "ouvrir un départ" -> envoyer(u, "/api/rh/agents/" + creerDossier(gestionnaire, comptabilite) + "/depart",
                    Map.of("date", "2027-01-31", "motif", "DEMISSION"));
            case "demander un congé pour soi" -> {
                long sien = creerDossier(gestionnaire, comptabilite);
                remplacer(gestionnaire, "/api/rh/agents/" + sien + "/compte", Map.of("utilisateurId", u.getId()));
                yield envoyer(u, "/api/rh/conges", Map.of("typeId", annuel, "dateDebut", "2027-03-01", "dateFin", "2027-03-02", "signature", "MotDePasse-2026"));
            }
            case "saisir un congé pour un agent sans compte" -> {
                long sansCompte = creerDossier(gestionnaire, comptabilite);
                Map<String, Object> m = new HashMap<>(Map.of("agentId", sansCompte, "typeId", annuel,
                        "dateDebut", "2027-03-01", "dateFin", "2027-03-02", "signature", "MotDePasse-2026"));
                Long piece = justificatif(u, sansCompte);
                if (piece != null) {
                    m.put("pieceJointeId", piece);
                }
                yield envoyer(u, "/api/rh/conges", m);
            }
            case "donner l'avis du supérieur immédiat" -> avis(u, demandeA("AVIS_SUPERIEUR"));
            case "donner l'avis du directeur" -> avis(u, demandeA("AVIS_DIRECTEUR"));
            case "donner l'avis du DGA" -> {
                // Étape désactivée par défaut depuis V6_12 : on la réactive le temps du cas.
                activerEtapeDga(true);
                try {
                    yield avis(u, demandeA("AVIS_DGA"));
                } finally {
                    activerEtapeDga(false);
                }
            }
            case "contrôler et approuver un congé (DRH)" -> avis(u, demandeA("CONTROLE_DRH"));
            case "décider d'un congé (DG)" -> avis(u, demandeA("DECISION_DG"));
            case "ajuster le droit à congé d'un agent" -> remplacer(u, "/api/rh/agents/" + dossier + "/soldes",
                    Map.of("typeId", annuel, "exercice", 2026, "joursAcquis", 18, "joursReport", 0));
            case "ajouter un jour férié" -> envoyer(u, "/api/rh/conges/jours-feries", Map.of(
                    "date", LocalDate.of(2100, 1, 1).plusDays(System.nanoTime() % 300000).toString(),
                    "libelle", "Jour chômé exceptionnel"));
            case "voir le calendrier des absences" -> mvc.perform(get("/api/rh/conges/calendrier")
                    .param("mois", "2027-01").with(en(u)));
            case "voir les intérims à organiser" -> mvc.perform(get("/api/rh/interims").with(en(u)));
            case "consulter la feuille de présence" -> mvc.perform(get("/api/rh/presences")
                    .param("date", "2026-12-07").with(en(u)));
            case "saisir les présences" -> remplacer(u, "/api/rh/presences", Map.of("date", "2026-12-07",
                    "lignes", List.of(Map.of("agentId", dossier, "statut", "PRESENT", "heureArrivee", "08:00"))));
            default -> throw new IllegalArgumentException("Action sans requête : " + action);
        };
    }

    private static Map<String, Object> sansMatricule(Map<String, Object> s) {
        s.remove("matricule");
        return s;
    }
}
