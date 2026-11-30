# Plan de monitoreo de AgroConecta

Este plan define qué se mide, con qué fuente y con qué frecuencia, para la aplicación desplegada en `https://s5.apioai.online/`. Describe también lo que todavía no se puede medir.

## 1. Pilares y herramientas

| Pilar | Qué registra | Herramienta | Estado |
|---|---|---|---|
| Logs | Eventos normales (INFO), advertencias (WARN) y fallos (ERROR) | Logback con `logback-spring.xml`; en producción, archivo rotativo | Implementado |
| Métricas | Tiempo de respuesta, solicitudes, memoria, CPU, conexiones a la base | Micrometer, expuesto en `/actuator/prometheus` | Implementado; la recolección y los gráficos no están instalados |
| Disponibilidad | Si la aplicación responde | `/actuator/health` (público), consultado por `verificar.sh`, por Prometheus (diseño, sección 5) o por un monitor externo opcional | `/actuator/health` y `verificar.sh` implementados; Prometheus y monitor externo no instalados |
| Trazas | Seguimiento de una petición de principio a fin | — | No implementado |

## 2. Acceso a los endpoints

- `/actuator/health`: público. Solo devuelve el estado, para comprobar la disponibilidad.
- `/actuator/metrics`, `/actuator/prometheus` y `/actuator/loggers`: requieren un token de rol `ADMINISTRADOR`.
- `/actuator/beans`: solo en desarrollo. No se expone en producción.

El dueño del servidor debe bloquear en su proxy todo lo que empiece con `/actuator/` excepto `/actuator/health`. Así un atacante no llega a la aplicación para probar esos endpoints.

## 3. Indicadores (KPIs)

| # | Indicador | Meta | Cómo se mide | Fuente | Estado |
|---|---|---|---|---|---|
| 1 | Disponibilidad | > 99 % mensual | Porcentaje de comprobaciones correctas de `/actuator/health` | Prometheus (`up`) o monitor externo opcional | Pendiente de instalar |
| 2 | Tiempo de respuesta | < 300 ms | Promedio de `http.server.requests` por endpoint | `/actuator/prometheus` | Disponible tras desplegar |
| 3 | CPU del proceso | < 80 % | `process.cpu.usage` de la JVM | `/actuator/prometheus` | Disponible tras desplegar |
| 4 | Memoria (heap) | < 80 % | `jvm.memory.used` / `jvm.memory.max` | `/actuator/prometheus` | Disponible tras desplegar |
| 5 | Errores HTTP | < 2 % | Respuestas 5xx / total de `http.server.requests` | `/actuator/prometheus` | Disponible tras desplegar |
| 6 | Conexiones a la base | < 70 % | `hikaricp.connections.active` / `hikaricp.connections.max` | `/actuator/prometheus` | Disponible tras desplegar |
| 7 | Espacio en disco | > 20 % libre | `disk.free` / `disk.total` | `/actuator/prometheus` | Por confirmar en la prueba del despliegue |
| 8 | Latencia | < 100 ms | Percentil 95 de `http.server.requests` en `/api/v1/publicaciones` y `/api/v1/precios` | `/actuator/prometheus` | Disponible tras desplegar |
| 9 | Usuarios concurrentes | Según la capacidad medida | Se mide con una prueba de carga; la aplicación no guarda sesiones (JWT sin estado) | Prueba de carga | **No medible hoy** |
| 10 | Uso de la API | Informativo | Número de peticiones por endpoint y por código de respuesta | `http.server.requests` | Disponible tras desplegar |

Notas sobre los indicadores:
- **CPU y memoria** se miden del proceso de Java, no del servidor completo. La CPU y la RAM del host necesitan otra herramienta, que no está instalada.
- **Usuarios concurrentes** no se pueden medir sin una prueba de carga. La meta se define después de esa prueba.
- **Espacio en disco** se confirma en la prueba del despliegue, porque depende de que Micrometer exponga esa métrica en este servidor.

## 4. Plan de monitoreo

### 4.1 Qué se monitorea

- **Usuarios:** uso de la API (KPI 10) y eventos de negocio en los logs (avisos creados, exportaciones, precios fuera de rango).
- **Servidor:** disco (KPI 7) y CPU y RAM del proceso (KPI 3 y 4). El host completo queda pendiente.
- **Aplicación:** tiempo de respuesta, errores HTTP y errores no controlados (KPI 2, 5 y 8).
- **Base de datos:** conexiones activas del pool (KPI 6). No se miden consultas lentas.

### 4.2 Cómo se monitorea

- **Logs:** se revisan los eventos ERROR y WARN. En producción se guardan en archivo rotativo.
- **Actuator:** `/actuator/health` para disponibilidad; `/actuator/prometheus` y `/actuator/metrics` para métricas, con token de administrador.
- **Verificación en el servidor:** `verificar.sh` (ver [plan-mantenimiento.md](plan-mantenimiento.md)) revisa procesos, salud, disco y último respaldo.
- **Monitor externo (opcional):** un servicio como UptimeRobot puede consultar `https://s5.apioai.online/actuator/health` cada 5 minutos para medir la disponibilidad desde fuera del servidor. No es obligatorio.
- **Grafana y alertas:** el diseño de los paneles y de las reglas de alerta está en la sección 5. No están instalados todavía: instalar Prometheus y Grafana en el servidor compartido consume memoria y requiere aprobación del dueño.

