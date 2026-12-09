package ht.arca.plateforme.agrement.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Lecture tolérante de la réponse de SYSADEC : plusieurs noms de champs acceptés. */
class SysadecClientTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void lesNomsDeChampsUsuelsSontReconnus() {
        CompagnieSysadec c = SysadecClient.lireCompagnie(json.readTree("""
                {"id": 12, "denomination": "Exemple S.A.", "nif": "000-111", "typeCompagnie": {"code": "COURTIER"},
                 "email": "contact@exemple.ht", "statut": "ACTIVE"}"""));
        assertThat(c.id()).isEqualTo("12");
        assertThat(c.raisonSociale()).isEqualTo("Exemple S.A.");
        assertThat(c.identifiantLegal()).isEqualTo("000-111");
        assertThat(c.type()).isEqualTo("COURTIER");
        assertThat(c.courriel()).isEqualTo("contact@exemple.ht");
        assertThat(c.active()).isTrue();

        CompagnieSysadec inactive = SysadecClient.lireCompagnie(json.readTree("""
                {"identifiant": "A1", "raisonSociale": "Autre", "actif": false}"""));
        assertThat(inactive.active()).isFalse();
    }
}
