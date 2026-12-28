package ht.arca.plateforme.vehicules;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.patrimoine.TestPatrimoineBase;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Base des tests du module Véhicules : le parc relève du service logistique de la direction
 * administrative, dont le directeur voit tout et valide en dernier ; une autre direction fait des demandes.
 */
abstract class TestVehiculesBase extends TestPatrimoineBase {

    static final ZoneId HAITI = ZoneId.of("America/Port-au-Prince");

    /** Ces tests ne se connectent pas par mot de passe : un seul calcul d'empreinte (lent) suffit. */
    private static String empreinte;

    protected Utilisateur parc;
    protected Utilisateur directeurDa;
    protected Utilisateur directeurDj;
    protected Utilisateur adjointDj;
    protected Utilisateur chef;
    protected Utilisateur rh;

    @Override
    protected Utilisateur creerUtilisateur(String identifiant, String motDePasse, boolean provisoire) {
        if (empreinte == null) {
            empreinte = encodeur.encode(motDePasse);
        }
        Utilisateur u = new Utilisateur(identifiant, "Testeur", "Jean");
        u.setDirection(dg());
        u.setMotDePasseHash(empreinte);
        u.setDoitChangerMotDePasse(provisoire);
        return utilisateurs.save(u);
    }

    protected void organigrammeVehicules() {
        organigrammePatrimoine();
        parc = avecRole("parc", "GESTIONNAIRE_PARC", logistique);
        directeurDa = avecRole("dda", "DIRECTEUR", da);
        directeurDj = avecRole("ddj", "DIRECTEUR", autreDirection);
        adjointDj = avecRole("adj", "DIRECTEUR_ADJOINT", autreDirection);
        chef = avecRole("chef", "CHEF_SERVICE", autreDirection);
        rh = avecRole("rh", "DIRECTEUR_RH", null);
        rattacherLeParc(logistique.getId());
    }

    private Long receptionnaire;

    /** Le parc est unique : chaque test le rattache à son propre service logistique. */
    protected void rattacherLeParc(Long service) {
        // Le parc est unique et la base de test est gardée : les demandes des tests précédents rempliraient les listes.
        jdbc.sql("UPDATE vehicules.demande_vehicule SET statut = 'ANNULEE' WHERE statut NOT IN ('CLOTUREE', 'REFUSEE', 'ANNULEE')")
                .update();
        jdbc.sql("UPDATE vehicules.parametres SET service_gestionnaire_id = ?, rappel_km = 500, rappel_jours = 14, echeance_jours = 30, "
                        + "reparation_limite_logistique = NULL, reparation_limite_dab = NULL, "
                        + "reserve_ecart_pourcent = 1, reserve_ecart_gallons = 5")
                .params(service).update();
    }

    protected Map<String, Object> saisieVehicule(int kilometrage) {
        Map<String, Object> m = new HashMap<>();
        m.put("immatriculation", "T" + UUID.randomUUID().toString().substring(0, 8));
        m.put("type", "TOUT_TERRAIN");
        m.put("marque", "Toyota");
        m.put("modele", "Land Cruiser");
        m.put("annee", 2022);
        m.put("carburant", "DIESEL");
        m.put("places", 5);
        m.put("kilometrage", kilometrage);
        m.put("modeAcquisition", "ACHAT");
        m.put("dateReception", aujourdhui().toString());
        m.put("etatReception", "NEUF");
        m.put("recuParId", receptionnaire());
        return m;
    }

    /** Agent en activité qui reçoit les véhicules, le même pour tout un test. */
    private long receptionnaire() {
        if (receptionnaire == null) {
            try {
                receptionnaire = creerDossier(rh, logistique);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        return receptionnaire;
    }

    protected long creerVehicule(int kilometrage) throws Exception {
        return id(envoyer(parc, "/api/vehicules/parc", saisieVehicule(kilometrage)).andExpect(status().isCreated()), "$.id");
    }

    /** Heure d'Haïti, à la minute, comme un champ de formulaire. */
    protected String dans(Duration duree) {
        return LocalDateTime.ofInstant(horloge.instant().plus(duree), HAITI).truncatedTo(ChronoUnit.MINUTES).toString();
    }

    protected LocalDate aujourdhui() {
        return LocalDate.ofInstant(horloge.instant(), HAITI);
    }

    protected Map<String, Object> saisieDemande(Duration depart, Duration retour) {
        Map<String, Object> m = new HashMap<>();
        m.put("motif", "Contrôle d'une compagnie");
        m.put("destination", "Cap-Haïtien");
        m.put("depart", dans(depart));
        m.put("retour", dans(retour));
        m.put("passagers", 3);
        m.put("avecChauffeur", false);
        return m;
    }

    protected long demander(Utilisateur u, Duration depart, Duration retour) throws Exception {
        return id(envoyer(u, "/api/vehicules/demandes", saisieDemande(depart, retour)).andExpect(status().isCreated()), "$.demande.id");
    }

    /** Demande d'un directeur (validée d'office pour sa direction), puis validation finale. */
    protected long demandeValidee(Duration depart, Duration retour) throws Exception {
        long d = demander(directeurDj, depart, retour);
        envoyer(directeurDa, "/api/vehicules/demandes/" + d + "/validation", Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.demande.statut").value("VALIDEE"));
        return d;
    }

    protected ResultActions attribuer(long demande, long vehicule, Long conducteur) throws Exception {
        Map<String, Object> m = new HashMap<>();
        m.put("vehiculeId", vehicule);
        m.put("conducteurId", conducteur);
        return envoyer(parc, "/api/vehicules/demandes/" + demande + "/attribution", m);
    }

    /** Réparation demandée par la logistique, accordée par le directeur administratif et commencée. */
    protected String auGarage(long vehicule, Map<String, Object> demande, String travaux) throws Exception {
        String d = "/api/vehicules/reparations/" + id(envoyer(parc, "/api/vehicules/parc/" + vehicule + "/reparations", demande)
                .andExpect(status().isCreated()), "$.id");
        remplacer(parc, d + "/devis", Map.of("garage", "Garage Central", "travaux", travaux, "devis", 50_000)).andExpect(status().isOk());
        envoyer(directeurDa, d + "/validation", Map.of()).andExpect(status().isOk());
        envoyer(parc, d + "/garage", Map.of()).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("EN_REPARATION"));
        return d;
    }

    /** Dossier RH relié à un compte : un chauffeur qui peut se connecter. */
    protected long dossierDe(Utilisateur u) throws Exception {
        long dossier = creerDossier(rh, logistique);
        jdbc.sql("UPDATE rh.agent SET utilisateur_id = ? WHERE id = ?").params(u.getId(), dossier).update();
        return dossier;
    }

    protected ResultActions supprimer(Utilisateur u, String url) throws Exception {
        return mvc.perform(delete(url).with(en(u)).with(csrf()));
    }

    /** Cadre de signature, vide ou avec un trait. */
    protected static String dessin(boolean trait) throws IOException {
        BufferedImage image = new BufferedImage(60, 20, BufferedImage.TYPE_INT_ARGB);
        if (trait) {
            for (int x = 5; x < 50; x++) {
                image.setRGB(x, 10, 0xFF102030);
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(image, "png", png);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png.toByteArray());
    }

    protected ResultActions refuse(ResultActions r, String code) throws Exception {
        return r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));
    }

    protected static long id(ResultActions r, String chemin) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), chemin)).longValue();
    }

    protected long notifications(Utilisateur u, String type) {
        return jdbc.sql("SELECT count(*) FROM socle.notification WHERE destinataire_id = ? AND type = ?")
                .params(u.getId(), type).query(Long.class).single();
    }
}
