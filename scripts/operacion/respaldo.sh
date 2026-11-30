#!/usr/bin/env bash
set -euo pipefail

echo "== $(date -Is) $(basename "$0")"

BASE="$HOME/opt/mariadb/usr"
DESTINO="${RESPALDO_DIR:-$HOME/respaldos/agroconecta}"
OPCIONES="${RESPALDO_CNF:-$HOME/.config/agroconecta/respaldo.cnf}"
DIAS="${RESPALDO_DIAS:-14}"
export LD_LIBRARY_PATH="$BASE/lib/x86_64-linux-gnu"

if [ ! -r "$OPCIONES" ]; then
    echo "No existe el archivo de credenciales $OPCIONES" >&2
    exit 1
fi

mkdir -p "$DESTINO"
chmod 700 "$DESTINO"
umask 077

ARCHIVO="$DESTINO/agroconecta-$(date +%F-%H%M).sql.gz"
"$BASE/bin/mariadb-dump" --defaults-extra-file="$OPCIONES" \
    --single-transaction --routines --triggers --events agroconecta | gzip -9 > "$ARCHIVO.tmp"
mv "$ARCHIVO.tmp" "$ARCHIVO"

find "$DESTINO" -name 'agroconecta-*.sql.gz' -mtime +"$DIAS" -delete

echo "Respaldo creado: $ARCHIVO ($(du -h "$ARCHIVO" | cut -f1))"
