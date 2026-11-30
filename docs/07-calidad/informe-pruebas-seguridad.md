# Informe de pruebas de seguridad — AgroConecta

| Dato | Valor |
|---|---|
| Fecha de ejecución | 12 de noviembre de 2026 |
| Versión probada | commit `f1cbd9c` (rama `feature/datos-demo`) |
| Entorno | Local de desarrollo: Arch Linux, Java 21.0.13, Spring Boot 4.1.1, Tomcat 11.0.24 embebido, MariaDB 13.0 |
| Perfiles probados | `dev` (puerto 8080) y `prod` (puerto 8081, solo para la configuración de exposición) |
| Tipo de prueba | Caja gris: pruebas dinámicas contra la API en ejecución, revisión estática del código y análisis de dependencias |
| Documento relacionado | `docs/07-calidad/seguridad.md` (medidas implementadas y riesgos) |

## 1. Resumen ejecutivo

Se ejecutaron **50 casos de prueba**: 44 dinámicos con un script contra la aplicación en ejecución y 6 comprobaciones complementarias (revisión estática del frontend, perfil `prod` y revisión de logs). Cubren autenticación, autorización, validación de entradas, exposición de la configuración y registros. **49 casos se aprobaron y 1 falló** (D-07: faltan cabeceras de seguridad HTTP). Además:

- La suite automática (`./mvnw verify`) ejecutó **259 pruebas sin fallos**. La cobertura de JaCoCo cumple el mínimo del 70 % en todos los paquetes `aplicacion`, y `ArquitecturaTest` pasó.
- El análisis de dependencias encontró **5 librerías con vulnerabilidades conocidas**: Jackson 3, Jackson 2 y Guava, todas con versión corregida disponible.
- No se encontró ninguna vulnerabilidad crítica. La autenticación JWT, el control de roles, la protección contra accesos a recursos ajenos (IDOR) y la inyección SQL resistieron todos los ataques probados.

| Severidad | Hallazgos |
|---|---|
| Crítica | 0 |
| Alta | 1 (H-01) |
| Media | 1 (H-02) |
| Baja | 3 (H-03, H-04, H-05) |
| Informativa | 2 (H-06, H-07) |

## 2. Alcance y limitaciones

**Incluido:** la API REST `/api/v1/**`, el inicio de sesión y el JWT, los endpoints de Actuator y Swagger, los archivos estáticos, el manejo de errores, los registros (logs) y las dependencias de Maven.

**No incluido, porque requiere la aplicación desplegada** (ADR-005 sigue pendiente):

- HTTPS, el certificado TLS y HSTS.
- La configuración del servidor o proxy real: cabeceras, límite de peticiones por IP, compresión.
- Puertos abiertos y firewall del servidor.
- Escaneo automático con OWASP ZAP contra la URL pública (sección 7).

**Limitaciones:**

- No se ejecutó OWASP ZAP porque el equipo de pruebas no tiene permisos sobre Docker. Las comprobaciones equivalentes (cabeceras, CORS, métodos HTTP, errores) se hicieron a mano (sección 4.4).
- No se hicieron pruebas de carga ni de denegación de servicio.
- Las pruebas crearon datos en la base de desarrollo `agroconecta`: usuarios "Prueba Seguridad" (ids 16 a 19 y dos más), una publicación, una conversación y una suspensión.

## 3. Metodología y herramientas

| Técnica | Herramienta (gratuita) | Qué se verificó |
|---|---|---|
| Pruebas dinámicas de la API | Script en Python 3 (librería estándar) y `curl` | Casos de ataque y abuso (sección 4) |
| Falsificación de tokens | Python `hmac`/`hashlib` | Tokens alterados, sin firma, vencidos, con otra clave o con otro emisor |
| Pruebas automáticas | JUnit 5, Mockito, MockMvc, ArchUnit, JaCoCo (`./mvnw verify`) | Regresión de las reglas de seguridad |
| Revisión estática | `grep` sobre `src/main/resources/static/js` y la configuración | `innerHTML`, `eval`, `document.write`, almacenamiento del token |
| Análisis de dependencias | `mvn dependency:list` + API pública de OSV (osv.dev) | 132 librerías de ejecución contra la base de vulnerabilidades conocidas |
| Revisión de logs | `grep` sobre el log de la ejecución | Contraseñas, tokens y celulares completos |

