package com.asciicity.web

import com.asciicity.ambient.AmbientEventSystem
import com.asciicity.audio.AmbienceZone
import com.asciicity.audio.FootstepCadence
import com.asciicity.audio.FootstepSurface
import com.asciicity.audio.WaterfallAudioField
import com.asciicity.content.ContentLoader
import com.asciicity.content.LoadedContent
import com.asciicity.input.GameAction
import com.asciicity.input.GameCommand
import com.asciicity.input.InputController
import com.asciicity.render.AsciiFontProfile
import com.asciicity.render.AsciiFrame
import com.asciicity.render.AsciiViewport
import com.asciicity.render.AsciiViewportCalculator
import com.asciicity.render.DoorBillboardRenderer
import com.asciicity.render.HeadBob
import com.asciicity.render.TerminalBillboardRenderer
import com.asciicity.render.ViewPose
import com.asciicity.render.WorldAsciiRenderer
import com.asciicity.system.AmbientActorSystem
import com.asciicity.system.FixedStepClock
import com.asciicity.system.NpcSystem
import com.asciicity.system.PlayerSimulation
import com.asciicity.system.TrafficSystem
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.khronos.webgl.ArrayBuffer
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.KeyboardEvent
import org.w3c.fetch.Response
import kotlin.js.Promise
import kotlin.math.hypot

private const val MAP_ID = "city-alpha"
private val WORLD_FONT_PROFILE = AsciiFontProfile.FINE

/** Largest game area in CSS pixels, matching the desktop reference window. */
private const val MAX_VIEW_WIDTH = 1280
private const val MAX_VIEW_HEIGHT = 720

/** Text assets the core needs, relative to assets/. Names match ContentLoader's requests. */
private val TEXT_FILES = listOf(
    "data/palette.json",
    "data/presentation.json",
    "data/materials.json",
    "data/cells.json",
    "data/sprites.json",
    "data/dialogue.json",
    "maps/$MAP_ID/$MAP_ID.txt",
    "maps/$MAP_ID/$MAP_ID.meta.json",
    "maps/$MAP_ID/$MAP_ID.objects.json",
)

fun main() {
    val overlay = document.getElementById("start") as HTMLElement
    val canvas = document.getElementById("screen") as HTMLCanvasElement
    var started = false
    overlay.addEventListener("click", { _: Event ->
        if (!started) {
            started = true
            startGame(overlay, canvas)
        }
    })
}

private fun startGame(overlay: HTMLElement, canvas: HTMLCanvasElement) {
    // Created and resumed inside the click handler so the browser allows audio to start.
    val audioContext = WebAudioContext()
    audioContext.resume()
    overlay.textContent = "Loading..."

    MainScope().launch {
        try {
            val texts = HashMap<String, String>()
            for (path in TEXT_FILES) {
                texts[path] = fetchResponse(path).text().await()
            }
            // The font must be ready before measuring, or the glyphs get the fallback metrics.
            val fontReady: Promise<Any?> = js("document.fonts.load('12px VT323')")
            fontReady.await()

            val buffers = HashMap<String, WebAudioBuffer>()
            for (path in WebAudioEngine.ALL_FILES) {
                val data: ArrayBuffer = fetchResponse(path).arrayBuffer().await()
                buffers[path] = audioContext.decodeAudioData(data).await()
            }

            val content = ContentLoader().load(
                readAsset = { path -> texts[path] ?: error("Missing asset: $path") },
                mapName = MAP_ID,
            )
            val audio = WebAudioEngine(audioContext, buffers)
            val session = GameSession(content, audio, canvas)
            session.fitToWindow()
            session.installInput()

            window.addEventListener("resize", { _: Event -> session.fitToWindow() })
            document.addEventListener("visibilitychange", { _: Event ->
                if (isDocumentHidden()) {
                    audioContext.suspend()
                    audio.setPaused(true)
                } else {
                    audioContext.resume()
                    audio.setPaused(false)
                }
            })

            overlay.style.display = "none"
            lateinit var loop: (Double) -> Unit
            loop = { now ->
                session.tick(now)
                window.requestAnimationFrame(loop)
            }
            window.requestAnimationFrame(loop)
        } catch (error: Throwable) {
            overlay.textContent = "Could not start: ${error.message}"
            console.error(error)
        }
    }
}

private suspend fun fetchResponse(path: String): Response {
    val response = window.fetch("assets/$path").await()
    if (!response.ok) {
        throw IllegalStateException("Could not load assets/$path (HTTP ${response.status})")
    }
    return response
}

private fun isDocumentHidden(): Boolean = js("document.hidden") as Boolean

