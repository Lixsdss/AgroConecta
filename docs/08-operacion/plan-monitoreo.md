# Plan de monitoreo de AgroConecta

Este plan define qué se mide, con qué herramienta y con qué frecuencia, para la aplicación desplegada en `https://s5.apioai.online/`. Describe también lo que está implementado, las primeras mediciones y lo que todavía no se mide.

## 1. Pilares y herramientas

| Pilar | Qué registra | Herramienta | Estado |
|---|---|---|---|
| Logs | Eventos normales (INFO), advertencias (WARN) y fallos (ERROR) | Logback con `logback-spring.xml`; en producción, archivo rotativo | Implementado |
| Métricas | Tiempo de respuesta, solicitudes, memoria, CPU, conexiones a la base y disco | Micrometer en `/actuator/prometheus`; Prometheus las recolecta y Grafana las muestra | Implementado (sección 5) |
| Disponibilidad | Si la aplicación responde | `/actuator/health`, consultado por Prometheus (`up`), por `verificar.sh` y, opcionalmente, por un monitor externo | Implementado |
| Alertas | Avisos cuando un indicador supera su umbral | Reglas de alerta de Grafana | Implementado, visibles solo en Grafana (sin canal de aviso) |
| Trazas | Seguimiento de una petición de principio a fin | — | No implementado |

## 2. Acceso a los endpoints

- `/actuator/health`: público. Solo devuelve el estado, para comprobar la disponibilidad.
- `/actuator/metrics`, `/actuator/prometheus` y `/actuator/loggers`: requieren un token de rol `ADMINISTRADOR`. Sin token responden 401, y con un usuario sin ese rol, 403.
- `/actuator/beans`: solo en desarrollo. No se expone en producción.

El dueño del servidor debe bloquear en su proxy todo lo que empiece con `/actuator/` excepto `/actuator/health`. Así un atacante no llega a la aplicación para probar esos endpoints. Prometheus no depende de ese bloqueo, porque lee las métricas por un túnel SSH (sección 5.1).

## 3. Indicadores (KPIs)

| # | Indicador | Meta | Cómo se mide | Fuente | Estado |
|---|---|---|---|---|---|
| 1 | Disponibilidad | > 99 % mensual | Porcentaje de lecturas correctas de Prometheus | Prometheus (`up`) | Medido desde el 30/11/2026 (ver nota) |
| 2 | Tiempo de respuesta | < 300 ms | Promedio de `http.server.requests` | Prometheus | Medido |
| 3 | CPU del proceso | < 80 % | `process.cpu.usage` de la JVM | Prometheus | Medido |
| 4 | Memoria (heap) | < 80 % | `jvm.memory.used` / `jvm.memory.max` | Prometheus | Medido |
| 5 | Errores HTTP | < 2 % | Respuestas 5xx / total de `http.server.requests` | Prometheus | Medido |
| 6 | Conexiones a la base | < 70 % | `hikaricp.connections.active` / `hikaricp.connections.max` | Prometheus | Medido |
| 7 | Espacio en disco | > 20 % libre | `disk.free` / `disk.total` | Prometheus y `verificar.sh` | Medido |
| 8 | Latencia | < 100 ms | Percentil 95 de `http.server.requests` | — | **No medido:** requiere activar los histogramas |
| 9 | Usuarios concurrentes | Según la capacidad medida | Prueba de carga; la aplicación no guarda sesiones (JWT sin estado) | Prueba de carga | **No medible hoy** |
| 10 | Uso de la API | Informativo | Peticiones por endpoint y código de respuesta | Prometheus | Medido |

Notas sobre los indicadores:
- **Disponibilidad:** Prometheus corre en el equipo de un integrante y lee por un túnel SSH. Si el túnel o ese equipo se apagan, Prometheus registra la aplicación como caída aunque el dominio responda. Por eso el valor del KPI 1 solo es confiable en periodos en que el túnel estuvo abierto.
- **CPU y memoria** se miden del proceso de Java, no del contenedor completo.
- **GPU:** no aplica. La aplicación no usa tarjeta gráfica y el servidor no tiene una.