Se tomó como referencia el **OWASP Top 10 (2021)** (sección 6).

## 4. Casos de prueba y resultados

Leyenda: ✅ aprobado · ❌ fallido.

### 4.1 Autenticación y sesión

| ID | Caso | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| A-01 | Endpoint protegido (`GET /usuarios/me`) sin token | 401 con formato `ErrorResponse` | 401 · "Inicie sesión para continuar." | ✅ |
| A-02 | Endpoint protegido con token válido | 200 | 200 | ✅ |
| A-03 | Token con payload alterado (rol cambiado a ADMINISTRADOR) y firma original | 401 | 401 | ✅ |
| A-04 | Token con `alg: none` (sin firma) | 401 | 401 | ✅ |
| A-05 | Token firmado con otra clave | 401 | 401 | ✅ |
| A-06 | Token vencido con firma correcta | 401 | 401 | ✅ |
| A-07 | Token con emisor distinto de `agroconecta` | 401 | 401 | ✅ |
| A-08 | Token mal formado | 401 | 401 | ✅ |
| A-09 | Enumeración de usuarios: contraseña incorrecta frente a celular inexistente | Mismo código y mismo mensaje | 401 "Celular o contraseña incorrectos." en ambos | ✅ |
| A-10 | Fuerza bruta: 6 intentos fallidos y luego la contraseña correcta | Intentos 1–5 → 401, 6.º → 429, correcta → 429 | `[401, 401, 401, 401, 401, 429]`, correcta → 429 | ✅ |
| A-11 | Token aún vigente de un usuario que el administrador SUSPENDIÓ | 401 | 401 (suspensión registrada con 200) | ✅ |

### 4.2 Autorización (roles y acceso a recursos ajenos)

| ID | Caso | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| B-01 | COMPRADOR intenta publicar una cosecha | 403 | 403 | ✅ |
| B-02 | AGRICULTOR entra al panel de administración | 403 | 403 | ✅ |
| B-03 | COMPRADOR lista los usuarios (solo ADMINISTRADOR) | 403 | 403 | ✅ |
| B-04 | AGRICULTOR registra un precio de referencia (solo ADMINISTRADOR) | 403 | 403 con cuerpo válido; con cuerpo vacío responde 400 y lista los campos (ver H-05) | ✅ |
| B-05 | ADMINISTRADOR consulta "mis ventas" (solo AGRICULTOR/COMPRADOR) | 403 | 403 | ✅ |
| B-06 | IDOR: el agricultor B retira la publicación del agricultor A | 403 o 404 | 403 · "No tiene permiso para realizar esta acción." | ✅ |
| B-07 | IDOR: el agricultor B baja el precio de la publicación de A | 403 o 404 | 403 | ✅ |
| B-08 | IDOR: un agricultor ajeno lee los mensajes de una conversación | 403 o 404 | 403 (registrado en el log como "Acceso negado") | ✅ |
| B-09 | IDOR: un agricultor ajeno escribe en una conversación | 403 o 404 | 403 | ✅ |
| B-10 | Un comprador consulta una venta ajena o inexistente | 403 o 404 | 404 · "La venta no existe." | ✅ |
| B-11 | Escalada de privilegios: registro público con `rol: ADMINISTRADOR` | 400 | 400 | ✅ |
| B-12 | Asignación masiva: registro con campos extra `roles`, `id` y `estado` | Se ignoran; el rol queda AGRICULTOR | 201, rol AGRICULTOR | ✅ |

### 4.3 Validación de entradas

