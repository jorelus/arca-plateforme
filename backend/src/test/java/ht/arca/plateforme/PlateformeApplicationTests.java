package ht.arca.plateforme;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Vérifie que l'application démarre et répond. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlateformeApplicationTests {

    @Autowired
    MockMvc mvc;

    @Test
    void etatDeSanteEstPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void toutLeResteEstRefuseSansAuthentification() throws Exception {
        mvc.perform(get("/api/quelque-chose")).andExpect(status().is4xxClientError());
    }
}
