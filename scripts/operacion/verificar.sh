#!/usr/bin/env bash
set -uo pipefail

echo "== $(date -Is) $(basename "$0")"

RESPALDOS="${RESPALDO_DIR:-$HOME/respaldos/agroconecta}"
estado=0

pid_de() {
    ps -eo pid=,args= | awk -v patron="$1" '$0 ~ patron {print $1; exit}'
}

for proceso in "MariaDB|[s]bin/mariadbd" "Tomcat|[o]rg\.apache\.catalina\.startup\.Bootstrap"; do
    nombre="${proceso%%|*}"
    patron="${proceso#*|}"
    pid="$(pid_de "$patron")"
    if [ -n "$pid" ]; then
        echo "$nombre: en marcha (PID $pid)"
    else
        echo "$nombre: detenido"
        estado=1
    fi
done

codigo="$(curl -s -o /dev/null -w '%{http_code}' localhost:8080/actuator/health)"
if [ "$codigo" = "200" ]; then
    echo "Salud: UP"
else
    echo "Salud: respuesta $codigo"
    estado=1
fi

uso="$(df -P "$HOME" | awk 'NR == 2 {gsub("%", "", $5); print $5}')"
echo "Disco usado: ${uso} %"
if [ "$uso" -ge 80 ]; then
    echo "Aviso: queda menos del 20 % de disco libre"
    estado=1
fi

ultimo="$(ls -1t "$RESPALDOS"/agroconecta-*.sql.gz 2>/dev/null | head -1)"
if [ -n "$ultimo" ]; then
    echo "Último respaldo: $(basename "$ultimo")"
else
    echo "Sin respaldos en $RESPALDOS"
    estado=1
fi

exit "$estado"