| ID | Caso | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| C-01 | Inyección SQL en un filtro numérico (`idCultivo=1 OR 1=1`) | 4xx, sin detalle SQL | 400, sin detalle SQL | ✅ |
| C-02 | Inyección SQL en el parámetro de orden (`orden=PRECIO_KG;DROP TABLE usuarios`) | 4xx, sin detalle SQL | 400, sin detalle SQL | ✅ |
| C-03 | Inyección SQL ciega por tiempo en `sort` (`(select sleep(5))`) | Ignorado o rechazado, sin demora | 200 en 0,05 s (el parámetro se ignora) | ✅ |
| C-04 | Inyección SQL en el inicio de sesión (`' OR '1'='1`) | 400 o 401, sin sesión | 401 | ✅ |
| C-05 | JSON mal formado | 400 sin traza interna | 400, sin traza | ✅ |
| C-06 | XSS almacenado: nombre `<script>alert(1)</script><img src=x onerror=…>` | Rechazado, o guardado como texto y mostrado sin ejecutarse | Se guarda tal cual (200) y el frontend lo muestra con `textContent` (ver H-06) | ✅ |
| C-07 | Campo de 5000 caracteres (máximo 120) | 400 | 400 | ✅ |
| C-08 | Contraseña débil (solo números) | 400 | 400 | ✅ |
| C-09 | Subida de un archivo de precios de más de 1 MB | 4xx con `ErrorResponse` | 413 · "El archivo es demasiado grande (máximo 1 MB)." | ✅ |
| C-10 | Revisión estática del frontend: `innerHTML`, `outerHTML`, `insertAdjacentHTML`, `eval`, `document.write` | Ningún uso | 0 usos; el token se guarda en `sessionStorage` | ✅ |
| C-11 | Subida de un archivo con extensión no permitida (`.exe`) | 4xx | 400 | ✅ |

### 4.4 Exposición y configuración

| ID | Caso | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| D-01 | `GET /actuator/health` | 200 | 200 | ✅ |
| D-02 | `GET /actuator/env` sin token | 401 o 404 | 401 | ✅ |
| D-03 | `GET /actuator/heapdump` sin token | 401 o 404 | 401 | ✅ |
| D-04 | `GET /actuator/loggers` sin token | 401 o 404 | 401 | ✅ |
| D-05 | `GET /actuator/env` con un token válido | 404 (no expuesto) | 404 | ✅ |
| D-06 | Swagger / OpenAPI en el perfil `dev` | 200 (solo para desarrollo) | 200 | ✅ |
| D-07 | Cabeceras de seguridad HTTP | `X-Content-Type-Options`, `X-Frame-Options`, `Content-Security-Policy`, `Referrer-Policy` | Presentes: `nosniff`, `DENY`, `Cache-Control: no-store`. **Ausentes:** `Content-Security-Policy`, `Referrer-Policy`, `Permissions-Policy` | ❌ |
| D-08 | La cabecera `Server` no revela la versión | Sin versión | Cabecera ausente | ✅ |
| D-09 | CORS desde un origen no autorizado | Sin `Access-Control-Allow-Origin` | 403, sin la cabecera | ✅ |
| D-10 | Método `TRACE` | 405 | 405 | ✅ |
| D-11 | Error de tipo en la ruta (`/publicaciones/abc`) | 400 sin traza | 400, sin traza | ✅ |
| D-12 | Perfil `prod`: `/swagger-ui.html` y `/v3/api-docs` | 404 | 404 y 404 | ✅ |
| D-13 | Perfil `prod`: `/actuator/env` | 401 o 404 | 401 | ✅ |

### 4.5 Registros (logs) y datos personales

| ID | Caso | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| E-01 | Tokens JWT en el log tras toda la ejecución | 0 apariciones | 0 | ✅ |
| E-02 | Contraseñas usadas en las pruebas (correctas e incorrectas) en el log | 0 apariciones | 0 | ✅ |
| E-03 | Celulares completos en el log | 0; solo enmascarados | 0; el bloqueo se registra como `celular=90*****15` | ✅ |

### 4.6 Pruebas automáticas relacionadas con seguridad

Ejecutadas con `./mvnw -B verify` (resultado global: **259 pruebas, 0 fallos, BUILD SUCCESS**):

| Clase de prueba | Pruebas | Qué cubre |
|---|---|---|
| `usuario.AuthIntegracionTest` | 17 | Registro, login, 401 sin token o con token inválido, usuario suspendido, nadie se registra como administrador, mensaje de login que no dice qué dato falló |
| `compartido.error.ManejadorGlobalExcepcionesTest` | 14 | Formato `ErrorResponse` y mapeo de errores sin detalles SQL |
| `usuario.aplicacion.SesionServiceTest` | 6 | Inicio de sesión y estados de la cuenta |
| `usuario.aplicacion.LimiteIntentosLoginTest` | 5 | Límite de intentos (unitaria) |
| `usuario.LimiteIntentosLoginIntegracionTest` | 4 | Límite de intentos de punta a punta (429) |
| `compartido.seguridad.SeguridadUnitariaTest` | 2 | La clave JWT exige ≥ 32 bytes; el validador acepta solo usuarios ACTIVOS |
| `usuario.aplicacion.EmisorTokenTest` | 1 | Contenido del JWT (`sub`, `roles`, emisor, vigencia) |
| `ArquitecturaTest` | 5 | Reglas de capas y módulos (ArchUnit) |

