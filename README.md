# Android TV Home

> Rediseño de la pantalla de inicio de un televisor Android.
> Sin root. Reversible. Medido antes y después.

[![Licencia MIT](https://img.shields.io/badge/licencia-MIT-6E5BE8?style=flat-square)](LICENSE)
![Android TV 9](https://img.shields.io/badge/Android_TV-9-3ECF8E?style=flat-square)

*[English version](README-EN.md)*

![Maqueta de la pantalla de inicio](docs/maqueta.png)

*Maqueta con nombres y portadas inventados. En la tele aparecen las apps instaladas y el contenido que comparten.*

Diseño modelos operativos para organizaciones. Aquí apliqué el mismo método a un aparato de casa: medir cómo funciona,
decidir qué sobra, probar el cambio en condiciones reales y dejar siempre una vuelta atrás.

## El problema

Un Xiaomi Mi Box 3 con 2 GB de memoria cuya pantalla de inicio era la app que más gastaba, con promociones y apps
preinstaladas por acuerdos comerciales. El aparato funcionaba; lo que fallaba era la experiencia.

## Resultado

| | Antes | Después |
|---|---|---|
| Memoria de la pantalla de inicio | 157 MB | 53 MB, con imágenes de contenido |
| Fotogramas con retraso al moverse entre apps | 76 % en la primera versión con contenido | 0 % tras ajustar los efectos |
| Espacio libre | 1,7 GB | 1,9 GB, tras desinstalar una app sin uso |

Son lecturas puntuales en un solo aparato, no una prueba de rendimiento.

**Lo que no salió como esperaba:** desactivar diez apps apenas cambió la memoria disponible (de 1.004 a 1.008 MB). Redujo
el rastreo y las promociones, pero el ahorro vino de sustituir la pantalla de inicio. Sin medir, habría atribuido la
mejora a lo que no era.

## Decisiones de diseño

- **Medir antes de tocar.** El primer paso fue un inventario de solo lectura. De ahí salió qué cambiar primero.
- **Desactivar, no borrar.** Las apps de fábrica siguen en el aparato y un script las recupera. Equivocarse sale barato.
- **Preguntar a los datos antes de programar.** Una [app de prueba](herramientas/sonda) contó qué comparte cada app antes
  de construir nada. Seis de las nueve compartían contenido, y eso justificó el trabajo.
- **Lo personal primero.** Se muestra lo que está a medias y después el canal más propio de cada app, como "Mi lista" o
  "Suscripciones". Las recomendaciones genéricas van al final.
- **Fluidez antes que efectos.** Se retiraron los efectos decorativos que el aparato no movía bien.
- **Conservar la accesibilidad.** El lector de pantalla y el control por voz se mantienen, aunque no se usaran.

## Cómo llega el contenido a la pantalla

```mermaid
flowchart LR
    A[Apps instaladas] -->|lo que está a medias| B[Seguir viendo]
    A -->|listas y recomendaciones| C[Canales]
    B --> D[Selección por app<br/>hasta 8 títulos, sin repetir]
    C --> D
    D --> E[Pantalla de inicio]
    E -->|OK| F[Abre el título<br/>en su propia app]
```

Android TV ofrece esas dos fuentes, pero cada app decide qué publica. Esto es lo que se encontró en diciembre de 2026:

| App | Seguir viendo | Canales |
|---|---|---|
| Disney+ | Sí | Recomendaciones y Mi lista |
| Prime Video | Poco | Destacados |
| DAZN | Solo novedades | Recomendaciones |
| SkyShowtime | No | Destacados |
| Apple TV | No | Producciones propias |
| YouTube | No | Suscripciones, recomendados y tendencias |
| Atresplayer, Kodi y JustWatch | No | No |

## Límites

- Solo se ha probado en un Mi Box 3 (MDZ-16-AB) con Android 9.
- El contenido depende de lo que publique cada app y puede estar desactualizado.
- La transición a pantalla completa pierde algo de fluidez en este aparato.
- No elimina los anuncios dentro de las apps.

## Privacidad y seguridad

Se conecta a internet solo para descargar las imágenes, siempre por conexión cifrada. Cada título solo puede abrir la app
que lo publica. No se concede el permiso de ubicación.

## Autoría

Es un trabajo construido sobre software libre:

- La pantalla de inicio es [CleanYourTV](https://github.com/Gathin23/cleanyourtv), de Gathin. El primer commit contiene su
  código sin cambios, para que se vea qué se modificó después.
- "Seguir viendo" procede de la [variante de ProfetGit](https://github.com/ProfetGit/cleanyourtv/tree/tora-shelf).
- **Francisco López Cacheda** definió el problema, tomó las decisiones de alcance y diseño y validó el resultado en el
  aparato.
- El código añadido, los scripts y esta documentación se desarrollaron con **Claude**, de Anthropic.

<details>
<summary><b>Instalación</b></summary>

**Compilar.** Con JDK 17 o posterior, Gradle 8.14 y el SDK de Android 34:

```bash
cd launcher
echo "sdk.dir=/ruta/al/sdk" > local.properties
gradle assembleRelease testReleaseUnitTest
```

**Preparar la tele.** En Información, pulsa siete veces en Compilación. En Opciones para desarrolladores, activa
Depuración por USB y desactívala al terminar. Necesitas [ADB](https://developer.android.com/tools/adb) y estar en la misma
red.

**Usar los scripts**

```bash
bash scripts/inventario.sh IP           # solo lee
bash scripts/instalar.sh IP             # instala, desactiva y pone la pantalla nueva
bash scripts/instalar.sh IP solo-tema   # aplica los cambios de tema/
bash scripts/restaurar.sh IP            # vuelve a la pantalla de Google
```

Los scripts se han probado con una conexión simulada; la instalación original se hizo con las mismas órdenes, una a una.
Antes de usarlos, revisa `scripts/apps_desactivadas.txt` y `tema/config.json`: responden a las preferencias de una casa.

</details>

## Licencia

[MIT](LICENSE). La tipografía Outfit, los iconos y el fondo tienen las suyas: `launcher/FONT-LICENSE-OFL.txt`,
`launcher/ICONS-LICENSE-FLUENT-EMOJI.txt` y `tema/CREDITS.md`.

Proyecto personal sin relación con Xiaomi, Google ni las plataformas citadas, cuyas marcas pertenecen a sus dueños.
