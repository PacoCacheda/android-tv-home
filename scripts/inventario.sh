#!/bin/bash
# Inventario de SOLO LECTURA del Mi Box 3. No instala, borra ni cambia nada en la tele.
# Uso: bash inventario.sh IP_DE_LA_TELE
if [ -z "$1" ]; then echo "Uso: bash inventario.sh IP_DE_LA_TELE"; exit 1; fi
if ! command -v adb >/dev/null 2>&1; then
  echo "Falta adb. Instálalo con: brew install --cask android-platform-tools"; exit 1
fi
TV="$1:5555"
SALIDA="$(cd "$(dirname "$0")" && pwd)/inventario_mibox.txt"

adb connect "$TV"
echo "Mira la tele y acepta el permiso de depuración si aparece (espero hasta 60 s)..."
ok=0
for _ in $(seq 1 30); do
  if [ "$(adb -s "$TV" get-state 2>/dev/null)" = "device" ]; then ok=1; break; fi
  sleep 2
  adb connect "$TV" >/dev/null 2>&1
done
if [ $ok -ne 1 ]; then
  echo "No he podido conectar. Copia esto y pásaselo a Claude:"; adb devices; exit 1
fi

s() { echo; echo "=== $1 ==="; shift; adb -s "$TV" shell "$@" </dev/null 2>&1; }
{
  echo "Inventario Mi Box 3 - $(date)"
  s "Modelo" getprop ro.product.model
  s "Android" getprop ro.build.version.release
  s "Arquitectura" getprop ro.product.cpu.abilist
  s "Memoria" "head -5 /proc/meminfo"
  s "Almacenamiento" df -h /data
  s "Resolucion" wm size
  s "Densidad" wm density
  s "Pantalla de inicio actual" "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
  s "Apps instaladas por el usuario" pm list packages -3
  s "Apps de sistema" pm list packages -s
  s "Apps ya desactivadas" pm list packages -d
  s "Uso de memoria por app" "dumpsys -t 30 meminfo | head -60"
} > "$SALIDA"
adb disconnect "$TV" >/dev/null
echo "Listo: $SALIDA"
