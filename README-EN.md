# Android TV Home

> A redesigned home screen for an Android TV box.
> No root. Reversible. Measured before and after.

[![MIT License](https://img.shields.io/badge/license-MIT-6E5BE8?style=flat-square)](LICENSE)
![Android TV 9](https://img.shields.io/badge/Android_TV-9-3ECF8E?style=flat-square)

*[Versión en español](README.md)*

![Mockup of the home screen](docs/maqueta.png)

*Mockup with made-up names and artwork. On the TV it shows the installed apps and the content they share.*

I design operating models for organizations. Here I applied the same method to a device at home: measure how it works,
decide what to remove, test the change in real conditions and always leave a way back.

## The problem

A Xiaomi Mi Box 3 with 2 GB of memory whose home screen was its most memory-hungry app, full of promotions and apps
preinstalled through commercial deals. The device worked; the experience didn't.

## Result

| | Before | After |
|---|---|---|
| Home screen memory | 157 MB | 53 MB, with content artwork |
| Late frames when moving between apps | 76% in the first version with content | 0% after tuning the effects |
| Free storage | 1.7 GB | 1.9 GB, after uninstalling an unused app |

These are single readings on one device, not a benchmark.

**What didn't go as expected:** disabling ten apps barely changed available memory (from 1,004 to 1,008 MB). It cut
tracking and promotions, but the savings came from replacing the home screen. Without measuring, I would have credited the
wrong change.

## Design decisions

- **Measure before touching anything.** The first step was a read-only inventory. It showed what to change first.
- **Disable, don't delete.** Factory apps stay on the device and a script brings them back. Mistakes are cheap.
- **Ask the data before writing code.** A small [test app](herramientas/sonda) counted what each app shares before anything
  was built. Six out of nine shared content, which justified the work.
- **Personal first.** It shows what you left half-watched, then each app's most personal channel, such as your list or your
  subscriptions. Generic recommendations come last.
- **Smoothness over effects.** Decorative effects the device couldn't handle were removed.
- **Keep accessibility.** The screen reader and voice control stay, even though they weren't in use.

## How content reaches the screen

```mermaid
flowchart LR
    A[Installed apps] -->|half-watched titles| B[Continue watching]
    A -->|lists and recommendations| C[Channels]
    B --> D[Selection per app<br/>up to 8 titles, no repeats]
    C --> D
    D --> E[Home screen]
    E -->|OK| F[Opens the title<br/>in its own app]
```

Android TV offers both sources, but each app decides what it publishes. This is what was found in December 2026, in Spain:

| App | Continue watching | Channels |
|---|---|---|
| Disney+ | Yes | Recommendations and My List |
| Prime Video | Little | Featured |
| DAZN | New releases only | Recommendations |
| SkyShowtime | No | Featured |
| Apple TV | No | Originals |
| YouTube | No | Subscriptions, recommended and trending |
| Atresplayer, Kodi and JustWatch | No | No |

## Limitations

- Tested only on a Mi Box 3 (MDZ-16-AB) running Android 9.
- Content depends on what each app publishes and may be out of date.
- The full-screen transition loses some smoothness on this device.
- It doesn't remove ads inside apps.
- The interface text added in this project and the scripts are in Spanish.

## Privacy and security

It goes online only to download artwork, always over an encrypted connection. Each title can only open the app that
publishes it. Location permission is not granted.

## Credits

This work builds on open source software:

- The home screen is [CleanYourTV](https://github.com/Gathin23/cleanyourtv), by Gathin. The first commit holds its code
  unchanged, so you can see what was modified afterwards.
- "Continue watching" comes from [ProfetGit's variant](https://github.com/ProfetGit/cleanyourtv/tree/tora-shelf).
- **Francisco López Cacheda** defined the problem, made the scope and design decisions, and validated the result on the
  device.
- The added code, the scripts and this documentation were developed with **Claude**, by Anthropic.

<details>
<summary><b>Installation</b></summary>

**Build.** With JDK 17 or later, Gradle 8.14 and Android SDK 34:

```bash
cd launcher
echo "sdk.dir=/path/to/sdk" > local.properties
gradle assembleRelease testReleaseUnitTest
```

**Prepare the TV.** In About, press Build seven times. In Developer options, turn on USB debugging, and turn it off when
you finish. You need [ADB](https://developer.android.com/tools/adb) and both devices on the same network.

**Run the scripts**

```bash
bash scripts/inventario.sh IP           # read-only inventory
bash scripts/instalar.sh IP             # installs, disables apps and sets the new home screen
bash scripts/instalar.sh IP solo-tema   # only applies changes in tema/
bash scripts/restaurar.sh IP            # back to the Google home screen
```

The scripts were tested against a simulated connection; the original installation ran the same commands one by one. Before
using them, check `scripts/apps_desactivadas.txt` and `tema/config.json`: they reflect one household's preferences.

</details>

## License

[MIT](LICENSE). The Outfit typeface, the icons and the wallpaper have their own: `launcher/FONT-LICENSE-OFL.txt`,
`launcher/ICONS-LICENSE-FLUENT-EMOJI.txt` and `tema/CREDITS.md`.

Personal project, not affiliated with Xiaomi, Google or the platforms mentioned, whose trademarks belong to their owners.
