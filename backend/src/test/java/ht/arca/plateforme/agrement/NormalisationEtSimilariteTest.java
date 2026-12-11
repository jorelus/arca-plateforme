package ht.arca.plateforme.agrement;

import static org.assertj.core.api.Assertions.assertThat;

import ht.arca.plateforme.agrement.service.ChampsCertificat;
import ht.arca.plateforme.agrement.service.NormalisationNom;
import ht.arca.plateforme.agrement.service.NumerotationCertificats;
import ht.arca.plateforme.agrement.service.Similarite;
import ht.arca.plateforme.commun.erreur.ErreurMetier;
import org.assertj.core.api.Assertions;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** D-27 : comparaison des noms sans accents, ponctuation ni formes juridiques. */
class NormalisationEtSimilariteTest {

    @Test
    void lesAccentsLaPonctuationEtLesFormesJuridiquesSontIgnores() {
        assertThat(NormalisationNom.normaliser("Société Générale d'Assurances, S.A."))
                .isEqualTo("SOCIETE GENERALE D ASSURANCES");
        assertThat(NormalisationNom.normaliser("SOCIETE GENERALE D'ASSURANCES SA"))
                .isEqualTo("SOCIETE GENERALE D ASSURANCES");
        assertThat(NormalisationNom.normaliser("  Alliance   Assurances SARL "))
                .isEqualTo("ALLIANCE ASSURANCES");
        assertThat(NormalisationNom.normaliser("Dupont & Cie")).isEqualTo("DUPONT");
        assertThat(NormalisationNom.normaliser("Dupont et Compagnie")).isEqualTo("DUPONT");
        assertThat(NormalisationNom.normaliser("L'Étoile Société Anonyme")).isEqualTo("L ETOILE");
    }

    @Test
    void lesMotsQuiRessemblentAUneFormeNeSontPasRetiresDansUnMot() {
        assertThat(NormalisationNom.normaliser("Sagesse Assurances")).isEqualTo("SAGESSE ASSURANCES");
        assertThat(NormalisationNom.normaliser("SA")).isEqualTo("SA");
    }

    @Test
    void laRessemblanceVaDeZeroAUn() {
        assertThat(Similarite.entre("ALLIANCE ASSURANCES", "ALLIANCE ASSURANCES")).isEqualTo(1.0);
        assertThat(Similarite.entre("ALLIANCE ASSURANCES", "ALLIANCES ASSURANCE")).isGreaterThan(0.6);
        assertThat(Similarite.entre("ALLIANCE ASSURANCES", "NATIONALE DE REASSURANCE")).isLessThan(0.4);
        assertThat(Similarite.entre("", "ALLIANCE")).isZero();
    }

    @Test
    void leNumeroSuitLeFormatParametre() {
        assertThat(NumerotationCertificats.formater("{AAAA}-{NNNN}", 2027, 42)).isEqualTo("2027-0042");
        assertThat(NumerotationCertificats.formater("ARCA/{AA}/{NNN}", 2027, 7)).isEqualTo("ARCA/27/007");
        Assertions.assertThatThrownBy(() -> NumerotationCertificats.verifierFormat("{NNNN}"))
                .isInstanceOf(ErreurMetier.class);
        Assertions.assertThatThrownBy(() -> NumerotationCertificats.verifierFormat("{AAAA}-{NN}-{NN}"))
                .isInstanceOf(ErreurMetier.class);
    }

    @Test
    void unPassageEntreCrochetsDisparaitSiUnDeSesChampsEstVide() {
        String texte = "{raison_sociale}[ ({sigle})][, représentée par {representant}], agréée.";
        Map<String, String> valeurs = new HashMap<>(Map.of("raison_sociale", "Alliance", "sigle", "AA"));
        valeurs.put("representant", null);
        assertThat(ChampsCertificat.remplir(texte, valeurs)).isEqualTo("Alliance (AA), agréée.");
        valeurs.put("representant", "Jean Pierre");
        assertThat(ChampsCertificat.remplir(texte, valeurs)).isEqualTo("Alliance (AA), représentée par Jean Pierre, agréée.");
        assertThat(ChampsCertificat.inconnus("[ {sigl}]")).containsExactly("sigl");
    }
}
