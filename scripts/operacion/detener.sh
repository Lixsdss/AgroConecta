#!/usr/bin/env bash
set -euo pipefail

pid_de() {
    ps -eo pid=,args= | awk -v patron="$1" '$0 ~ patron {print $1; exit}'
}

esperar_fin() {
    local pid="$1"
    for _ in $(seq 1 60); do
        kill -0 "$pid" 2>/dev/null || return 0
        sleep 1
    done
    return 1
}

detener() {
    local nombre="$1" patron="$2" pid
    pid="$(pid_de "$patron")"
    if [ -z "$pid" ]; then
        echo "$nombre ya estaba detenido"
        return 0
    fi
    kill "$pid"
    if esperar_fin "$pid"; then
        echo "$nombre detenido (PID $pid)"
    else
        echo "$nombre no se detuvo en 60 s (PID $pid)" >&2
        exit 1
    fi
}

detener "Tomcat" '[o]rg\.apache\.catalina\.startup\.Bootstrap'

if [ "${1:-}" = "--con-base" ]; then
    detener "MariaDB" '[s]bin/mariadbd'
fi