## 4. Plan de monitoreo

### 4.1 Qué se monitorea

- **Usuarios:** uso de la API (KPI 10) y eventos de negocio en los logs (avisos registrados, exportaciones, precios fuera de la referencia).
- **Servidor:** disco (KPI 7) y CPU y memoria del proceso de Java (KPI 3 y 4). El contenedor completo no se mide.
- **Aplicación:** disponibilidad, tiempo de respuesta, errores HTTP y errores no controlados (KPI 1, 2 y 5).
- **Base de datos:** conexiones activas del pool (KPI 6). No se miden consultas lentas.

### 4.2 Cómo se monitorea

- **Logs:** se revisan los eventos ERROR y WARN. En producción se guardan en archivo rotativo.
- **Actuator y Micrometer:** `/actuator/health` para la disponibilidad; `/actuator/prometheus` para las métricas, con token de administrador.
- **Prometheus y Grafana:** recolección cada 30 segundos, tablero con nueve paneles y ocho reglas de alerta (sección 5).
- **Verificación en el servidor:** `verificar.sh`, programado con cron todos los días a las 3:30 de Lima (ver [plan-mantenimiento.md](plan-mantenimiento.md)), revisa procesos, salud, disco y último respaldo.
- **Monitor externo (opcional):** un servicio como UptimeRobot puede consultar `https://s5.apioai.online/actuator/health` desde fuera del servidor. No es obligatorio y no está configurado.

### 4.3 Frecuencia

| Frecuencia | Qué se revisa |
|---|---|
| Tiempo real | Tablero de Grafana (se actualiza cada 30 segundos) y reglas de alerta, evaluadas cada minuto |
| Diaria | `verificar.sh` (automático, 3:30 de Lima); eventos ERROR en los logs; errores HTTP del día |
| Semanal | KPIs 2 a 7; tendencia de uso (KPI 10); avisos WARN de precios |
| Mensual | Disponibilidad del mes (KPI 1); revisar la meta de usuarios concurrentes con la prueba de carga |

## 5. Prometheus, Grafana y alertas (implementado)

### 5.1 Instalación

| Componente | Versión | Dónde corre | Configuración |
|---|---|---|---|
| Prometheus | 3.16.0 | Equipo de un integrante del equipo (Arch Linux), solo en `127.0.0.1:9090` | Lee `/actuator/prometheus` cada 30 segundos; guarda 15 días de datos |
| Grafana | 13.3.1 | El mismo equipo, solo en `127.0.0.1:3000` | Fuente de datos Prometheus, tablero y reglas de alerta cargados desde archivos; acceso de solo lectura sin usuario; sin envío de estadísticas ni descarga automática de plugins |
| Plugin de Prometheus para Grafana | 13.3.0 | Carpeta de plugins del usuario | Se instaló aparte, porque el paquete de Grafana de Arch no lo incluye |

- **Por qué en el equipo de un integrante:** no consume memoria del servidor compartido ni requiere permisos del dueño.
- **Conexión con la aplicación:** un túnel SSH desde ese equipo (`127.0.0.1:18080`) hasta el puerto 8080 del contenedor. No expone ningún puerto nuevo en el servidor ni en el equipo.
- **Autenticación:** Prometheus envía un token de administrador guardado en un archivo con permisos 600. El token se obtiene con un script que pide la contraseña sin mostrarla, y dura 12 horas.
- **La configuración** está en la carpeta `~/monitoreo-agroconecta/` de ese equipo: `prometheus.yml`, `grafana.ini`, el tablero en JSON y las reglas de alerta en YAML.

### 5.2 Tablero "AgroConecta — Monitoreo"

