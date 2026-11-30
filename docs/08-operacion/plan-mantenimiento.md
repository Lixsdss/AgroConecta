# Plan de mantenimiento de AgroConecta

Plan de mantenimiento de la aplicación desplegada en `https://s5.apioai.online/` (ver [ADR-005](../06-decisiones/ADR-005-destino-de-despliegue.md) y [despliegue.md](despliegue.md)). El servidor es compartido y no tenemos permisos de administrador: todo se hace en el espacio del usuario, sin `sudo`.

## 1. Tipos de mantenimiento

| Tipo | Objetivo | Ejemplos en AgroConecta |
|---|---|---|
| Correctivo | Corregir fallos ya ocurridos | Arreglar un error 500 visto en `tomcat.log`; restaurar la base desde un respaldo; volver al WAR anterior si un despliegue falla |
| Preventivo | Evitar fallos antes de que ocurran | Respaldo diario de la base; revisar disco, procesos y salud con `verificar.sh`; revisar los eventos ERROR y WARN; renovar el certificado antes de que venza |
| Adaptativo | Ajustar el sistema a cambios del entorno | Actualizar Java 21, Tomcat 11 o MariaDB 10.11 por parches de seguridad; adaptar la configuración si cambia el servidor o el dominio |
| Perfectivo | Mejorar lo que ya funciona | Agregar pruebas, mejorar mensajes y pantallas, optimizar consultas lentas, ampliar el monitoreo |

## 2. Scripts de operación

Los scripts están en `scripts/operacion/` del repositorio y se copian a `~/agroconecta/scripts/` en el servidor, con permisos 700.

| Script | Qué hace | Cambia algo |
|---|---|---|
| `verificar.sh` | Comprueba que MariaDB y Tomcat estén en marcha, que `/actuator/health` responda `UP`, el uso de disco (aviso desde 80 %) y la fecha del último respaldo. Termina con código 1 si algo falla. | No |
| `respaldo.sh` | Crea un respaldo comprimido de `agroconecta` con `mariadb-dump`, incluidos triggers, rutinas y eventos, y borra los de más de 14 días | Sí: crea y borra archivos de respaldo |
| `detener.sh` | Detiene Tomcat. Con `--con-base` también detiene MariaDB | Sí: detiene servicios |
| `arrancar.sh` | Arranca MariaDB (si no corre) y Tomcat (si no corre) con `entorno.sh`, y espera a que la aplicación responda | Sí: arranca servicios |

Los scripts buscan los procesos con `ps` y un patrón que no coincide con su propio texto. No usan `pgrep -f`, porque por SSH coincide con el comando que lo ejecuta y da falsos positivos.

## 3. Respaldos

### 3.1 Política

| Aspecto | Valor |
|---|---|
| Qué se respalda | La base `agroconecta` completa: tablas, datos, triggers, rutinas y eventos |
| Qué no se respalda | El WAR (se reconstruye desde Git) y `entorno.sh` (lo guarda el responsable, fuera del repositorio) |
| Frecuencia | Diaria |
| Retención en el servidor | 14 días |
| Copia fuera del servidor | Semanal, en el equipo del responsable |
| Ubicación en el servidor | `~/respaldos/agroconecta/`, con permisos 700; cada archivo con permisos 600 |
| Formato | `agroconecta-AAAA-MM-DD-HHMM.sql.gz` |

### 3.2 Credenciales

`respaldo.sh` lee las credenciales de `~/.config/agroconecta/respaldo.cnf`, que crea el responsable con permisos 600:

```ini
[client]
user=agroconecta_app
password=CONTRASEÑA_DEL_USUARIO
host=127.0.0.1
port=3307
```

El script no muestra la contraseña ni la escribe en el registro.

### 3.3 Restauración

Restaurar borra y vuelve a crear las tablas de la base destino. Por eso:
- La prueba de restauración se hace siempre en `agroconecta_test`, nunca en `agroconecta`.
- La ejecuta una persona del equipo, no el agente.

```bash
LD_LIBRARY_PATH=~/opt/mariadb/usr/lib/x86_64-linux-gnu
gunzip -c ~/respaldos/agroconecta/agroconecta-AAAA-MM-DD-HHMM.sql.gz \
  | ~/opt/mariadb/usr/bin/mariadb --defaults-extra-file=~/.config/agroconecta/respaldo.cnf agroconecta_test
```