## 5. Hallazgos

### H-01 — Jackson 3 con vulnerabilidades conocidas (Alta)

- **Componente:** `tools.jackson.core:jackson-databind` y `jackson-core` **3.1.5**, gestionados por Spring Boot 4.1.1. Es la librería que convierte el JSON de todas las peticiones de la API.
- **Avisos:** GHSA-cxp5-3px4-pw24, GHSA-q4xh-88c3-wmh7, GHSA-wv8q-qhhj-9h54, GHSA-7hhh-6rmp-j9qf y GHSA-p6pp-m3f8-5c89 (altos); GHSA-gx83-3vf8-gh7j y GHSA-wjgm-6hv5-3cvf (moderados).
- **Riesgo:** varios avisos son de denegación de servicio por consumo de CPU o memoria al procesar JSON manipulado. Afectan a cualquier endpoint que recibe JSON, incluidos los públicos `/auth/registro` y `/auth/login`.
- **Recomendación:** actualizar Jackson 3 a **3.1.7 o superior**. Lo más sencillo es pasar a la versión de parche de Spring Boot 4.1.x que ya la incluya; si todavía no existe, fijar la versión de Jackson en el `pom.xml` (sobrescribiendo la propiedad del BOM). Después, ejecutar `./mvnw verify` completo.

### H-02 — Faltan cabeceras de seguridad HTTP (Media)

- **Evidencia:** caso D-07. No hay `Content-Security-Policy`, `Referrer-Policy` ni `Permissions-Policy`.
- **Riesgo:** sin CSP, si algún día un dato del usuario llega a insertarse como HTML, el navegador no tiene una segunda barrera contra XSS.
- **Recomendación:** agregar las cabeceras en `SeguridadConfig.cadenaDeSeguridad`. Todos los recursos ya son locales (Bootstrap, fuentes, íconos), así que basta con:
  ```java
  .headers(h -> h
      .contentSecurityPolicy(csp -> csp.policyDirectives(
          "default-src 'self'; img-src 'self' data:; object-src 'none'; frame-ancestors 'none'; base-uri 'self'"))
      .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
      .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=()")))
  ```
  Antes de activarla, revisar que ninguna página tenga `<script>` o `style=""` en línea, porque la política los bloquearía. HSTS se agrega cuando haya HTTPS.

### H-03 — Jackson 2 con vulnerabilidades, traído por springdoc (Baja)

- **Componente:** `com.fasterxml.jackson.core:jackson-databind` y `jackson-core` **2.21.5**, dependencia transitiva de `springdoc-openapi` 3.1.1 (`swagger-core-jakarta` 2.2.55).
- **Riesgo bajo:** la API no usa Jackson 2 para leer peticiones, solo lo usa Swagger, y Swagger está desactivado en `prod` (D-12).
- **Recomendación:** actualizar springdoc cuando publique una versión con Jackson ≥ 2.21.7, o fijar `jackson-databind`/`jackson-core` 2.21.7 en `dependencyManagement`.

### H-04 — Guava 33.7.1 con vulnerabilidad conocida (Baja)

- **Componente:** `com.google.guava:guava` **33.7.1-jre** (dependencia directa, `guava.version` en `pom.xml`).
- **Aviso:** GHSA-xxph-c9ww-hj94 (alto en su origen). Afecta a la deserialización Java de `CompactHashMap`/`CompactHashSet`.
- **Riesgo bajo:** la aplicación no deserializa objetos Java recibidos del exterior.
- **Recomendación:** cambiar `guava.version` a **33.7.2-jre**. Es un cambio de una línea.

### H-05 — La validación del cuerpo ocurre antes que la comprobación de rol (Baja)

