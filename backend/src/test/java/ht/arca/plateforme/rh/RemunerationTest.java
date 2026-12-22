package ht.arca.plateforme.rh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

/** Salaire, carte de débit et primes au dossier du personnel (Orelus, 22 déc.). */
class RemunerationTest extends TestRhBase {

    static final String CARTE = "4000123412341234";

    Utilisateur gestionnaire, drh;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_RH", null);
        drh = avecRole("drh", "DIRECTEUR_RH", null);
    }

    private static Map<String, Object> prime(String libelle, Object montant, String periodicite) {
        Map<String, Object> p = new HashMap<>();
        p.put("libelle", libelle);
        p.put("montant", montant);
        p.put("periodicite", periodicite);
        return p;
    }

    private Map<String, Object> saisieRemuneree() {
        Map<String, Object> s = saisieAgent(comptabilite);
        s.put("salaireMensuel", 45000);
        s.put("carteNumero", "4000 1234 1234 1234");
        s.put("carteBanqueCode", "UNIBANK");
        s.put("carteMontant", 7500.5);
        s.put("primes", List.of(prime("Responsabilité", 5000, "MENSUELLE"), prime("Fin d'année", 45000, "ANNUELLE")));
        return s;
    }

    private long creer(Map<String, Object> s) throws Exception {
        String r = envoyer(drh, "/api/rh/agents", s).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.agent.id")).longValue();
    }

    @Test
    void le_dossier_garde_le_salaire_la_carte_et_les_primes() throws Exception {
        long id = creer(saisieRemuneree());
        mvc.perform(get("/api/rh/agents/" + id).with(en(drh))).andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.salaireMensuel").value(45000.0))
                .andExpect(jsonPath("$.agent.carteNumero").value(CARTE))
                .andExpect(jsonPath("$.agent.carteBanque").value("Unibank"))
                .andExpect(jsonPath("$.agent.carteMontant").value(7500.5))
                .andExpect(jsonPath("$.agent.primes.length()").value(2))
                .andExpect(jsonPath("$.agent.primes[0].libelle").value("Responsabilité"))
                .andExpect(jsonPath("$.agent.primes[1].periodicite").value("ANNUELLE"));
        // Une action qui ne touche pas aux primes les renvoie aussi (compte relié).
        remplacer(drh, "/api/rh/agents/" + id + "/compte", Map.of("utilisateurId", agent("lui", comptabilite).getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.agent.primes.length()").value(2));
    }

    @Test
    void seuls_l_agent_et_la_rh_les_voient() throws Exception {
        long id = creer(saisieRemuneree());
        Utilisateur lui = agent("lui", comptabilite);
        remplacer(drh, "/api/rh/agents/" + id + "/compte", Map.of("utilisateurId", lui.getId()));
        mvc.perform(get("/api/rh/mon-dossier").with(en(lui))).andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.salaireMensuel").value(45000.0))
                .andExpect(jsonPath("$.agent.primes.length()").value(2));
        for (String role : List.of("ADMIN_PLATEFORME", "DIRECTION_GENERALE", "AUDITEUR_INTERNE", "DIRECTEUR")) {
            mvc.perform(get("/api/rh/agents/" + id).with(en(avecRole("autre", role, null))))
                    .andExpect(status().isNotFound());
        }
    }

    /** « Voir comme cet agent » ouvre son dossier à l'administrateur, mais pas sa rémunération. */
    @Test
    void l_apercu_de_l_administrateur_masque_la_remuneration() throws Exception {
        long id = creer(saisieRemuneree());
        Utilisateur lui = agent("lui", comptabilite);
        remplacer(drh, "/api/rh/agents/" + id + "/compte", Map.of("utilisateurId", lui.getId()));
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/utilisateurs/" + lui.getId() + "/apercu").session(session)
                .with(en(administrateur())).with(csrf())).andExpect(status().is2xxSuccessful());
        mvc.perform(get("/api/rh/mon-dossier").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.nom").value("Pierre"))
                .andExpect(jsonPath("$.remunerationMasquee").value(true))
                .andExpect(jsonPath("$.agent.salaireMensuel").doesNotExist())
                .andExpect(jsonPath("$.agent.carteNumero").doesNotExist())
                .andExpect(jsonPath("$.agent.primes.length()").value(0));
    }

    @Test
    void le_numero_de_carte_est_chiffre_en_base_et_le_journal_ne_garde_aucune_valeur() throws Exception {
        long id = creer(saisieRemuneree());
        assertThat(jdbc.sql("SELECT carte_numero_chiffre FROM rh.agent WHERE id = ?").param(id)
                .query(String.class).single()).doesNotContain("1234123412").hasSizeGreaterThan(30);

        Map<String, Object> s = saisieRemuneree();
        s.remove("matricule");
        s.put("salaireMensuel", 61234);
        s.put("primes", List.of());
        remplacer(drh, "/api/rh/agents/" + id, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.agent.primes.length()").value(0));
        String journal = String.join("\n", jdbc.sql("""
                SELECT coalesce(valeurs_avant::text, '') || coalesce(valeurs_apres::text, '') FROM socle.journal_audit
                WHERE entite_type = 'agent' AND entite_id = ?""").param(String.valueOf(id)).query(String.class).list());
        assertThat(journal).contains("salaire_mensuel", "primes").doesNotContain("61234", CARTE, "carte_numero");
    }

    @Test
    void les_montants_et_la_carte_sont_controles() throws Exception {
        Map<String, Object> cas = new HashMap<>();
        cas.put("SALAIRE_INVALIDE", Map.of("salaireMensuel", -1));
        cas.put("CARTE_MONTANT_INVALIDE", Map.of("carteMontant", -1));
        cas.put("CARTE_INVALIDE", Map.of("carteNumero", "1234"));
        cas.put("BANQUE_INCONNUE", Map.of("carteBanqueCode", "INCONNUE"));
        cas.put("PRIME_INCOMPLETE", Map.of("primes", List.of(prime(" ", 100, "MENSUELLE"))));
        cas.put("PRIME_INVALIDE", Map.of("primes", List.of(prime("Transport", 0, "MENSUELLE"))));
        for (var c : cas.entrySet()) {
            Map<String, Object> s = saisieAgent(comptabilite);
            ((Map<?, ?>) c.getValue()).forEach((k, v) -> s.put((String) k, v));
            envoyer(drh, "/api/rh/agents", s).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value(c.getKey()));
        }
    }

    @Test
    void le_gestionnaire_demande_et_seuls_les_vrais_changements_apparaissent() throws Exception {
        long id = creer(saisieRemuneree());
        Map<String, Object> s = saisieRemuneree();
        s.remove("matricule");
        s.put("matricule", JsonPath.read(mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andReturn().getResponse().getContentAsString(), "$.agent.matricule"));
        String url = "/api/rh/agents/" + id + "/demandes-modification";
        // Mêmes valeurs, écrites autrement (45000 et 45000.00) : rien ne change.
        envoyer(gestionnaire, url, Map.of("saisie", s)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.changements.length()").value(0));

        s.put("carteNumero", "4000 1234 1234 9876");
        List<Object> primes = new ArrayList<>((List<?>) s.get("primes"));
        primes.add(prime("Transport", 2500, "MENSUELLE"));
        s.put("primes", primes);
        envoyer(gestionnaire, url, Map.of("saisie", s)).andExpect(status().isCreated());
        String r = mvc.perform(get(url).with(en(drh))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].changements.length()").value(2))
                .andExpect(jsonPath("$[0].changements[?(@.champ == 'carteNumero')].demande").value("•••• 9876"))
                .andReturn().getResponse().getContentAsString();
        long demande = ((Number) JsonPath.read(r, "$[0].id")).longValue();
        assertThat(jdbc.sql("SELECT contenu::text FROM rh.demande_modification WHERE id = ?").param(demande)
                .query(String.class).single()).doesNotContain("9876\"");

        envoyer(drh, "/api/rh/demandes-modification/" + demande + "/decision", Map.of("accepter", true))
                .andExpect(jsonPath("$.statut").value("ACCEPTEE"));
        mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andExpect(jsonPath("$.agent.carteNumero").value("4000123412349876"))
                .andExpect(jsonPath("$.agent.primes.length()").value(3));
    }

    @Test
    void une_demande_anterieure_au_salaire_ne_l_efface_pas() throws Exception {
        long id = creer(saisieRemuneree());
        Map<String, Object> s = saisieRemuneree();
        s.remove("matricule");
        s.put("poste", "Chef comptable");
        String r = envoyer(gestionnaire, "/api/rh/agents/" + id + "/demandes-modification", Map.of("saisie", s))
                .andReturn().getResponse().getContentAsString();
        long demande = ((Number) JsonPath.read(r, "$.id")).longValue();
        jdbc.sql("""
                UPDATE rh.demande_modification
                SET contenu = contenu - 'salaireMensuel' - 'primes' - 'carteNumero' - 'carteMontant' WHERE id = ?""")
                .param(demande).update();
        envoyer(drh, "/api/rh/demandes-modification/" + demande + "/decision", Map.of("accepter", true))
                .andExpect(status().isOk());
        mvc.perform(get("/api/rh/agents/" + id).with(en(drh)))
                .andExpect(jsonPath("$.agent.poste").value("Chef comptable"))
                .andExpect(jsonPath("$.agent.salaireMensuel").value(45000.0))
                .andExpect(jsonPath("$.agent.carteNumero").value(CARTE))
                .andExpect(jsonPath("$.agent.primes.length()").value(2));
    }
}
