package pe.agroconecta.compartido.monitoreo;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MonitoreoIntegracionTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;

    private String tokenAdmin;

    @BeforeEach
    void preparar() throws Exception {
        jdbc.update("insert into usuarios (rol, nombre_completo, celular, password_hash, id_distrito) "
                + "values ('ADMINISTRADOR', 'Administrador de monitoreo', '900000019', ?, 1)",
                passwordEncoder.encode("monitor2026"));
        String respuesta = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"celular\":\"900000019\",\"contrasena\":\"monitor2026\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        tokenAdmin = JsonPath.read(respuesta, "$.token");
    }

    @Test
    void healthResponde200UpSinAutenticacion() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"status\":\"UP\"")));
    }

    @Test
    void prometheusNoSeExponeSinAdministrador() throws Exception {
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
    }

    @Test
    void prometheusExponeLasMetricasAlAdministrador() throws Exception {
        mvc.perform(get("/actuator/prometheus").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")))
                .andExpect(content().string(containsString("hikaricp_connections")));
    }

    @Test
    void prometheusRechazaAUnUsuarioQueNoEsAdministrador() throws Exception {
        String respuesta = mvc.perform(post("/api/v1/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rol":"AGRICULTOR","nombreCompleto":"Agricultor de monitoreo","celular":"914000019",
                                 "idDistrito":1,"contrasena":"clave2026"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String tokenAgricultor = JsonPath.read(respuesta, "$.token");

        mvc.perform(get("/actuator/prometheus").header("Authorization", "Bearer " + tokenAgricultor))
                .andExpect(status().isForbidden());
    }

    @Test
    void metricsYLoggersNoSeExponenSinAdministrador() throws Exception {
        mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/loggers")).andExpect(status().isUnauthorized());
    }
}