### 4.3 Frecuencia

| Frecuencia | Qué se revisa |
|---|---|
| Tiempo real | Reglas de alerta de la sección 5.2, evaluadas cada minuto; disponibilidad con el monitor externo, si se usa |
| Diaria | Eventos ERROR en los logs; disco; errores HTTP del día |
| Semanal | KPIs 2, 3, 4, 5, 6 y 8; tendencia de uso (KPI 10); avisos WARN de precios |
| Mensual | Disponibilidad del mes (KPI 1); revisar la meta de usuarios concurrentes con la prueba de carga |

## 5. Grafana y alertas (diseño)

Esta sección define cómo se verían las métricas y cuándo se avisaría. Es un diseño: Prometheus y Grafana todavía no están instalados.

### 5.1 Paneles de Grafana

Fuente de datos: Prometheus, que lee `/actuator/prometheus` cada 30 segundos. Un tablero "AgroConecta" con estos paneles:

| Panel | Métrica de Prometheus | Indicador |
|---|---|---|
| Disponibilidad | `up{job="agroconecta"}` | KPI 1 |
| Tiempo de respuesta promedio | `sum(rate(http_server_requests_seconds_sum[5m])) / sum(rate(http_server_requests_seconds_count[5m]))` | KPI 2 |
| Uso de CPU del proceso | `process_cpu_usage` | KPI 3 |
| Memoria heap usada | `sum(jvm_memory_used_bytes{area="heap"}) / sum(jvm_memory_max_bytes{area="heap"})` | KPI 4 |
| Porcentaje de errores HTTP 5xx | `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))` | KPI 5 |
| Conexiones a la base en uso | `hikaricp_connections_active / hikaricp_connections_max` | KPI 6 |
| Espacio libre en disco | `disk_free_bytes / disk_total_bytes` | KPI 7 |
| Peticiones por endpoint | `sum by (uri, status) (rate(http_server_requests_seconds_count[5m]))` | KPI 10 |
| Eventos ERROR y WARN en los logs | `sum by (level) (increase(logback_events_total{level=~"error\|warn"}[1h]))` | Logs |

Notas:
- El KPI 8 (latencia en percentil 95) necesita activar los histogramas de `http.server.requests` en la configuración. Hoy no están activados, así que el panel muestra el promedio (KPI 2).
- Los nombres de las métricas de disco y de logs se deben confirmar en el servidor al instalar Prometheus.

### 5.2 Reglas de alerta

| Alerta | Condición | Durante | Severidad |
|---|---|---|---|
| Aplicación caída | `up{job="agroconecta"} == 0` | 2 minutos | Crítica |
| Tiempo de respuesta alto | Tiempo de respuesta promedio > 0,3 s | 10 minutos | Advertencia |
| Errores HTTP altos | Porcentaje de errores 5xx > 2 % | 5 minutos | Crítica |
| CPU alta | `process_cpu_usage > 0.8` | 10 minutos | Advertencia |
| Memoria alta | Memoria heap usada > 80 % | 10 minutos | Advertencia |
| Conexiones a la base agotándose | Conexiones en uso > 70 % | 5 minutos | Advertencia |
| Disco con poco espacio | Espacio libre < 20 % | 15 minutos | Crítica |
| Errores en los logs | `increase(logback_events_total{level="error"}[5m]) > 0` | Inmediata | Advertencia |

Las alertas se evalúan cada minuto. Cada alerta crítica debe llevar a un procedimiento del [plan de mantenimiento](plan-mantenimiento.md): revisar `tomcat.log`, ejecutar `verificar.sh`, reiniciar con `arrancar.sh` o restaurar un respaldo.

### 5.3 Decisiones pendientes para instalarlo

1. **Dónde instalar Prometheus y Grafana:** en el servidor compartido (consume memoria y requiere aprobación del dueño) o en otro equipo del equipo con acceso al servidor.
2. **Cómo se autentica Prometheus:** `/actuator/prometheus` exige un token de administrador, y el token dura 12 horas. Hay que definir una credencial para Prometheus que no caduque, sin abrir el endpoint al público.
3. **Canal de las alertas:** el correo necesita un servicio externo de envío. Usarlo requiere aprobación, por la regla de costo cero y de no enviar datos fuera sin permiso. Sin canal externo, las alertas se ven solo en el panel de Grafana.

## 6. Lo que no está cubierto

- Trazas distribuidas.
- Monitoreo de la CPU y la RAM del servidor completo.
- Consultas lentas de la base de datos.
- La instalación de Prometheus y Grafana, y el canal de alertas (diseño en la sección 5).
- Pruebas de carga, necesarias para el KPI 9.