Para comprobar la restauración, se cuentan las filas de algunas tablas en las dos bases (por ejemplo `usuarios`, `publicaciones` y `transacciones`) y deben coincidir.

Para restaurar `agroconecta` en producción: detener Tomcat con `detener.sh`, restaurar sobre `agroconecta`, y arrancar con `arrancar.sh`. Solo se hace por una falla real y con acuerdo del equipo.

## 4. Tareas programadas

Las tareas automáticas se programan con cron, con el crontab del usuario `compa`. El archivo está en el repositorio, `scripts/operacion/compa.crontab`, y se copia a `~/agroconecta/scripts/compa.crontab`:

```
0 8 * * *  respaldo.sh   -> ~/agroconecta/logs/cron-respaldo.log
30 8 * * * verificar.sh  -> ~/agroconecta/logs/cron-verificar.log
@reboot    sleep 30 && arrancar.sh -> ~/agroconecta/logs/cron-arranque.log
```

- **Hora:** el contenedor está en UTC. `0 8 * * *` corresponde a las 3:00 de Lima (UTC−5) y `30 8 * * *` a las 3:30.
- **Instalación de cron:** la hace el dueño del servidor, con root: instalar el paquete `cron`, arrancar el servicio y añadir en el cron del host una línea `@reboot` que vuelva a arrancar cron cuando se reinicie el contenedor.
- **Cargar las tareas:** con cron instalado, `compa` las carga sin root: `crontab ~/agroconecta/scripts/compa.crontab`, y las revisa con `crontab -l`.
- **Evidencia:** cada script escribe la fecha y su nombre al empezar, así que los registros de `~/agroconecta/logs/` muestran cada ejecución.

| Tarea | Frecuencia | Cómo | Responsable |
|---|---|---|---|
| Respaldo de la base | Diaria, 3:00 de Lima | cron → `respaldo.sh` | Automático |
| Verificación de salud, disco y respaldos | Diaria, 3:30 de Lima | cron → `verificar.sh` | Automático; el equipo revisa el registro |
| Arranque tras un reinicio | Al iniciar cron | cron `@reboot` → `arrancar.sh` | Automático |
| Disponibilidad externa (opcional) | Cada 5 minutos | Monitor externo sobre `/actuator/health` | Equipo, si se usa |
| Copia del respaldo fuera del servidor | Semanal | Copiar el último archivo de `~/respaldos/agroconecta/` al equipo del responsable | Equipo |
| Prueba de restauración | Mensual | Sección 3.3, sobre `agroconecta_test` | Equipo |
| Revisión de eventos ERROR y WARN | Semanal | `grep -E " ERROR | WARN " ~/agroconecta/tomcat.log` | Equipo |
| Revisión de dependencias con parches | Mensual | Revisar versiones de Spring Boot, Java, Tomcat y MariaDB | Equipo |
| Renovación del certificado | Antes del 12 de febrero de 2027 | En el proxy del dueño del servidor | Dueño del servidor |

## 5. Procedimientos

### 5.1 Nuevo despliegue

1. Construir el WAR desde `develop` y copiarlo al servidor con un nombre temporal fuera de `webapps`.
2. Verificar la suma SHA-256 en los dos lados.
3. Guardar el WAR actual en `~/agroconecta/respaldo/`.
4. `detener.sh`, reemplazar `~/opt/tomcat/webapps/ROOT.war`, borrar la carpeta `ROOT` descomprimida, y `arrancar.sh`.
5. `verificar.sh` y comprobar el dominio.

### 5.2 Volver a la versión anterior

1. `detener.sh`.
2. Copiar el WAR guardado en `~/agroconecta/respaldo/` sobre `ROOT.war` y borrar la carpeta `ROOT`.
3. `arrancar.sh` y `verificar.sh`.

### 5.3 Después de un reinicio del servidor

Con cron en marcha, la tarea `@reboot` espera 30 segundos y ejecuta `arrancar.sh`, que arranca MariaDB y luego Tomcat. Después se revisa `~/agroconecta/logs/cron-arranque.log` y se ejecuta `verificar.sh`. Si cron no estuviera corriendo, hay que ejecutar `arrancar.sh` a mano.

## 6. Pendientes

1. **Instalar cron en el contenedor** (dueño del servidor, con root) y cargar `compa.crontab`.
2. **Primera ejecución automática** del respaldo y de la verificación, comprobada en los registros.
3. **Primera prueba de restauración** en `agroconecta_test`.
4. **Primera copia del respaldo fuera del servidor.**
