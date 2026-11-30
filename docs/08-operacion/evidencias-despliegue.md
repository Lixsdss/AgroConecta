# Evidencias del despliegue

Evidencias del despliegue de AgroConecta en `https://s5.apioai.online/`, según el [ADR-005](../06-decisiones/ADR-005-destino-de-despliegue.md), la guía [despliegue.md](despliegue.md), el [plan de monitoreo](plan-monitoreo.md) y el [plan de mantenimiento](plan-mantenimiento.md). Cada dato indica cómo se comprobó. Lo que no se comprobó aparece como **No verificado**.

## 1. Evidencias del despliegue

| Evidencia | Resultado | Cómo se comprobó |
|---|---|---|
| Aplicación pública | Responde en `https://s5.apioai.online/` con la portada de AgroConecta | Petición HTTPS y captura de pantalla |
| Salud de la aplicación | `{"groups":["liveness","readiness"],"status":"UP"}` | `GET /actuator/health` desde el dominio y desde el servidor |
| Certificado HTTPS | Let's Encrypt, válido hasta el 12 de febrero de 2027 | `openssl s_client` contra el dominio |
| Arranque en el servidor | `Started ServletInitializer` sin errores | Registro de Tomcat |
| Migraciones de base de datos | 3 migraciones validadas; esquema `agroconecta` al día | Registro de Flyway en el arranque |
| Compilación y pruebas | `BUILD SUCCESS`; detalle en [evidencia-pruebas.md](../07-calidad/evidencia-pruebas.md) | `./mvnw clean verify` |
| Integración continua | Job "Compilar y probar" en verde en los pull requests #4 a #9 | `gh pr checks` |
| Integridad del WAR | Suma SHA-256 igual en el equipo y en el servidor | `sha256sum` en ambos lados |
| Monitoreo protegido | `/actuator/prometheus` responde 401 sin token, y 200 con métricas usando un token de administrador | Petición desde el dominio y por túnel SSH |
| Recuperación tras un reinicio | El 30/11/2026 el contenedor se reinició; a las 08:16:30 UTC la tarea `@reboot` de cron ejecutó `arrancar.sh`: "MariaDB arrancado", "Tomcat arrancado", "Aplicación disponible" | Registro `~/agroconecta/logs/cron-arranque.log` |
| Verificación automática | El 30/11/2026 a las 08:30:01 UTC (3:30 de Lima) cron ejecutó `verificar.sh`: MariaDB y Tomcat en marcha, salud `UP`, disco al 44 % | Registro `~/agroconecta/logs/cron-verificar.log` |
| Respaldo de la base | Respaldo manual del 30/11/2026: 21 tablas, 10 vistas, 21 triggers, 1 evento y 2 rutinas, gzip íntegro | `respaldo.sh` y revisión del archivo |
| Respaldo automático | **No verificado:** el primero está programado para el 1/12/2026 a las 3:00 de Lima | — |
| Capturas de consola | **No verificado:** las agrega el equipo | — |

## 2. Configuración Maven (`pom.xml`)

- **Spring Boot:** padre `spring-boot-starter-parent` 4.1.1.
- **Java:** 21.
- **Empaquetado:** `war`; `spring-boot-starter-tomcat` con alcance `provided`, desplegado en Tomcat 11.
- **Dependencias principales:**
  - Web: `spring-boot-starter-webmvc`.
  - Datos: `spring-boot-starter-data-jpa`, `mysql-connector-j`, `flyway-mysql`.
  - Seguridad: `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server`.
  - Monitoreo: `spring-boot-starter-actuator`, `micrometer-registry-prometheus`.
  - Otras: `spring-boot-starter-validation`, `springdoc-openapi-starter-webmvc-ui`.
  - Bibliotecas del curso: `poi-ooxml` (Apache POI), `guava`, `commons-lang3`. Logback viene con Spring Boot.
  - Pruebas: `archunit-junit5` y los `*-test` de Spring Boot.
- **Plugins:** `spring-boot-maven-plugin` y `jacoco-maven-plugin` (mínimo 70 % de líneas en cada paquete `aplicacion`).
- **Pendiente de explicar:** `spring-boot-devtools` aparece con alcance `runtime` y `optional`; no debe ir en el WAR de producción.

