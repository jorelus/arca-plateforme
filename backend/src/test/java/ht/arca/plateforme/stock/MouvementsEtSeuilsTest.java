package ht.arca.plateforme.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ht.arca.plateforme.commun.erreur.ErreurMetier;
import ht.arca.plateforme.socle.domaine.Utilisateur;
import ht.arca.plateforme.stock.domaine.Article;
import ht.arca.plateforme.stock.domaine.Magasin;
import ht.arca.plateforme.stock.domaine.TypeMouvement;
import ht.arca.plateforme.stock.service.MouvementsStock;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** RG-14 (jamais de stock négatif) et STK-04 (alerte de seuil au gestionnaire du magasin). */
class MouvementsEtSeuilsTest extends TestStockBase {

    @Autowired MouvementsStock mouvements;
    @Autowired TransactionTemplate transaction;

    Utilisateur gestionnaire;
    Magasin magasin;

    @BeforeEach
    void preparer() {
        organigramme();
        gestionnaire = avecRole("gest", "GESTIONNAIRE_STOCK", logistique);
        magasin = magasin(logistique);
    }

    private void sortir(Article a, int quantite) {
        transaction.executeWithoutResult(t -> mouvements.appliquer(magasin, articles.findById(a.getId()).orElseThrow(),
                TypeMouvement.SORTIE, -quantite, m -> m.setDirectionBeneficiaireId(logistique.getId())));
    }

    @Test
    void uneSortieNeRendJamaisLeStockNegatif() throws Exception {
        Article a = article(0);
        entrer(gestionnaire, magasin, a, 3);
        assertThatThrownBy(() -> sortir(a, 4))
                .isInstanceOf(ErreurMetier.class)
                .hasMessageContaining("Stock insuffisant")
                .hasMessageContaining("3 boîte disponible(s), 4 demandé(s)");
        assertThat(quantite(magasin, a)).isEqualTo(3);
        sortir(a, 3);
        assertThat(quantite(magasin, a)).isZero();
    }

    @Test
    void leGestionnaireEstPrevenuQuandLArticleAtteintSonSeuilUneSeuleFois() throws Exception {
        Article a = article(5);
        Utilisateur autreGestionnaire = avecRole("gest-dj", "GESTIONNAIRE_STOCK", autreDirection);
        Utilisateur auditeur = creerUtilisateur(identifiantUnique("audit"), "MotDePasse-2026", false);
        attribuer(auditeur, "AUDITEUR_INTERNE", null, LocalDate.now().minusDays(1), null);
        entrer(gestionnaire, magasin, a, 10);

        sortir(a, 4);   // 6 : au-dessus du seuil
        assertThat(notificationsRecues(gestionnaire, "SEUIL_STOCK")).isZero();
        sortir(a, 1);   // 5 : seuil atteint
        assertThat(notificationsRecues(gestionnaire, "SEUIL_STOCK")).isEqualTo(1);
        sortir(a, 2);   // 3 : déjà sous le seuil, pas de nouvelle alerte
        assertThat(notificationsRecues(gestionnaire, "SEUIL_STOCK")).isEqualTo(1);

        // Ni le gestionnaire d'un autre service ni un rôle de consultation ne sont dérangés.
        assertThat(notificationsRecues(autreGestionnaire, "SEUIL_STOCK")).isZero();
        assertThat(notificationsRecues(auditeur, "SEUIL_STOCK")).isZero();

        entrer(gestionnaire, magasin, a, 10);  // 13 : réapprovisionné
        sortir(a, 9);   // 4 : de nouveau sous le seuil, nouvelle alerte
        assertThat(notificationsRecues(gestionnaire, "SEUIL_STOCK")).isEqualTo(2);
    }

    @Test
    void unArticleSansSeuilNAlerteJamais() throws Exception {
        Article a = article(0);
        entrer(gestionnaire, magasin, a, 2);
        sortir(a, 2);
        assertThat(notificationsRecues(gestionnaire, "SEUIL_STOCK")).isZero();
    }
}
