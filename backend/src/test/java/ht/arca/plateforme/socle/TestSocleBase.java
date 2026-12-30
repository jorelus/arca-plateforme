package ht.arca.plateforme.socle;

import ht.arca.plateforme.socle.depot.AttributionRoleDepot;
import ht.arca.plateforme.socle.depot.DirectionDepot;
import ht.arca.plateforme.socle.depot.RoleDepot;
import ht.arca.plateforme.socle.depot.UtilisateurDepot;
import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Direction;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base des tests d'intégration du socle, sur une vraie base PostgreSQL.
 * Chaque test crée ses propres comptes avec un identifiant unique : le journal d'audit,
 * en ajout seul, ne peut pas être vidé entre deux tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSocleBase.Config.class)
public abstract class TestSocleBase {

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        HorlogeReglable horlogeReglable() {
            return new HorlogeReglable();
        }
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcClient jdbc;
    @Autowired protected HorlogeReglable horloge;
    @Autowired protected UtilisateurDepot utilisateurs;
    @Autowired protected DirectionDepot directions;
    @Autowired protected RoleDepot roles;
    @Autowired protected AttributionRoleDepot attributions;
    @Autowired protected PasswordEncoder encodeur;

    @AfterEach
    void remettreLHorloge() {
        horloge.reinitialiser();
    }

    /** La base sert à toutes les classes de test : une délégation de signature ne doit pas déborder sur la suivante. */
    @AfterEach
    protected void retirerLaSignatureDuDga() {
        jdbc.sql("DELETE FROM socle.delegation_signature").update();
    }

    /** Le DG délègue sa signature au DGA, d'hier à deux ans d'ici ; sans cela, le DGA ne décide rien. */
    protected void deleguerLaSignature(Utilisateur dg, Utilisateur dga, String... affaires) {
        LocalDate jour = LocalDate.now(horloge);
        for (String affaire : affaires) {
            jdbc.sql("""
                    INSERT INTO socle.delegation_signature (permission_id, beneficiaire_id, date_debut, date_fin, absence, publication,
                        accordee_par, accordee_le)
                    SELECT id, :dga, :debut, :fin, 'Mission', 'Le Moniteur n° 1', :dg, now() FROM socle.permission WHERE code = :code""")
                    .param("dga", dga.getId()).param("debut", jour.minusDays(1)).param("fin", jour.plusYears(2))
                    .param("dg", dg.getId()).param("code", affaire).update();
        }
    }

    protected static String identifiantUnique(String prefixe) {
        return prefixe + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected Direction dg() {
        return directions.findByCode("DG").orElseThrow();
    }

    /** Compte LOCAL actif, avec un mot de passe déjà personnel (pas provisoire). */
    protected Utilisateur creerUtilisateur(String identifiant, String motDePasse, boolean provisoire) {
        Utilisateur u = new Utilisateur(identifiant, "Testeur", "Jean");
        u.setDirection(dg());
        u.setMotDePasseHash(encodeur.encode(motDePasse));
        u.setDoitChangerMotDePasse(provisoire);
        return utilisateurs.save(u);
    }

    /** Dossier du personnel relié à ce compte : la porte d'entrée d'un agent (rôle, responsabilité). */
    protected Utilisateur avecDossier(Utilisateur u) {
        insererDossier(u.getNom(), u.getPrenom(), u.getDirection(), u.getId());
        return u;
    }

    /** Dossier d'un agent qui n'a pas encore de compte. */
    protected long dossierSansCompte(String nom, String prenom, Direction affectation) {
        return insererDossier(nom, prenom, affectation, null);
    }

    private long insererDossier(String nom, String prenom, Direction affectation, Long utilisateurId) {
        return jdbc.sql("""
                INSERT INTO rh.agent (matricule, nom, prenom, poste, direction_id, statut_emploi, date_entree, utilisateur_id)
                VALUES (:matricule, :nom, :prenom, 'Comptable', :direction, 'FONCTIONNAIRE', DATE '2024-10-01', :compte)
                RETURNING id""")
                .param("matricule", "T-" + UUID.randomUUID().toString().substring(0, 12))
                .param("nom", nom).param("prenom", prenom)
                .param("direction", affectation.getId()).param("compte", utilisateurId, java.sql.Types.BIGINT)
                .query(Long.class).single();
    }

    protected AttributionRole attribuer(Utilisateur u, String codeRole, Direction direction,
                                        LocalDate debut, LocalDate fin) {
        AttributionRole a = new AttributionRole(u, roles.findByCode(codeRole).orElseThrow(), direction, debut);
        a.setDateFin(fin);
        return attributions.save(a);
    }

    @Autowired protected ht.arca.plateforme.socle.service.DroitsService droits;

    /** Authentification de test pour MockMvc : l'utilisateur avec ses droits réels du jour. */
    protected org.springframework.test.web.servlet.request.RequestPostProcessor en(Utilisateur u) {
        Utilisateur recharge = utilisateurs.findById(u.getId()).orElseThrow();
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .authentication(ht.arca.plateforme.socle.securite.Authentifications.pour(droits.charger(recharge)));
    }

    /** Administrateur de la plateforme, valable pour toute l'ARCA. */
    protected Utilisateur administrateur() {
        Utilisateur u = creerUtilisateur(identifiantUnique("admin"), "MotDePasse-2026", false);
        attribuer(u, "ADMIN_PLATEFORME", null, LocalDate.now().minusDays(1), null);
        return u;
    }

    protected Direction creerDirection(String prefixe, ht.arca.plateforme.socle.domaine.TypeDirection type, Direction parent) {
        String code = (prefixe + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10)).toUpperCase();
        return directions.save(new Direction(code, "Unité " + code, type, parent));
    }

    protected long compterAudit(String identifiant, String action, String resultat) {
        return jdbc.sql("""
                SELECT count(*) FROM socle.journal_audit
                WHERE identifiant_saisi = ? AND action = ? AND resultat = ?""")
                .params(identifiant, action, resultat).query(Long.class).single();
    }
}
