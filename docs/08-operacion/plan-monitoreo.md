# Plan de monitoreo de AgroConecta

Este plan define qué se mide, con qué fuente y con qué frecuencia, para la aplicación desplegada en `https://s5.apioai.online/`. Describe también lo que todavía no se puede medir.

## 1. Pilares y herramientas

| Pilar | Qué registra | Herramienta | Estado |
|---|---|---|---|
| Logs | Eventos normales (INFO), advertencias (WARN) y fallos (ERROR) | Logback con `logback-spring.xml`; en producción, archivo rotativo | Implementado |
| Métricas | Tiempo de respuesta, solicitudes, memoria, CPU, conexiones a la base | Micrometer, expuesto en `/actuator/prometheus` | Implementado; la recolección y los gráficos no están instalados |
| Disponibilidad | Si la aplicación responde | `/actuator/health` (público) consultado por un monitor externo | Monitor externo pendiente de crear |
| Trazas | Seguimiento de una petición de principio a fin | — | No implementado |

## 2. Acceso a los endpoints

- `/actuator/health`: público. Solo devuelve el estado, para el monitor externo.
- `/actuator/metrics`, `/actuator/prometheus` y `/actuator/loggers`: requieren un token de rol `ADMINISTRADOR`.
- `/actuator/beans`: solo en desarrollo. No se expone en producción.

El dueño del servidor debe bloquear en su proxy todo lo que empiece con `/actuator/` excepto `/actuator/health`. Así un atacante no llega a la aplicación para probar esos endpoints.

## 3. Indicadores (KPIs)

| # | Indicador | Meta | Cómo se mide | Fuente | Estado |
|---|---|---|---|---|---|
| 1 | Disponibilidad | > 99 % mensual | Porcentaje de comprobaciones correctas de `/actuator/health` | Monitor externo (UptimeRobot) | Pendiente de crear |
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
- **Monitor externo:** UptimeRobot consulta `https://s5.apioai.online/actuator/health` cada 5 minutos y avisa si no responde.
- **Grafana y alertas por correo:** no están instalados. Instalar Prometheus y Grafana en el servidor compartido consume memoria y requiere aprobación. Las alertas por correo necesitan un servicio externo de envío, que no cumple la regla de costo cero. Quedan pendientes de decisión.

### 4.3 Frecuencia

| Frecuencia | Qué se revisa |
|---|---|
| Tiempo real | Disponibilidad (monitor externo, cada 5 minutos) |
| Diaria | Eventos ERROR en los logs; disco; errores HTTP del día |
| Semanal | KPIs 2, 3, 4, 5, 6 y 8; tendencia de uso (KPI 10); avisos WARN de precios |
| Mensual | Disponibilidad del mes (KPI 1); revisar la meta de usuarios concurrentes con la prueba de carga |

## 5. Lo que no está cubierto

- Trazas distribuidas.
- Monitoreo de la CPU y la RAM del servidor completo.
- Consultas lentas de la base de datos.
- Grafana, Prometheus y alertas, pendientes de decisión.
- Pruebas de carga, necesarias para el KPI 9.
