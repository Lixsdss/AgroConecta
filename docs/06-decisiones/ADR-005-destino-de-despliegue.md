# ADR-005: Destino de despliegue

**Estado:** Aceptado (despliegue inicial en un servidor compartido, publicado en `https://s5.apioai.online/`)  
**Fecha de registro:** 27 de septiembre de 2026  
**Fecha de decisión:** 28 de noviembre de 2026  
**Fecha límite de decisión:** antes de la semana 15 del curso  
**Responsable:** equipo AgroConecta

## Contexto

AgroConecta se entrega como un único WAR (Spring Boot 4.1.1, Java 21) que se despliega en Tomcat. La base de datos no es un simple almacén de tablas: `modelo-bd.sql` v4.1 define 21 triggers, 1 función (`fn_rol_usuario`), 1 procedimiento (`sp_sincronizar_publicacion`) y 1 evento diario (`ev_tareas_diarias`) que vence publicaciones, crea las alertas de RF-07 y cierra las propuestas conjuntas de RF-10. Sin esos objetos el sistema no cumple sus reglas de negocio.

El proyecto tiene la restricción de **costo cero** (SRS §4.1): no se puede pagar hosting, base de datos gestionada ni servicios externos.

Las opciones gratuitas revisadas fueron: el servidor de la universidad, una máquina virtual de Oracle Cloud "Always Free", Google Cloud e2-micro, créditos para estudiantes de DigitalOcean y plataformas gestionadas (Railway, Render, Fly.io). Las plataformas gestionadas se descartaron porque se duermen o no permiten los objetos de base de datos que pide el punto 2; Oracle y Google se descartaron por sus límites y por el riesgo de cargos; el servidor de la universidad no se confirmó a tiempo.

## Requisitos que debe cumplir el destino

