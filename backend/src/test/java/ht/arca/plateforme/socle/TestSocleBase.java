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
