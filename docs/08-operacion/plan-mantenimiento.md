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

El servidor **no tiene cron** (no existe `crontab` en el contenedor). Por eso las tareas automáticas no están programadas todavía; la forma de programarlas está pendiente de decisión (sección 6).

| Tarea | Frecuencia | Cómo | Responsable |
|---|---|---|---|
| Respaldo de la base | Diaria | `respaldo.sh` | Programación pendiente |
| Verificación de salud, disco y respaldos | Diaria | `verificar.sh` | Programación pendiente |
| Disponibilidad externa | Cada 5 minutos | Monitor externo sobre `/actuator/health` | Equipo (monitor por crear) |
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

Como no hay cron, nada arranca solo. Hay que ejecutar `arrancar.sh` a mano y luego `verificar.sh`.

## 6. Pendientes

1. **Programar las tareas automáticas.** Opciones sin cron en el contenedor:
   - Que el dueño del servidor las programe en el host (la opción más robusta).
   - Un proceso propio en el contenedor que espere hasta la hora y ejecute los scripts (se pierde si el contenedor se reinicia).
   - Ejecutarlas desde el equipo de una persona del equipo por SSH (depende de que ese equipo esté encendido).
2. **Primer respaldo y primera prueba de restauración**, después de crear `respaldo.cnf`.
3. **Primera copia del respaldo fuera del servidor.**
4. **Arranque automático tras un reinicio**, con la misma decisión del punto 1.