| Panel | Consulta de Prometheus | Indicador |
|---|---|---|
| Disponibilidad | `avg_over_time(up{job="agroconecta"}[$__range]) * 100` | KPI 1 |
| Tiempo de respuesta promedio | `sum(rate(http_server_requests_seconds_sum[5m])) / sum(rate(http_server_requests_seconds_count[5m]))` | KPI 2 |
| CPU del proceso | `process_cpu_usage` | KPI 3 |
| Memoria heap usada | `sum(jvm_memory_used_bytes{area="heap"}) / sum(jvm_memory_max_bytes{area="heap"} > 0)` | KPI 4 |
| Errores HTTP 5xx | `(sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) or vector(0)) / (sum(rate(http_server_requests_seconds_count[5m])) > 0)` | KPI 5 |
| Conexiones a la base en uso | `hikaricp_connections_active / hikaricp_connections_max` | KPI 6 |
| Espacio libre en disco | `disk_free_bytes / disk_total_bytes` | KPI 7 |
| Peticiones por endpoint | `sum by (method, uri, status) (rate(http_server_requests_seconds_count[5m]))` | KPI 10 |
| Eventos ERROR y WARN | `sum by (level) (increase(logback_events_total{level=~"error\|warn"}[1h]))` | Logs |

Todas las consultas se filtran además por `job="agroconecta"`. Los nombres de todas las métricas se confirmaron con los datos reales del servidor.

### 5.3 Reglas de alerta

| Alerta | Condición | Durante | Severidad |
|---|---|---|---|
| Aplicación caída | `up{job="agroconecta"} < 1` | 2 minutos | Crítica |
| Tiempo de respuesta alto | Tiempo de respuesta promedio > 0,3 s | 10 minutos | Advertencia |
| Errores HTTP altos | Porcentaje de errores 5xx > 2 % | 5 minutos | Crítica |
| CPU alta | `process_cpu_usage > 0.8` | 10 minutos | Advertencia |
| Memoria alta | Memoria heap usada > 80 % | 10 minutos | Advertencia |
| Conexiones a la base agotándose | Conexiones en uso > 70 % | 5 minutos | Advertencia |
| Disco con poco espacio | Espacio libre < 20 % | 15 minutos | Crítica |
| Errores en los logs | Al menos un ERROR en 5 minutos | Inmediata | Advertencia |

- Las reglas se evalúan cada minuto. Las divisiones por el total de peticiones excluyen los intervalos sin peticiones, para no dar resultados de 0/0.
- No hay canal de aviso: el correo necesita un servicio externo de envío, y usarlo requiere aprobación por la regla de costo cero. Las alertas se ven en la sección de alertas de Grafana.
- Cada alerta crítica lleva a un procedimiento del [plan de mantenimiento](plan-mantenimiento.md): revisar `tomcat.log`, ejecutar `verificar.sh`, reiniciar con `arrancar.sh` o restaurar un respaldo.

### 5.4 Primeras mediciones (30 de noviembre de 2026)

| Medición | Valor | Meta |
|---|---|---|
| Memoria heap usada | 257 MB de 1 GB (24 %) | < 80 % |
| CPU del proceso de Java | 0,5 % | < 80 % |
| CPU del sistema vista desde Java | 6 %, con 2 CPU visibles | — |
| Espacio libre en disco | 56,6 % | > 20 % |
| Errores HTTP 5xx | 0 % | < 2 % |
| Reglas de alerta | 8 cargadas, todas en estado normal | — |

- Ese día el contenedor se reinició (8:16 UTC) y la aplicación volvió a arrancar sola con cron. El túnel de Prometheus quedó cerrado varias horas, así que la disponibilidad de ese día **no es representativa**.
- Las mediciones se tomaron con poco tráfico; no reflejan carga real.

## 6. Lo que no está cubierto

- **Latencia en percentil 95 (KPI 8):** requiere activar los histogramas de `http.server.requests`.
- **Usuarios concurrentes (KPI 9):** requiere una prueba de carga.
- **Contenedor completo:** la RAM y la CPU totales del contenedor, incluido MariaDB, no se miden. Se podría con `node_exporter` en el contenedor o cAdvisor en el host.
- **Consultas lentas** de la base de datos y **trazas** distribuidas.
- **Monitoreo permanente:** Prometheus y Grafana dependen de que el equipo del integrante esté encendido y de renovar el token cada 12 horas. Para un monitoreo continuo habría que instalarlos en un servidor y definir una credencial que no caduque.
- **Canal de alertas** fuera de Grafana.