## 3. Configuración del servidor (`application.properties` y `application-prod.properties`)

| Propiedad | Valor |
|---|---|
| `spring.application.name` | `agroconecta` |
| `spring.profiles.active` | `dev` por defecto; en el servidor se usa `prod` |
| `spring.jpa.hibernate.ddl-auto` | `validate`: Hibernate valida el esquema, no lo crea |
| `spring.jpa.open-in-view` | `false` |
| `spring.flyway.enabled` | `true`, con `classpath:db/migration` |
| `management.endpoints.web.exposure.include` | `health,metrics,loggers,prometheus` (`beans` solo en desarrollo) |
| `management.prometheus.metrics.export.enabled` | `true` |
| `agroconecta.jwt.expiracion` | `PT12H` (12 horas) |
| `agroconecta.jwt.emisor` | `agroconecta` |
| `spring.servlet.multipart.max-file-size` | 1 MB |
| `springdoc.api-docs.enabled` y `springdoc.swagger-ui.enabled` (prod) | `false` |

Vienen de variables de entorno, sin valor en el repositorio: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` y, opcionales, `ADMIN_CELULAR`, `ADMIN_NOMBRE`, `ADMIN_PASSWORD`. En el servidor, el archivo de variables tiene permisos 600 y está fuera del repositorio.

## 4. Base de datos (modelo físico)

Fuente: `docs/04-diseno/base-datos/modelo-bd.sql`, versión 4.1.

| Objeto | Cantidad |
|---|---|
| Tablas | 20 |
| Vistas | 10 |
| Triggers | 21 |
| Eventos | 1 (`ev_tareas_diarias`) |
| Funciones | 1 (`fn_rol_usuario`) |
| Procedimientos | 1 (`sp_sincronizar_publicacion`) |

- Servidor: MariaDB 10.11.14, colación `utf8mb4_unicode_ci`, `event_scheduler=ON` en la configuración.
- Usuario de aplicación `agroconecta_app` con `ALL PRIVILEGES` sobre `agroconecta.*` y `agroconecta_test.*`.
- **Zona horaria:** el contenedor está en UTC. El evento `ev_tareas_diarias`, pensado para las 06:00 de Lima, corre a las 06:00 de la hora del servidor de base de datos. **No verificado:** `SELECT @@event_scheduler, @@time_zone;` con el usuario `root`.

## 5. Seguridad implementada

| Aspecto | Implementación |
|---|---|
| Inicio de sesión | Celular y contraseña; contraseñas con BCrypt |
| Tokens | JWT firmado con HS256 (`NimbusJwtEncoder`); el secreto viene de `JWT_SECRET` |
| Sesión | Sin estado (`STATELESS`); cada petición lleva su token |
| CSRF | Deshabilitado, porque la API no usa cookies de sesión |
| Rutas públicas | Catálogo, publicaciones, precios, reputación, archivos estáticos, registro, login y `/actuator/health` |
| Actuator | `metrics`, `loggers` y `prometheus` exigen rol `ADMINISTRADOR` |
| Roles | `AGRICULTOR`, `COMPRADOR`, `ADMINISTRADOR`, con `@PreAuthorize` en los controladores |
| Usuario activo | Cada petición autenticada comprueba que la cuenta siga activa |
| Errores | Respuesta uniforme sin detalles SQL |
| Pruebas de seguridad | [informe-pruebas-seguridad.md](../07-calidad/informe-pruebas-seguridad.md) |

## 6. Pendientes

1. Confirmar el primer respaldo automático y hacer la primera prueba de restauración.
2. Confirmar `event_scheduler` y la zona horaria de la base con `root`.
3. Confirmar por escrito con el dueño el permiso, el reenvío del puerto 8024 y el bloqueo de `/actuator/*` salvo `health` en su proxy.
4. Levantar los hallazgos de seguridad H-01 a H-07 y las pruebas de seguridad sobre el despliegue.
5. Revisar si `SPRING_JPA_DATABASE_PLATFORM` puede quitarse sin romper el arranque.
