package ht.arca.plateforme.rh;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.TestSocleBase;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.TypeDirection;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base des tests du module RH : une DRH (dont les gestionnaires couvrent toute l'ARCA), une
 * direction administrative avec un service, une autre direction pour le cloisonnement.
 */
public abstract class TestRhBase extends TestSocleBase {

    @Autowired protected JsonMapper json;

    protected Direction drh;
    protected Direction da;
    protected Direction comptabilite;
    protected Direction autreDirection;

    /**
     * Fixe la date des tests au 21 décembre 2026, 9 h en Haïti : leurs congés ont des dates écrites en dur, et un
     * congé ne commence pas dans le passé. L'horloge est remise à l'heure après chaque test.
     */
    protected void fixerLeJourDesConges() {
        horloge.regler(Instant.parse("2026-12-21T14:00:00Z"));
    }

    protected void organigramme() {
        drh = creerDirection("DRH", TypeDirection.DIRECTION, dg());
        da = creerDirection("DA", TypeDirection.DIRECTION, dg());
        comptabilite = creerDirection("SC", TypeDirection.SERVICE, da);
        autreDirection = creerDirection("DJ", TypeDirection.DIRECTION, dg());
    }

    protected Utilisateur agent(String prefixe, Direction rattachement) {
        Utilisateur u = creerUtilisateur(identifiantUnique(prefixe), "MotDePasse-2026", false);
        u.setDirection(rattachement);
        return utilisateurs.save(u);
    }

    /** Agent qui a le rôle donné ; portée vide = toute l'ARCA. */
    protected Utilisateur avecRole(String prefixe, String role, Direction portee) {
        Utilisateur u = agent(prefixe, portee == null ? drh : portee);
        attribuer(u, role, portee, LocalDate.now(horloge).minusDays(1), null);
        return u;
    }

    protected ResultActions envoyer(Utilisateur u, String url, Object corps) throws Exception {
        return mvc.perform(post(url).with(en(u)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
    }

    protected ResultActions remplacer(Utilisateur u, String url, Object corps) throws Exception {
        return mvc.perform(put(url).with(en(u)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
    }

    protected static String matricule() {
        return "M-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    protected Map<String, Object> saisieAgent(Direction affectation) {
        Map<String, Object> m = new HashMap<>();
        m.put("matricule", matricule());
        m.put("nom", "Pierre");
        m.put("prenom", "Marie");
        m.put("sexe", "F");
        m.put("dateNaissance", "1985-04-12");
        m.put("nif", "001-234-567-8");
        m.put("telephone", "+509 3700 0000");
        m.put("poste", "Comptable");
        m.put("directionId", affectation.getId());
        m.put("statutEmploi", "FONCTIONNAIRE");
        m.put("dateEntree", "2024-10-01");
        return m;
    }

    /** Crée un dossier par l'API et renvoie son identifiant. */
    protected long creerDossier(Utilisateur gestionnaire, Direction affectation) throws Exception {
        String r = envoyer(gestionnaire, "/api/rh/agents", saisieAgent(affectation))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.agent.id")).longValue();
    }

    /**
     * Dépose le formulaire signé d'une demande de congé pour un agent ; {@code null} si l'utilisateur
     * n'en a pas le droit (la demande elle-même sera alors refusée).
     */
    protected Long justificatif(Utilisateur u, long agentId) throws Exception {
        var r = mvc.perform(multipart("/api/rh/conges/justificatifs").param("agentId", String.valueOf(agentId))
                .file(new MockMultipartFile("fichier", "formulaire.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                .with(en(u)).with(csrf())).andReturn().getResponse();
        return r.getStatus() == 201 ? ((Number) JsonPath.read(r.getContentAsString(), "$.id")).longValue() : null;
    }

    /** Cadre de signature, vide ou avec un trait. */
    public static String dessin(boolean trait) throws IOException {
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

    /** Congé du DG déjà accordé, pendant lequel une personne extérieure à l'ARCA le remplace ; le seul en cours de la base. */
    protected void interimaireExterieur(Utilisateur gestionnaire, LocalDate du, LocalDate reprise) throws Exception {
        jdbc.sql("UPDATE rh.interim SET etat = 'TERMINE' WHERE exterieur_nom IS NOT NULL").update();
        jdbc.sql("""
                WITH conge AS (
                    INSERT INTO rh.demande_conge (agent_id, type_conge_id, date_debut, date_fin, date_reprise, jours_ouvrables,
                        exercice, direction_id, statut, saisie_par, soumise_le)
                    SELECT a.id, t.id, :du, CAST(:reprise AS date) - 1, :reprise, 3, 2026, a.direction_id, 'ACCORDEE', :par, now()
                    FROM rh.agent a, rh.type_conge t WHERE a.id = :agent AND t.code = 'ANNUEL' RETURNING id)
                INSERT INTO rh.interim (demande_conge_id, etat, exterieur_nom, exterieur_fonction, decide_par, decide_le)
                SELECT id, 'ACTIF', 'Paul Michel', 'Directeur général du Trésor, MEF', :par, now() FROM conge""")
                .param("du", du).param("reprise", reprise).param("par", gestionnaire.getId())
                .param("agent", creerDossier(gestionnaire, da)).update();
    }

    /** Enregistre une décision signée sur papier ; {@code champs} : accorder, motif, signeeLe… */
    protected ResultActions decisionPapier(Utilisateur u, String url, boolean avecDocument, Map<String, String> champs) throws Exception {
        var requete = multipart(url + "/decision-papier");
        if (avecDocument) {
            requete.file(new MockMultipartFile("fichier", "decision signée.pdf", "application/pdf", "%PDF-1.4".getBytes()));
        }
        champs.forEach(requete::param);
        return mvc.perform(requete.with(en(u)).with(csrf()));
    }

    protected long consultations(long agentId) {
        return jdbc.sql("""
                SELECT count(*) FROM socle.journal_audit
                WHERE action = 'CONSULTATION_SENSIBLE' AND entite_type = 'agent' AND entite_id = ?""")
                .params(String.valueOf(agentId)).query(Long.class).single();
    }
}