- **Evidencia:** caso B-04. Un AGRICULTOR que envía `POST /api/v1/precios` con un cuerpo vacío recibe **400** con la lista de campos requeridos (`idCultivo`, `fuente`, `idDistrito`, `precioKg`) en lugar de 403. Con un cuerpo válido sí recibe 403 y no se guarda nada.
- **Causa:** `@PreAuthorize` se evalúa cuando se invoca el método del controlador, y `@Valid @RequestBody` se procesa antes, al preparar los argumentos.
- **Riesgo:** solo revela la forma de los endpoints a un usuario autenticado sin permiso. Esa información ya figura en `docs/05-api/endpoints.md`.
- **Recomendación (opcional):** agregar reglas por ruta en `SeguridadConfig`, por ejemplo `requestMatchers("/api/v1/admin/**", "/api/v1/moderacion/**").hasRole("ADMINISTRADOR")` y `requestMatchers(HttpMethod.POST, "/api/v1/precios/**").hasRole("ADMINISTRADOR")`, manteniendo los `@PreAuthorize`.

### H-06 — Se guardan etiquetas HTML en campos de texto (Informativa)

- **Evidencia:** caso C-06. Un nombre como `<script>alert(1)</script>` se guarda y la API lo devuelve tal cual.
- **Situación:** no es explotable hoy, porque todo el frontend escribe los datos con `textContent` (C-10) y la API devuelve JSON. El riesgo aparece si en el futuro otro cliente (por ejemplo, la exportación a Excel o un correo) muestra el dato como HTML.
- **Recomendación:** mantener la regla de `textContent` y agregar la CSP de H-02. Opcionalmente, rechazar `<` y `>` en nombres con un `@Pattern` en los `Request`.

### H-07 — `Cache-Control: no-store` también en los archivos estáticos (Informativa)

- **Evidencia:** caso D-07. Spring Security añade `no-cache, no-store` a todas las respuestas, incluidos CSS, JS y fuentes.
- **Situación:** no es un problema de seguridad (para la API es lo correcto), pero obliga a descargar Bootstrap y las fuentes en cada visita y perjudica RNF-01 (carga en menos de 3 s con 4G).
- **Recomendación:** permitir caché solo en `/css/**`, `/js/**`, `/vendor/**` e `/img/**` desde la configuración de recursos estáticos o desde el proxy del despliegue.

## 6. Cobertura del OWASP Top 10 (2021)

| Categoría OWASP | Casos | Resultado |
|---|---|---|
| A01 Pérdida de control de acceso | B-01 a B-12, D-02 a D-05 | Sin fallos; observación H-05 |
| A02 Fallas criptográficas | A-03 a A-07, BCrypt (`SesionServiceTest`) | Sin fallos; HTTPS pendiente del despliegue |
| A03 Inyección (SQL, XSS) | C-01 a C-06, C-10 | Sin fallos; observación H-06 |
| A04 Diseño inseguro | A-09, A-10, A-11 | Sin fallos |
| A05 Configuración de seguridad incorrecta | D-01 a D-13 | **D-07 fallido** (H-02) |
| A06 Componentes vulnerables y desactualizados | Análisis OSV | **H-01, H-03, H-04** |
| A07 Fallas de identificación y autenticación | A-01 a A-11, C-08 | Sin fallos |
| A08 Fallas de integridad de software y datos | B-12 (asignación masiva), firma JWT | Sin fallos |
| A09 Fallas de registro y monitoreo | E-01 a E-03, "Acceso negado" en el log | Sin fallos; monitoreo externo pendiente (RNF-06) |
| A10 Falsificación de peticiones del lado del servidor (SSRF) | — | No aplica: la aplicación no hace peticiones a URLs que envíe el usuario |

## 7. Pruebas pendientes del despliegue

Se harán cuando ADR-005 esté decidido y la aplicación esté publicada:

1. **Escaneo OWASP ZAP (baseline)** contra la URL pública (también se puede ejecutar en local con Docker):
   ```bash
   docker run --rm --network host -v "$(pwd)":/zap/wrk:rw ghcr.io/zaproxy/zaproxy:stable \
     zap-baseline.py -t https://<url-del-despliegue> -r zap-informe.html
   ```
2. **HTTPS:** certificado válido, redirección de HTTP a HTTPS, cabecera HSTS y versión mínima TLS 1.2 (por ejemplo, con `testssl.sh`).
3. **Límite de peticiones por IP** en el proxy para `/auth/registro`, `/auth/login` y la búsqueda pública.
4. **Puertos expuestos:** solo 80/443; MariaDB/MySQL no debe aceptar conexiones desde internet (`nmap`).
5. **Variables de entorno en el servidor:** `JWT_SECRET` y `DB_PASSWORD` fuera del código y con permisos restringidos.
6. Repetir los casos D-01 a D-13 contra el despliegue.