/** Owns the playable state: simulation, audio cues, renderer and canvas output. */
private class GameSession(
    private val content: LoadedContent,
    private val audio: WebAudioEngine,
    private val canvas: HTMLCanvasElement,
) {
    private val input = InputController()
    private val simulation = PlayerSimulation(content.world, input)
    private val clock = FixedStepClock()
    private val headBob = HeadBob()
    private val footsteps = FootstepCadence()
    private val waterfallField = WaterfallAudioField.fromGrid(content.world.grid)

    private val npcSystem = NpcSystem(content.world, content.npcs, content.sprites)
    private val trafficSystem = TrafficSystem(content.trafficCars, content.sprites)
    private val ambientActorSystem = AmbientActorSystem(content.world, content.ambientActors, content.sprites)
    private val ambientEventSystem = AmbientEventSystem(content.ambientEventEmitters)
    private val terminalBillboards = TerminalBillboardRenderer(content.world, content.sprites)
    private val doorBillboards = DoorBillboardRenderer(content.world, content.sprites)
    private val worldRenderer = WorldAsciiRenderer(
        world = content.world,
        materials = content.materials,
        palette = content.palette,
        presentation = content.presentation,
        facadeSigns = content.facadeSigns,
        trafficSystem = trafficSystem,
        npcSystem = npcSystem,
        ceiling = content.metadata.ceiling,
        terminalBillboardRenderer = terminalBillboards,
        doorBillboardRenderer = doorBillboards,
        atmosphericEmitters = content.atmosphericEmitters,
        ambientEventSystem = ambientEventSystem,
        ambientActorSystem = ambientActorSystem,
        fontProfile = WORLD_FONT_PROFILE,
    )


    private val drawer = CanvasFrameRenderer(canvas)
    private var viewport: AsciiViewport? = null
    private var frame: AsciiFrame? = null
    private var lastTimestamp: Double? = null

    init {
        drawer.measureFont()
    }

    fun fitToWindow() {
        // The game area never grows past 1280x720; the page centres it in larger windows.
        val next = AsciiViewportCalculator.calculate(
            logicalWidth = minOf(window.innerWidth, MAX_VIEW_WIDTH),
            logicalHeight = minOf(window.innerHeight, MAX_VIEW_HEIGHT),
            profile = WORLD_FONT_PROFILE,
        )
        if (next == viewport) return
        viewport = next
        // One canvas pixel per CSS pixel, so the grid keeps its exact size on any display.
        canvas.width = next.pixelWidth
        canvas.height = next.pixelHeight
        canvas.style.width = "${next.pixelWidth}px"
        canvas.style.height = "${next.pixelHeight}px"
        if (frame?.width != next.columns || frame?.height != next.rows) {
            frame = AsciiFrame(next.columns, next.rows)
        }
        drawer.resize(next)
    }

    fun installInput() {
        window.addEventListener("keydown", { event: Event -> handleKey(event.unsafeCast<KeyboardEvent>(), down = true) })
        window.addEventListener("keyup", { event: Event -> handleKey(event.unsafeCast<KeyboardEvent>(), down = false) })
        window.addEventListener("blur", { _: Event -> input.clear() })
    }

    fun tick(timestampMillis: Double) {
        val previous = lastTimestamp ?: timestampMillis
        lastTimestamp = timestampMillis
        val frameSeconds = ((timestampMillis - previous) / 1000.0).coerceIn(0.0, 0.25)

        repeat(clock.addFrame(frameSeconds)) { stepSimulation() }
        val alpha = clock.interpolationAlpha
        val pose = simulation.interpolatedPose(alpha)

        if (input.consume(GameCommand.TOGGLE_MUSIC)) {
            audio.toggleMusicMuted()
        }
        audio.update(
            zone = ambienceZone(),
            deltaSeconds = frameSeconds,
            waterfallProximity = waterfallField.mixAt(pose.position).toDouble(),
        )

        drawFrame(headBob.apply(pose), alpha)
    }

    private fun stepSimulation() {
        val before = simulation.currentState.position
        simulation.step(clock.fixedDeltaSeconds)
        ambientActorSystem.step(clock.fixedDeltaSeconds)
        ambientEventSystem.step(clock.fixedDeltaSeconds, simulation.interpolatedPose(1.0)) { event ->
            audio.playAmbient(event.cue, event.volume, event.pan, event.pitch)
        }
        val after = simulation.currentState.position
        val distance = hypot(after.x - before.x, after.z - before.z)
        val surface = FootstepSurface.fromCellTags(content.world.grid.cellAt(after.toGridCell()).tags)
        footsteps.update(distance, surface)?.let { audio.play(it) }
        headBob.update(distance, clock.fixedDeltaSeconds)
    }

    private fun drawFrame(pose: ViewPose, alpha: Double) {
        val activeViewport = viewport ?: return
        val activeFrame = frame ?: return
        val renderTime = content.world.simulationTimeSeconds + alpha * clock.fixedDeltaSeconds
        worldRenderer.render(activeFrame, pose, renderTime, interpolationAlpha = alpha)
        drawer.draw(activeFrame)
    }

    private fun ambienceZone(): AmbienceZone {
        val cell = simulation.currentState.position.toGridCell()
        return if ("park" in content.world.grid.cellAt(cell).tags) AmbienceZone.PARK else AmbienceZone.CITY
    }

    private fun handleKey(event: KeyboardEvent, down: Boolean) {
        val action = actionFor(event.code)
        if (action != null) {
            input.setHeld(action, down)
            event.preventDefault()
            return
        }
        if (down && !event.repeat) {
            commandFor(event.code)?.let {
                input.request(it)
                event.preventDefault()
            }
        }
    }

    private fun actionFor(code: String): GameAction? = when (code) {
        "KeyW" -> GameAction.MOVE_FORWARD
        "KeyS" -> GameAction.MOVE_BACKWARD
        "KeyA" -> GameAction.STRAFE_LEFT
        "KeyD" -> GameAction.STRAFE_RIGHT
        "ArrowLeft" -> GameAction.LOOK_LEFT
        "ArrowRight" -> GameAction.LOOK_RIGHT
        "ArrowUp" -> GameAction.LOOK_UP
        "ArrowDown" -> GameAction.LOOK_DOWN
        else -> null
    }

    private fun commandFor(code: String): GameCommand? = when (code) {
        "KeyE", "Enter", "NumpadEnter" -> GameCommand.INTERACT
        "Escape" -> GameCommand.CANCEL
        "KeyM" -> GameCommand.TOGGLE_MUSIC
        else -> null
    }
}
