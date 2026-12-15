#!/bin/bash
# Instala la pantalla de inicio y su tema, desactiva las apps sobrantes y pone la nueva como oficial.
# Uso: bash instalar.sh IP_DE_LA_TELE            todo
#      bash instalar.sh IP_DE_LA_TELE solo-tema  solo reenvia tema/config.json y el fondo
# Pensado para el Xiaomi Mi Box 3 (MIBOX3) con Android TV 9. No desinstala nada.
set -u
[ -n "${1:-}" ] || { echo "Uso: bash instalar.sh IP_DE_LA_TELE [solo-tema]"; exit 1; }
command -v adb >/dev/null 2>&1 || { echo "Falta adb. En Mac: brew install --cask android-platform-tools"; exit 1; }
TV="$1:5555"; MODO="${2:-todo}"; AQUI="$(cd "$(dirname "$0")/.." && pwd)"
APK="$AQUI/launcher/app/build/outputs/apk/release/app-release.apk"
APP=com.gathin.tvhome; GOOGLE=com.google.android.tvlauncher; DESTINO=/sdcard/Android/data/$APP/files
t() { adb -s "$TV" shell "$@" </dev/null; }
adb connect "$TV"; echo "Acepta el permiso en la tele si aparece (espero hasta 60 s)..."
for _ in $(seq 1 30); do [ "$(adb -s "$TV" get-state 2>/dev/null)" = device ] && break; sleep 2; adb connect "$TV" >/dev/null 2>&1; done
[ "$(adb -s "$TV" get-state 2>/dev/null)" = device ] || { echo "No he podido conectar."; exit 1; }
MODELO="$(t getprop ro.product.model | tr -d '\r')"
[ "$MODELO" = MIBOX3 ] || { echo "Esta tele es '$MODELO', no un MIBOX3. No sigo."; exit 1; }

if [ "$MODO" != solo-tema ]; then
  [ -f "$APK" ] || { echo "Falta la app. Compilala antes (ver README)."; exit 1; }
  adb -s "$TV" install -r "$APK" || {
    echo "No se ha instalado. Si dice INSTALL_FAILED_UPDATE_INCOMPATIBLE, la app se compilo con otra clave:"
    echo "ejecuta restaurar.sh, desinstala $APP y vuelve a empezar."; exit 1; }
  t pm grant $APP android.permission.READ_TV_LISTINGS
fi
t mkdir -p $DESTINO
adb -s "$TV" push "$AQUI/tema/config.json" $DESTINO/config.json && adb -s "$TV" push "$AQUI/tema/wallpaper.jpg" $DESTINO/wallpaper.jpg || { echo "No se ha podido enviar el tema."; exit 1; }
t "echo -n $(date +%s) > $DESTINO/theme_revision; am force-stop $APP"
[ "$MODO" = solo-tema ] && { t input keyevent KEYCODE_HOME; echo "Tema enviado."; exit 0; }

t am start -W -n $APP/.MainActivity | grep -q 'Status: ok' || { echo "La pantalla nueva no arranca. No he desactivado nada."; exit 1; }
grep -vE '^[[:space:]]*(#|$)' "$AQUI/scripts/apps_desactivadas.txt" | while read -r p; do t pm disable-user --user 0 "$p"; done
t pm disable-user --user 0 $GOOGLE
t cmd package set-home-activity --user 0 $APP/.MainActivity
INICIO="$(t cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
case "$INICIO" in
  $APP/*) t input keyevent KEYCODE_HOME; echo "Listo. Desactiva la depuracion USB cuando termines." ;;
  *) echo "Inicio no ha cambiado ($INICIO). Recupero la pantalla de Google."
     t pm enable --user 0 $GOOGLE; t cmd package set-home-activity --user 0 $GOOGLE/.MainActivity; exit 1 ;;
esac
