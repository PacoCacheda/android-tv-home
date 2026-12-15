#!/bin/bash
# Deshace la limpieza del Mi Box 3 hecha el 15-12-2026.
# Uso: bash restaurar.sh IP_DE_LA_TELE   (necesita adb)
#
# Estaban desactivadas ANTES y no se tocan:
#   camera2, play.games, com.google.android.tv, tv.remote.service, youtube.tvmusic, netflix.ninja
# Plex (version 10.30.7.4190) se desinstalo: se recupera desde la tienda de la tele.
[ -n "$1" ] || { echo "Uso: bash restaurar.sh IP_DE_LA_TELE"; exit 1; }
TV="$1:5555"
command -v adb >/dev/null 2>&1 || { echo "Falta adb. En Mac: brew install --cask android-platform-tools"; exit 1; }
adb connect "$TV"
echo "Acepta el permiso en la tele si aparece (espero hasta 60 s)..."
for _ in $(seq 1 30); do
  [ "$(adb -s "$TV" get-state 2>/dev/null)" = "device" ] && break
  sleep 2; adb connect "$TV" >/dev/null 2>&1
done
[ "$(adb -s "$TV" get-state 2>/dev/null)" = "device" ] || { echo "No he podido conectar."; exit 1; }
for p in \
  com.miui.tv.analytics \
  tv.alphonso.alphonso_eula \
  com.mitv.tvhome.atv \
  com.mitv.tvhome.michannel \
  com.xm.webcontent \
  com.google.android.feedback \
  com.google.android.tv.bugreportsender \
  com.android.printspooler \
  com.google.android.videos \
  com.mitv.milinkservice
do
  adb -s "$TV" shell pm enable --user 0 "$p" </dev/null
done
# Pantalla de inicio de Google otra vez como oficial (la nueva queda instalada sin usarse)
adb -s "$TV" shell pm enable --user 0 com.google.android.tvlauncher </dev/null
adb -s "$TV" shell cmd package set-home-activity --user 0 com.google.android.tvlauncher/.MainActivity </dev/null
echo "Hecho."
