package pe.agroconecta.usuario;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContactoAdministradorIntegracionTest {

    @Autowired private MockMvc mvc;

    @Test
    void laPantallaDeIngresoOfreceContactarAlAdministradorPorWhatsapp() throws Exception {
        mvc.perform(get("/pages/usuario/ingresar.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"contacto-admin\"")))
                .andExpect(content().string(containsString("rel=\"noopener\"")));
        mvc.perform(get("/js/usuario/ingresar.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("https://wa.me/")));
    }
}
