#!/usr/bin/env bash
set -euo pipefail

echo "== $(date -Is) $(basename "$0")"

BASE_DB="$HOME/opt/mariadb/usr"
TOMCAT="$HOME/opt/tomcat"
ENTORNO="$HOME/agroconecta/entorno.sh"

pid_de() {
    ps -eo pid=,args= | awk -v patron="$1" '$0 ~ patron {print $1; exit}'
}

puerto_abierto() {
    (echo > "/dev/tcp/127.0.0.1/$1") 2>/dev/null
}

if [ -z "$(pid_de '[s]bin/mariadbd')" ]; then
    LD_LIBRARY_PATH="$BASE_DB/lib/x86_64-linux-gnu" nohup setsid "$BASE_DB/sbin/mariadbd" \
        --defaults-file="$HOME/opt/mariadb/my.cnf" --user="$(id -un)" \
        > "$HOME/datos/mariadb/logs/arranque.log" 2>&1 < /dev/null &
    for _ in $(seq 1 30); do
        puerto_abierto 3307 && break
        sleep 1
    done
    if ! puerto_abierto 3307; then
        echo "MariaDB no arrancó en 30 s" >&2
        exit 1
    fi
    echo "MariaDB arrancado"
else
    echo "MariaDB ya estaba en marcha"
fi

if [ -z "$(pid_de '[o]rg\.apache\.catalina\.startup\.Bootstrap')" ]; then
    set -a
    . "$ENTORNO"
    set +a
    export CATALINA_OPTS="${CATALINA_OPTS:--Xmx1024m}"
    nohup setsid "$TOMCAT/bin/catalina.sh" run > "$HOME/agroconecta/tomcat.log" 2>&1 < /dev/null &
    echo "Tomcat arrancado"
else
    echo "Tomcat ya estaba en marcha"
fi

for _ in $(seq 1 60); do
    if [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:8080/actuator/health)" = "200" ]; then
        echo "Aplicación disponible"
        exit 0
    fi
    sleep 2
done
echo "La aplicación no respondió en 120 s; revisa $HOME/agroconecta/tomcat.log" >&2
exit 1
