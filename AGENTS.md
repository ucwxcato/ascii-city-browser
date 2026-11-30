# AGENTS.md — ASCII City (Browser)

Instructions for coding agents working in this repository. Read this first.

## What this is

A browser port of the desktop ASCII City game (`C:\Users\magni\Documents\BotsnCoding\ascii-city`, GitHub `ucwxcato/ascii-city`). The player walks an authored city map in first person, rendered as ASCII glyphs on a `<canvas>`, with Web Audio sound.

The desktop project is the reference for behaviour and content. Do not change the desktop project from this repo.

## Current state

- The project compiles (`compileKotlinJs`) and the production bundle builds (`jsBrowserProductionWebpack`).
- The pure core is copied from the desktop project into `src/commonMain`. The LibGDX and JVM-only parts were removed or rewritten. The renderer, world, systems and content loader are the desktop code.
- The browser layer (`src/jsMain/kotlin/com/asciicity/web/`) is written:
  - `Main.kt`: click-to-start, asset loading, the fixed-step game loop, keyboard input, and the `GameSession` that wires the systems the same way the desktop `GameScreen` does.
  - `CanvasFrameRenderer.kt`: draws each `AsciiFrame` into one pixel buffer, with glyph masks built from the VT323 font. Frame row 0 is the bottom of the frame, so the canvas flips rows.
  - `WebAudioEngine.kt` and `WebAudioExternals.kt`: Web Audio mixer with the desktop's loop crossfades, waterfall proximity and one-shots.
- Verified in headless Edge (production bundle, served from a test folder): starts after click with no exceptions, orientation matches the desktop screenshot, movement works.
- **Not verified:** audio (cannot be heard from here), the `jsBrowserDevelopmentRun` path, and the frame rate target.
- **Performance:** about 20–25 ms per frame in the world renderer (desktop core code) and about 3 ms in the canvas blit. The target is 60 fps, so the renderer is the bottleneck. A CPU profile shows the time is spread across a few hot functions inside the renderer.

## Commands

Run from the project root.

| Task | Command |
|---|---|
| Compile check | `./gradlew compileKotlinJs` |
| Dev server | `./gradlew jsBrowserDevelopmentRun` |
| Production bundle | `./gradlew jsBrowserProductionWebpack` |
| Unit tests (none yet) | `./gradlew jsNodeTest` |
| Stop the Gradle daemon | `./gradlew --stop` |

Cold Gradle runs take a while. Run them in the background when possible.

## Architecture rules

**Pure layer** — `src/commonMain`. Must stay free of browser and JVM APIs:
- `world/`, `system/`, `entity/`, `ambient/`, `traffic/`, `content/` (except what needs the file reader), `render/` (the renderer, projector and palette), `audio/` (cues, footstep cadence, waterfall field), `input/` (actions and commands), `util/`.

**Browser layer** — `src/jsMain`. May use the DOM, `<canvas>`, Web Audio and `fetch`.

Rules:
- The world is defined once, by the map files and the content loader. Do not hard-code geometry or content in the browser layer.
- Assets are loaded by the browser layer and passed to `ContentLoader.load(readAsset)` as a text reader. The core never touches the file system.
- Use `com.asciicity.util.multiplyExact` and `com.asciicity.util.toRadians`. Do not call `java.lang.Math` or `java.*` APIs in common code.
- JSON goes through `kotlinx.serialization` (`JsonContentReader`). Do not add LibGDX or Jackson.
- Colours are `RGBA8888` ints (`0xRRGGBBAA`), as in the desktop project.

## Kotlin/JS pitfalls

- Kotlin/JS has no `java.lang.Math`, `sortedMapOf`, `Locale`, `@JvmInline` or `java.nio`. Use the common alternatives.
- The renderer writes into `AsciiFrame`. Keep its public API unchanged so the renderer code stays identical to the desktop version.

## Definition of done

A change is not done because it compiles. Before saying something works, all of these must hold:

1. `./gradlew compileKotlinJs` passes.
2. `./gradlew jsBrowserProductionWebpack` builds.
3. The game loads in a browser with no uncaught errors. Check the console and say which browser you used.
4. Anything you can only hear or see (audio, visuals, feel) is reported as **not verified** until the user confirms it.

If a check was skipped, say so.

## Git

- Default branch: `main`. Remote: `https://github.com/ucwxcato/ascii-city-browser.git`.
- Commit and push only when the user asks.
- Commit messages end with the attribution line from the system instructions for this session. Don't add other attribution lines.
- Don't commit `build/`, `.gradle/`, `.kotlin/`, `node_modules/` or secrets. `.gitignore` covers these; check `git status` first.
- Keep `kotlin-js-store/` out of the repo unless a lock file is needed for reproducible builds; decide when it appears.

## Style

- Kotlin: small files, named constants, no `TODO` left in code that's meant to ship.
- Comments explain why, not what. Keep them short.
- Match the existing package layout.
