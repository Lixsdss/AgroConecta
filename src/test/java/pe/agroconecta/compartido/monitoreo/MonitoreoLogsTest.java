package pe.agroconecta.compartido.monitoreo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import pe.agroconecta.catalogo.aplicacion.CatalogoService;
import pe.agroconecta.compartido.error.ErrorResponse;
import pe.agroconecta.compartido.error.ManejadorGlobalExcepciones;
import pe.agroconecta.notificacion.aplicacion.NotificacionService;
import pe.agroconecta.notificacion.aplicacion.NuevaNotificacionDto;
import pe.agroconecta.notificacion.infraestructura.NotificacionRepository;
import pe.agroconecta.precio.aplicacion.EvaluacionPrecio;
import pe.agroconecta.precio.aplicacion.ReferenciaPrecioDto;
import pe.agroconecta.precio.aplicacion.ReferenciaPrecioService;
import pe.agroconecta.precio.infraestructura.PrecioVigenteRepository;
import pe.agroconecta.precio.infraestructura.RangoPrecioPlataformaRepository;

class MonitoreoLogsTest {

    @Test
    void crearUnAvisoRegistraUnEventoInfo() {
        ListAppender<ILoggingEvent> eventos = adjuntar(NotificacionService.class);
        try {
            new NotificacionService(mock(NotificacionRepository.class))
                    .crear(new NuevaNotificacionDto(7L, "OFERTA", "Nueva oferta", "texto", 3L));

            assertThat(eventos.list).anySatisfy(e -> {
                assertThat(e.getLevel()).isEqualTo(Level.INFO);
                assertThat(e.getFormattedMessage()).isEqualTo("Aviso OFERTA registrado para el usuario 7");
            });
        } finally {
            quitar(NotificacionService.class, eventos);
        }
    }

    @Test
    void unPrecioSobreLaReferenciaRegistraUnEventoWarn() {
        ListAppender<ILoggingEvent> eventos = adjuntar(ReferenciaPrecioService.class);
        try {
            ReferenciaPrecioService servicio = spy(new ReferenciaPrecioService(mock(PrecioVigenteRepository.class),
                    mock(RangoPrecioPlataformaRepository.class), mock(CatalogoService.class), Clock.systemUTC()));
            doReturn(Optional.of(new ReferenciaPrecioDto(1, "Mango", "Piura", false, LocalDate.of(2026, 11, 28),
                    new BigDecimal("1.00"), new BigDecimal("0.85"), new BigDecimal("1.15"), "Jaba", null, null)))
                    .when(servicio).referencia(1, 2);

            assertThat(servicio.evaluar(1, 2, new BigDecimal("2.00"))).isEqualTo(EvaluacionPrecio.ALTO);
            assertThat(eventos.list).anySatisfy(e -> {
                assertThat(e.getLevel()).isEqualTo(Level.WARN);
                assertThat(e.getFormattedMessage())
                        .isEqualTo("Precio por kilo sobre la referencia: cultivo 1, distrito 2, precio 2.00, máximo 1.15");
            });
        } finally {
            quitar(ReferenciaPrecioService.class, eventos);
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
