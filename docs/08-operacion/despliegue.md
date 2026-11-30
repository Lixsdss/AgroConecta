# Despliegue de AgroConecta (servidor compartido)

Guía de operación del despliegue inicial descrito en el [ADR-005](../06-decisiones/ADR-005-destino-de-despliegue.md). Todo corre en el espacio de un usuario sin permisos de administrador, así que no se usa `sudo` ni `apt`.

## 1. Componentes y rutas

| Componente | Versión | Ruta en el servidor | Puerto |
|---|---|---|---|
| OpenJDK | 21.0.13 | `~/opt/jdk21/usr/lib/jvm/java-21-openjdk-amd64` | — |
| MariaDB | 10.11.14 | `~/opt/mariadb` (configuración en `~/opt/mariadb/my.cnf`) | 3307, solo `127.0.0.1` |
| Datos de MariaDB | — | `~/datos/mariadb/data` | — |
| Tomcat | 11.0.29 | `~/opt/tomcat` | 8080 (HTTP), 8005 y 8009 (administración) |
| WAR | 0.0.1-SNAPSHOT | `~/opt/tomcat/webapps/ROOT.war` (copia de `~/agroconecta/`) | — |
| Variables de entorno | — | `~/agroconecta/entorno.sh` (permisos 600) | — |
| Registro de Tomcat | — | `~/agroconecta/tomcat.log` | — |

Los paquetes de origen están en `~/db-descargas` (MariaDB y MySQL) y en `~/descargas/java-tomcat` (OpenJDK y Tomcat), con sus sumas SHA-256 y SHA-512. Antes de instalar otra versión, verifica la suma.

## 2. Instalación (ya hecha)

1. Extraer los paquetes sin `sudo`:
   ```bash
   dpkg-deb -x <paquete>.deb <destino>
   tar -xzf apache-tomcat-11.0.29.tar.gz -C ~/opt/tomcat --strip-components=1
   ```
   Para MariaDB se extrajeron `mariadb-server-core`, `mariadb-server`, `mariadb-common`, `mariadb-client-core`, `mariadb-client`, `libmariadb3`, `libncurses6`, `libnuma1` y `liburing2`.
2. Inicializar los datos de MariaDB con `mariadb-install-db`, usando `--defaults-file` y `--basedir` de `~/opt/mariadb/usr`. El paso previo es tener `mariadb-client-core` extraído, porque ahí está `my_print_defaults`.
3. Crear la base `agroconecta` (y `agroconecta_test`) con `utf8mb4_unicode_ci`, y el usuario `agroconecta_app` con `ALL PRIVILEGES` sobre esas bases. Estos pasos los ejecuta una persona con la contraseña de `root`, nunca el agente.
4. Crear `~/agroconecta/entorno.sh` con `JAVA_HOME`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `SPRING_PROFILES_ACTIVE`, `SPRING_JPA_DATABASE_PLATFORM` y `TZ`. Luego `chmod 600`.

## 3. Arranque y parada

La forma recomendada es usar los scripts de `~/agroconecta/scripts/`, descritos en [plan-mantenimiento.md](plan-mantenimiento.md):
```bash
~/agroconecta/scripts/arrancar.sh       # arranca MariaDB y Tomcat si no corren, y espera la salud
~/agroconecta/scripts/detener.sh        # detiene Tomcat; con --con-base también MariaDB
~/agroconecta/scripts/verificar.sh      # procesos, salud, disco y último respaldo
```

Los comandos manuales equivalentes son estos.

Iniciar MariaDB (en segundo plano, sin sesión propia):
```bash
export LD_LIBRARY_PATH=~/opt/mariadb/usr/lib/x86_64-linux-gnu
nohup setsid ~/opt/mariadb/usr/sbin/mariadbd --defaults-file=$HOME/opt/mariadb/my.cnf --user=$USER > ~/datos/mariadb/logs/arranque.log 2>&1 < /dev/null &
```

Iniciar Tomcat con las variables de entorno y memoria limitada:
```bash
set -a; . ~/agroconecta/entorno.sh; set +a
export CATALINA_OPTS="-Xmx1024m"
nohup setsid ~/opt/tomcat/bin/catalina.sh run > ~/agroconecta/tomcat.log 2>&1 < /dev/null &
```