## 8. Plan de acción

| Prioridad | Acción | Hallazgo | Esfuerzo |
|---|---|---|---|
| 1 | Actualizar Jackson 3 a ≥ 3.1.7 (o Spring Boot 4.1.x de parche) | H-01 | Bajo |
| 2 | Cambiar `guava.version` a 33.7.2-jre | H-04 | Muy bajo |
| 3 | Agregar CSP, `Referrer-Policy` y `Permissions-Policy` | H-02 | Bajo |
| 4 | Fijar Jackson 2.21.7 para springdoc | H-03 | Muy bajo |
| 5 | Agregar análisis automático de dependencias en CI (Dependabot u OWASP Dependency-Check), con aprobación para cambiar `ci.yml` | H-01, H-03, H-04 | Bajo |
| 6 | Reglas de rol por ruta en `SeguridadConfig` | H-05 | Bajo |
| 7 | Caché de los archivos estáticos | H-07 | Bajo |
| 8 | Ejecutar las pruebas de la sección 7 tras el despliegue | — | Medio |

## 9. Conclusión

En el entorno local, AgroConecta tiene una base de seguridad sólida: los tokens no se pueden falsificar, el control de roles y de dueño del recurso funciona en todos los casos probados, no se encontró inyección SQL, los errores no exponen detalles internos y los logs no guardan secretos ni datos personales completos. Los hallazgos de mayor prioridad son la **actualización de dependencias (H-01)** y las **cabeceras de seguridad (H-02)**; ambos se corrigen con cambios pequeños. La evaluación queda completa cuando se ejecuten las pruebas de la sección 7 sobre el despliegue con HTTPS.

## 10. Observaciones levantadas (30 de noviembre de 2026)

| Hallazgo | Corrección | Evidencia | Estado |
|---|---|---|---|
| H-01 — Jackson 3 vulnerable (Alta) | `jackson-bom.version` fijado en **3.1.8** en el `pom.xml` (la versión que incluye Spring Boot 4.1.3), sobre Spring Boot 4.1.1 | El WAR contiene `jackson-databind-3.1.8.jar` y `jackson-core-3.1.8.jar` | Levantada |
| H-02 — Faltan cabeceras de seguridad (Media) | `SeguridadConfig` envía `Content-Security-Policy`, `Referrer-Policy: strict-origin-when-cross-origin` y `Permissions-Policy`. Antes se comprobó que ninguna página tiene scripts, estilos ni manejadores en línea ni recursos externos | `CabecerasSeguridadIntegracionTest` (2 pruebas): las cabeceras llegan en la API y en las páginas estáticas | Levantada |
| H-03 — Jackson 2 vulnerable, traído por springdoc (Baja) | `jackson-2-bom.version` fijado en **2.21.8** | El WAR contiene `jackson-databind-2.21.8.jar` y `jackson-core-2.21.8.jar` | Levantada |
| H-04 — Guava 33.7.1 vulnerable (Baja) | `guava.version` cambiado a **33.7.2-jre** | El WAR contiene `guava-33.7.2-jre.jar` | Levantada |
| H-05 — Validación antes que el rol (Baja) | — | — | Pendiente (opcional) |
| H-06 — Etiquetas HTML guardadas en texto (Informativa) | Mitigada por la política de contenido de H-02; el frontend sigue usando `textContent` | — | Mitigada |
| H-07 — Sin caché en archivos estáticos (Informativa) | — | — | Pendiente |

Además, desde el informe original:
- **HTTPS:** la aplicación está publicada en `https://s5.apioai.online/` con certificado de Let's Encrypt.
- **Actuator:** `metrics`, `loggers` y `prometheus` exigen rol `ADMINISTRADOR`; sin token responden 401, y con un usuario sin ese rol responden 403 (`MonitoreoIntegracionTest`).

Verificación tras las correcciones: `./mvnw clean verify` con 270 pruebas, 0 fallos y la regla de cobertura cumplida.

**No verificado:** no se repitió el análisis de dependencias con OSV sobre las versiones nuevas, ni el escaneo con OWASP ZAP. Las versiones elegidas son las que el propio informe recomienda como corregidas.