| # | Requisito | Motivo | Estado |
|---|---|---|---|
| 1 | Gratuito durante todo el curso (sin tarjeta que genere cargos, o con límites que lo garanticen) | Costo cero | **No verificado.** El servidor es de un tercero que dio permiso; el equipo no tiene un contrato de costo ni un límite escrito. Pendiente de confirmar con el dueño. |
| 2 | MySQL 8.0+ o MariaDB 10.6+ con permiso para crear triggers, funciones, procedimientos y eventos | Reglas de negocio en la BD | **Cumple.** MariaDB 10.11.14 instalado en el espacio del usuario. Flyway aplicó y validó las 3 migraciones en el arranque. |
| 3 | `event_scheduler=ON` de forma persistente | `ev_tareas_diarias` (RF-07, RF-10) | **Configurado, no verificado en el servidor.** Está en `my.cnf` (`event_scheduler=ON`). Falta comprobar `SELECT @@event_scheduler;` con el usuario `root`. |
| 4 | Usuario de aplicación con CREATE, ALTER, INDEX, REFERENCES, TRIGGER, EVENT, CREATE VIEW, CREATE ROUTINE y ALTER ROUTINE; `log_bin_trust_function_creators=1` | Flyway aplica V1 con esos objetos | **Cumple.** `agroconecta_app` tiene `ALL PRIVILEGES` sobre `agroconecta.*` y `agroconecta_test.*`. `log_bin_trust_function_creators=1` está en `my.cnf`. |
| 5 | Java 21 y Tomcat compatible con Spring Boot 4.1 (Tomcat 11) | Empaquetado WAR | **Cumple.** OpenJDK 21.0.13 y Tomcat 11.0.29, extraídos en el espacio del usuario. |
| 6 | Variables de entorno para `DB_URL`, `DB_USER`, `DB_PASSWORD` y `JWT_SECRET` | Sin secretos en Git | **Cumple.** Las variables están en un archivo del servidor con permisos 600, fuera del repositorio. `JWT_SECRET` tiene 64 caracteres. |
| 7 | HTTPS con certificado gratuito (Let's Encrypt) | SRS §9.3 | **Cumple en el dominio público.** `https://s5.apioai.online/` tiene un certificado de Let's Encrypt válido hasta el 12 de febrero de 2027. Según el dueño, el TLS lo termina su proxy en el host y reenvía al puerto 8024 de este contenedor, que a su vez llega al 8080 de Tomcat. Pendiente: confirmar esa configuración por escrito. |
| 8 | Acceso para verificar `/actuator/health` con un monitor externo gratuito | RNF-06 | **Parcial.** `https://s5.apioai.online/actuator/health` responde `UP`. Falta configurar el monitor externo. |
| 9 | Zona horaria configurable a America/Lima | El evento corre a las 06:00 hora del servidor | **Parcial.** Se define `TZ=America/Lima` en las variables. Falta confirmar la zona horaria del servidor de base de datos. |
| 10 | Compresión gzip en Tomcat para HTML, CSS, JS, JSON y SVG | RNF-01: carga en menos de 3 s con 4G | **Pendiente.** No está configurada en el conector de Tomcat. |

## Alternativas evaluadas

1. **Máquina virtual gratuita con Tomcat y MariaDB instalados por el equipo.** Oracle Cloud y Google Cloud se descartaron por sus límites actuales y el riesgo de cargos. Quedó como alternativa si el servidor compartido no se puede usar.
2. **Servidor de la universidad.** Sin costo, pero depende de que la universidad otorgue acceso con privilegios suficientes sobre MariaDB y permita exponer el servicio. No hubo confirmación.
3. **Plataforma gestionada (PaaS) con base de datos gestionada gratuita.** Se descartó: Railway, Render y similares no garantizan `event_scheduler` ni los privilegios de rutinas, y sus planes gratuitos se duermen. Vercel tampoco ejecuta un WAR con base de datos.
4. **Servidor compartido del equipo (VPS de un colaborador, con permiso del dueño).** Es la opción elegida para el despliegue inicial. Se usó sin permisos de administrador, por eso MariaDB, Java y Tomcat están instalados en el espacio del usuario, con puertos altos. Tiene dos límites: el acceso público depende del dueño, y el servidor es compartido con otro agente, así que la memoria de Java se limitó a 1 GB.

Quedan descartados los destinos que no permiten los objetos del punto 2 o el evento del punto 3, porque obligarían a reimplementar reglas de la BD en Java, contra lo decidido en el SRS.

## Decisión

Se acepta como **despliegue inicial** el servidor compartido del equipo, con la siguiente configuración:
- MariaDB 10.11.14 en el espacio del usuario, escuchando solo en `127.0.0.1` y en el puerto 3307, con `event_scheduler=ON`, `utf8mb4_unicode_ci` y `log_bin_trust_function_creators=1`.
- OpenJDK 21 y Tomcat 11 en el espacio del usuario. La aplicación se despliega como raíz de Tomcat, con el perfil `prod` y `SPRING_JPA_DATABASE_PLATFORM=org.hibernate.dialect.MariaDBDialect`.
- Memoria de Java limitada a 1 GB.

El acceso público se publica en el dominio `s5.apioai.online`, con autorización del dueño del servidor (dada de palabra; pendiente de dejarla por escrito). Quedan pendientes el gzip, el monitor externo, la confirmación escrita de la configuración del proxy y el respaldo.

## Consecuencias

- El sistema corre en el servidor compartido, y ya no solo en local y en CI (`.github/workflows/ci.yml`, MariaDB en contenedor). Es accesible públicamente en `https://s5.apioai.online/`.
- Los requisitos 1, 3, 9 y 10 quedan abiertos, y los 7 y 8 quedan parciales, hasta cerrar los pendientes de la tabla.
- La configuración de respaldo y de monitoreo se documenta en `docs/08-operacion/despliegue.md`. Mientras no exista un respaldo verificado, no se puede dar por cerrado el despliegue.
- Si el servidor compartido deja de estar disponible, el plan de respaldo es la alternativa de la máquina virtual gratuita, reconstruyendo los mismos pasos.
- El perfil `prod` requiere fijar `spring.jpa.database-platform` para MariaDB 10.11, como se describe en CLAUDE.md §6. Hibernate avisa que esa propiedad ya no es necesaria para la versión de MariaDB detectada; hay que probar si puede quitarse sin romper el arranque.
