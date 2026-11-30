# ASCII City (Browser)

A browser port of [ASCII City](https://github.com/ucwxcato/ascii-city), the first-person ASCII city explorer. The same first-person ASCII renderer and authored maps run in a browser tab, with Web Audio sound.

> **Status: playable checkpoint, still in progress.** The game builds and runs in a browser: you can walk the `city-alpha` map with the original renderer. Audio is wired up but not yet listened to, and the frame rate is below 60 fps. See [AGENTS.md](AGENTS.md) for the current state.

## Stack

- Kotlin/JS (Kotlin 2.4.21), built with Gradle 9.9.2
- Plain browser APIs: `<canvas>` for the glyph grid, Web Audio for sound, keyboard events for input
- `kotlinx.serialization` for JSON, `kotlinx-browser` for DOM access

No Three.js and no LibGDX.

## Requirements

- JDK 21 or newer (Gradle downloads its own toolchain if needed)
- Internet access on the first build, so Gradle can fetch dependencies

## Build

Run these from the project root:

```powershell
./gradlew compileKotlinJs                  # compile check
./gradlew jsBrowserDevelopmentRun          # dev server (serves the game on port 8080)
./gradlew jsBrowserProductionWebpack       # production bundle
```

These commands are not yet verified end to end. The compile currently fails; see AGENTS.md.

## Layout

- `src/commonMain/kotlin/com/asciicity/`: the game core (world, systems, renderer, content parsing). Plain Kotlin with no browser or LibGDX imports.
- `src/jsMain/kotlin/com/asciicity/web/`: the browser layer (not written yet).
- `src/jsMain/resources/`: `index.html` and `assets/` (maps, data files, audio, fonts), served as-is.

## Controls

Same as the desktop version:

| Input | Action |
|---|---|
| `W` / `S` | Walk forward or backward |
| `A` / `D` | Strafe |
| Left / Right arrows | Turn |
| Up / Down arrows | Look up or down |
| `M` | Mute or unmute music |

## Credits

Based on the ASCII City desktop project. The VT323 font is licensed under the SIL Open Font License 1.1; see `licenses/vt323/OFL.txt`.
