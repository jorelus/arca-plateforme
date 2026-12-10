package ht.arca.plateforme.socle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ht.arca.plateforme.socle.domaine.AttributionRole;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.socle.service.ComptesDemonstration;
import ht.arca.plateforme.socle.service.LancementComptesDemonstration;
import ht.arca.plateforme.socle.service.JournalAudit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;

/** Comptes de démonstration : un par rôle, profil demo seulement, mot de passe à changer. */
class ComptesDemonstrationTest extends TestSocleBase {

    private static final String MOT_DE_PASSE = "Demo-provisoire-2026";

    @Autowired JournalAudit audit;
    @Autowired TransactionTemplate transaction;

    private ComptesDemonstration chargeur(String profil, String motDePasse) {
        return new ComptesDemonstration(utilisateurs, directions, roles, attributions, encodeur, droits, audit,
                envAvec(profil), motDePasse);
    }

    private List<Utilisateur> comptesDemo() {
        return utilisateurs.findAll().stream().filter(u -> u.getIdentifiant().startsWith("demo.")).toList();
    }

    @Test
    void jamaisAvecUnProfilDeProductionNiSansMotDePasse() {
        // Les dépôts sont absents : le moindre accès à la base lèverait une erreur.
        assertThatCode(() -> new ComptesDemonstration(null, null, null, null, null, null, null,
                envAvec("demo", "prod"), MOT_DE_PASSE).run(null)).doesNotThrowAnyException();
        assertThatCode(() -> new ComptesDemonstration(null, null, null, null, null, null, null,
                envAvec("demo"), " ").run(null)).doesNotThrowAnyException();
    }

    @Test
    void unCompteParRoleAvecUnSeulRoleEtUnMotDePasseAChanger() {
        transaction.executeWithoutResult(s -> chargeur("demo", MOT_DE_PASSE).run(null));
        List<Utilisateur> comptes = comptesDemo();
        assertThat(comptes).extracting(Utilisateur::getIdentifiant).contains("demo.dg", "demo.auditeur",
                "demo.demandeur", "demo.chef", "demo.directeur", "demo.magasinier");

        for (Utilisateur u : comptes) {
            List<AttributionRole> roles = attributions.historique(u.getId());
            assertThat(roles).as(u.getIdentifiant()).hasSize(1);
            assertThat(roles.get(0).getRole().getCode()).as("aucun compte de démonstration n'est administrateur")
                    .isNotEqualTo("ADMIN_PLATEFORME");
        }
        Utilisateur dg = utilisateurs.trouverParIdentifiant("demo.dg").orElseThrow();
        assertThat(encodeur.matches(MOT_DE_PASSE, dg.getMotDePasseHash())).isTrue();
        assertThat(dg.isDoitChangerMotDePasse()).isTrue();
        Utilisateur magasinier = utilisateurs.trouverParIdentifiant("demo.magasinier").orElseThrow();
        assertThat(attributions.historique(magasinier.getId()).get(0).getDirection().getCode()).isEqualTo("DEMO-DA-LOG");
        assertThat(directions.findByCode("DEMO-DA").orElseThrow().getResponsableId())
                .isEqualTo(utilisateurs.trouverParIdentifiant("demo.directeur").orElseThrow().getId());

        // Le module servi figure dans le nom affiché et dans la fonction.
        assertThat(magasinier.getNomComplet()).isEqualTo("Gestionnaire de stock (démo Stock)");
        assertThat(magasinier.getFonction()).startsWith("Compte de démonstration – Stock : ");

        // Un compte créé avant cette mise à jour reçoit son module dans le nom...
        magasinier.setNom("Démo");
        utilisateurs.save(magasinier);
        // ... et un nouveau démarrage ne recrée rien, ni ne touche au mot de passe.
        int avant = comptes.size();
        transaction.executeWithoutResult(s -> chargeur("demo", "Autre-mot-de-passe-1").run(null));
        assertThat(comptesDemo()).hasSize(avant);
        Utilisateur relu = utilisateurs.trouverParIdentifiant("demo.magasinier").orElseThrow();
        assertThat(relu.getNom()).isEqualTo("(démo Stock)");
        assertThat(encodeur.matches(MOT_DE_PASSE, relu.getMotDePasseHash())).isTrue();
    }

    @Test
    void uneErreurNEmpechePasLaPlateformeDeDemarrer() {
        ComptesDemonstration enPanne = org.mockito.Mockito.mock(ComptesDemonstration.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("panne simulée")).when(enPanne).run(null);
        assertThatCode(() -> new LancementComptesDemonstration(enPanne).run(null)).doesNotThrowAnyException();
    }

    private static MockEnvironment envAvec(String... profils) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profils);
        return env;
    }
}
