package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ht.arca.plateforme.socle.domaine.Utilisateur;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;

/** Contraintes portées par la base : RG-02, RG-04, RG-07. */
class ModeleDonneesTest extends TestSocleBase {

    @Test
    void journalAuditEnAjoutSeul() {
        jdbc.sql("""
                INSERT INTO socle.journal_audit (identifiant_saisi, module, action, resume, resultat)
                VALUES ('test-rg07', 'SOCLE', 'CREATION', 'Ligne de test', 'SUCCES')""").update();

        assertThatThrownBy(() -> jdbc.sql("UPDATE socle.journal_audit SET resume = 'x' WHERE identifiant_saisi = 'test-rg07'")
                .update()).isInstanceOf(DataAccessException.class).rootCause().hasMessageContaining("ajout seul");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM socle.journal_audit WHERE identifiant_saisi = 'test-rg07'")
                .update()).isInstanceOf(DataAccessException.class).rootCause().hasMessageContaining("ajout seul");
        assertThatThrownBy(() -> jdbc.sql("TRUNCATE socle.journal_audit").update())
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void partitionsMensuellesPreparees() {
        Long partitions = jdbc.sql("""
                SELECT count(*) FROM pg_inherits i JOIN pg_class c ON c.oid = i.inhrelid
                WHERE i.inhparent = 'socle.journal_audit'::regclass AND c.relname <> 'journal_audit_defaut'""")
                .query(Long.class).single();
        assertThat(partitions).isGreaterThanOrEqualTo(4);
    }

    @Test
    void compteLocalSansMotDePasseRefuse() {
        Utilisateur u = new Utilisateur(identifiantUnique("sansmdp"), "Test", "Sans");
        assertThatThrownBy(() -> utilisateurs.saveAndFlush(u)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void compteAdAvecMotDePasseRefuse() {
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO socle.utilisateur (identifiant, source_auth, nom, prenom, mot_de_passe_hash, ad_guid)
                VALUES (?, 'AD', 'Test', 'Ad', 'x', gen_random_uuid())""")
                .param(identifiantUnique("ad")).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void memeRoleSurMemePorteeSansChevauchement() {
        Utilisateur u = creerUtilisateur(identifiantUnique("rg04"), "MotDePasse-2026", false);
        LocalDate j = LocalDate.of(2027, 1, 1);
        attribuer(u, "AUDITEUR_INTERNE", null, j, j.plusDays(30));

        assertThatThrownBy(() -> attribuer(u, "AUDITEUR_INTERNE", null, j.plusDays(10), null))
                .isInstanceOf(DataIntegrityViolationException.class);
        // Périodes successives ou autre portée : autorisé.
        attribuer(u, "AUDITEUR_INTERNE", null, j.plusDays(31), null);
        attribuer(u, "AUDITEUR_INTERNE", dg(), j, null);
    }

    @Test
    void identifiantUniqueSansTenirCompteDeLaCasse() {
        String id = identifiantUnique("double");
        creerUtilisateur(id, "MotDePasse-2026", false);
        assertThatThrownBy(() -> creerUtilisateur(id.toUpperCase(), "MotDePasse-2026", false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