Detener, buscando primero el PID con `ps`:
```bash
ps -eo pid,args | grep '[o]rg.apache.catalina.startup.Bootstrap'   # Tomcat
ps -eo pid,args | grep '[s]bin/mariadbd'                           # MariaDB
kill <PID>
```
No uses `pkill -f` ni `pgrep -f '[c]atalina'` dentro de un comando enviado por SSH: el patrón coincide con el propio comando remoto, que contiene `catalina.sh`, y da un falso positivo. Eso detuvo a medias el despliegue del 30 de noviembre de 2026.

## 3.1 Publicación en el dominio

La aplicación se publica en `https://s5.apioai.online/`. La cadena de acceso es:

```
Internet → 443 (TLS, proxy del host del dueño) → puerto 8024 de este contenedor → 8080 (Tomcat)
```

- El certificado es de Let's Encrypt y vence el 12 de febrero de 2027. Hay que renovarlo antes de esa fecha, en el host del dueño.
- El puerto 8024 lo configuró Hermes como reenvío hacia el 8080 de Tomcat. Los detalles de esa configuración hay que confirmarlos por escrito con el dueño.
- No cambies el puerto de Tomcat para publicar: el reenvío depende de que Tomcat siga en el 8080.

Para comprobar la publicación desde fuera:
```bash
curl -s https://s5.apioai.online/actuator/health    # debe devolver "status":"UP"
```

## 4. Verificación

```bash
curl -s localhost:8080/actuator/health          # debe devolver "status":"UP"
grep -E "Started |APPLICATION FAILED|Caused by" ~/agroconecta/tomcat.log | tail -3
grep -E "Successfully validated|Schema .* is up to date" ~/agroconecta/tomcat.log | tail -2
```

Para comprobar la base de datos, con el usuario de la aplicación:
```bash
LD_LIBRARY_PATH=~/opt/mariadb/usr/lib/x86_64-linux-gnu ~/opt/mariadb/usr/bin/mariadb -h 127.0.0.1 -P 3307 -u agroconecta_app -p agroconecta -e "SELECT 1 AS conecta;"
```

Para comprobar el planificador de eventos, con `root`: `SELECT @@event_scheduler;` debe devolver `ON`.

## 5. Problemas resueltos (para no repetirlos)

- **Error `libncurses.so.6` o `libnuma.so.1` no encontrado:** las librerías no están en el sistema. Extrae `libncurses6`, `libnuma1` y `liburing2` en la carpeta de MariaDB y define `LD_LIBRARY_PATH`.
- **`FATAL ERROR: Could not find my_print_defaults`:** extrae `mariadb-client-core`.
- **`InternalError: Error loading java.security file`:** los paquetes de Ubuntu enlazan `conf/` y `lib/security` a `/etc/java-21-openjdk`, que no existe sin `root`. Se corrigieron los enlaces para que apunten a `~/opt/jdk21/etc/java-21-openjdk`.
- **`JWT_SECRET debe tener al menos 32 bytes`:** genera un valor nuevo con `openssl rand -base64 48 | tr -d '\n'` y reemplázalo en `entorno.sh`. No lo pegues en ningún chat ni archivo del repositorio.
- **`ss: command not found`:** el servidor no tiene `ss`. Para ver si un puerto está libre, usa `(echo > /dev/tcp/127.0.0.1/8080) 2>/dev/null && echo ocupado || echo libre`.

## 6. Pendientes antes de dar el despliegue por cerrado

1. **Acceso público.** Hecho: la aplicación responde en `https://s5.apioai.online/`.
2. **HTTPS.** Hecho en el dominio, con certificado de Let's Encrypt. Pendiente: dejar por escrito la configuración del proxy y la fecha de renovación.
3. **Compresión gzip** en el conector de Tomcat o en el proxy. Pendiente: medirla con una petición real.
4. **Monitor externo** gratuito que consulte `https://s5.apioai.online/actuator/health`. Pendiente.
5. **Respaldo.** Un `mysqldump` diario de `agroconecta` guardado fuera de la carpeta de datos, con prueba de restauración en `agroconecta_test`. Sin esto el despliegue no está completo.
6. **Zona horaria del servidor de base de datos** en `America/Lima`, para que el evento de las 06:00 corra a la hora local.
7. **Revisar `SPRING_JPA_DATABASE_PLATFORM`.** Hibernate avisa que la propiedad ya no es necesaria para la versión detectada. Hay que probar si puede quitarse sin romper el arranque.
8. **Dueño del servidor.** Confirmar por escrito el permiso, los límites de memoria y CPU, y el compromiso de no afectar al otro agente del servidor.
