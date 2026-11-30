package pe.agroconecta.compartido.monitoreo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import pe.agroconecta.compartido.error.ErrorResponse;
import pe.agroconecta.compartido.error.ManejadorGlobalExcepciones;
import pe.agroconecta.notificacion.aplicacion.NotificacionService;
import pe.agroconecta.notificacion.aplicacion.NuevaNotificacionDto;
import pe.agroconecta.notificacion.infraestructura.NotificacionRepository;

class MonitoreoLogsTest {

    @Test
    void crearUnAvisoRegistraUnEventoInfo() {
        ListAppender<ILoggingEvent> eventos = adjuntar(NotificacionService.class);
        try {
            new NotificacionService(mock(NotificacionRepository.class))
                    .crear(new NuevaNotificacionDto(7L, "OFERTA", "Nueva oferta", "texto", 3L));

            assertThat(eventos.list).anySatisfy(e -> {
                assertThat(e.getLevel()).isEqualTo(Level.INFO);
                assertThat(e.getFormattedMessage()).isEqualTo("Aviso OFERTA creado para el usuario 7");
            });
        } finally {
            quitar(NotificacionService.class, eventos);
        }
    }

    @Test
    void unErrorNoControladoRegistraUnEventoError() throws Exception {
        ListAppender<ILoggingEvent> eventos = adjuntar(ManejadorGlobalExcepciones.class);
        try {
            ResponseEntity<ErrorResponse> respuesta = new ManejadorGlobalExcepciones().manejarErrorGeneral(
                    new IllegalStateException("fallo de prueba"),
                    new MockHttpServletRequest("GET", "/api/v1/prueba"));

            assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(eventos.list).anySatisfy(e -> {
                assertThat(e.getLevel()).isEqualTo(Level.ERROR);
                assertThat(e.getFormattedMessage()).contains("Error no controlado en /api/v1/prueba");
            });
        } finally {
            quitar(ManejadorGlobalExcepciones.class, eventos);
        }
    }

    private static ListAppender<ILoggingEvent> adjuntar(Class<?> clase) {
        Logger logger = (Logger) LoggerFactory.getLogger(clase);
        logger.setLevel(Level.INFO);
        ListAppender<ILoggingEvent> eventos = new ListAppender<>();
        eventos.start();
        logger.addAppender(eventos);
        return eventos;
    }

    private static void quitar(Class<?> clase, ListAppender<ILoggingEvent> eventos) {
        Logger logger = (Logger) LoggerFactory.getLogger(clase);
        logger.detachAppender(eventos);
        logger.setLevel(null);
    }
}
