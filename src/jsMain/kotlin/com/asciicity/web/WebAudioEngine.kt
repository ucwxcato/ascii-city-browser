package com.asciicity.web

import com.asciicity.audio.AmbienceZone
import com.asciicity.audio.AmbientAudioCue
import com.asciicity.audio.AudioCue
import kotlin.math.abs

/**
 * Web Audio mixer that mirrors the desktop AudioService: crossfading city/park loops, a rain loop,
 * a waterfall loop faded by proximity, and one-shot effects. Constants match AudioService.
 */
class WebAudioEngine(
    private val context: WebAudioContext,
    private val buffers: Map<String, WebAudioBuffer>,
) {
    private val master: WebGainNode = context.createGain().also {
        it.gain.value = 1.0
        it.connect(context.destination)
    }
    private val cityBus = bus()
    private val parkBus = bus()
    private val rainBus = bus()
    private val waterfallBus = bus()
    private val effectsBus = bus()

    private var cityMix = 1.0
    private var parkMix = 0.0
    private var waterfallMix = 0.0
    private var paused = false

    /** Music starts muted, as in the desktop build. Rain and footsteps keep playing. */
    var musicMuted: Boolean = true
        private set

    init {
        startLoop(CITY_LOOP, cityBus)
        startLoop(PARK_LOOP, parkBus)
        startLoop(RAIN_LOOP, rainBus)
        startLoop(WATERFALL_LOOP, waterfallBus)
        applyVolumes(immediate = true)
    }

    fun update(zone: AmbienceZone, deltaSeconds: Double, waterfallProximity: Double) {
        val crossfade = (deltaSeconds / CROSSFADE_SECONDS).coerceIn(0.0, 1.0)
        cityMix = approach(cityMix, if (zone == AmbienceZone.CITY) 1.0 else 0.0, crossfade)
        parkMix = approach(parkMix, if (zone == AmbienceZone.PARK) 1.0 else 0.0, crossfade)
        val waterfallStep = (deltaSeconds / WATERFALL_FADE_SECONDS).coerceIn(0.0, 1.0)
        waterfallMix = approach(waterfallMix, waterfallProximity.coerceIn(0.0, 1.0), waterfallStep)
        applyVolumes(immediate = false)
    }

    fun toggleMusicMuted(): Boolean {
        musicMuted = !musicMuted
        applyVolumes(immediate = false)
        return musicMuted
    }

    fun setPaused(value: Boolean) {
        if (paused == value) return
        paused = value
        applyVolumes(immediate = false)
    }

    fun play(cue: AudioCue): Boolean {
        val path = when (cue) {
            AudioCue.FOOTSTEP_NATURAL_A -> "audio/footstep-natural-a.ogg"
            AudioCue.FOOTSTEP_NATURAL_B -> "audio/footstep-natural-b.ogg"
            AudioCue.FOOTSTEP_PAVEMENT_A -> "audio/footstep-pavement-a.ogg"
            AudioCue.FOOTSTEP_PAVEMENT_B -> "audio/footstep-pavement-b.ogg"
            AudioCue.INTERACTION -> return false
        }
        return playOneShot(path, EFFECTS_VOLUME, pitch = 1.0, pan = 0.0)
    }

    fun playAmbient(cue: AmbientAudioCue, volume: Float, pan: Float, pitch: Float): Boolean {
        val path = when (cue) {
            AmbientAudioCue.VENT_HISS -> "audio/ambient-vent-hiss.ogg"
            AmbientAudioCue.ELECTRIC_SPARK -> "audio/ambient-electric-spark.ogg"
            AmbientAudioCue.DISTANT_HORN -> "audio/ambient-distant-horn.ogg"
        }
        return playOneShot(path, volume.toDouble() * EFFECTS_VOLUME, pitch.toDouble(), pan.toDouble())
    }

    private fun bus(): WebGainNode = context.createGain().also {
        it.gain.value = 0.0
        it.connect(master)
    }

    private fun startLoop(path: String, bus: WebGainNode) {
        val buffer = buffers[path] ?: return
        val source = context.createBufferSource()
        source.buffer = buffer
        source.loop = true
        source.connect(bus)
        source.start()
    }

    private fun playOneShot(path: String, gain: Double, pitch: Double, pan: Double): Boolean {
        val buffer = buffers[path] ?: return false
        if (paused) return false
        val source = context.createBufferSource()
        source.buffer = buffer
        source.playbackRate.value = pitch
        val level = context.createGain()
        level.gain.value = gain
        source.connect(level)
        if (abs(pan) > 0.0001) {
            val panner = context.createStereoPanner()
            panner.pan.value = pan.coerceIn(-1.0, 1.0)
            level.connect(panner)
            panner.connect(effectsBus)
        } else {
            level.connect(effectsBus)
        }
        source.start()
        return true
    }

    private fun applyVolumes(immediate: Boolean) {
        val audibleMusic = if (musicMuted || paused) 0.0 else MASTER_VOLUME
        set(cityBus, cityMix * audibleMusic, immediate)
        set(parkBus, parkMix * audibleMusic, immediate)
        set(rainBus, if (paused) 0.0 else RAIN_VOLUME, immediate)
        set(waterfallBus, if (paused) 0.0 else waterfallMix * WATERFALL_VOLUME, immediate)
    }

    private fun set(bus: WebGainNode, value: Double, immediate: Boolean) {
        if (immediate) {
            bus.gain.value = value
        } else {
            // A short time constant avoids zipper clicks when gains change every frame.
            bus.gain.setTargetAtTime(value, context.currentTime, GAIN_TIME_CONSTANT_SECONDS)
        }
    }

    private fun approach(current: Double, target: Double, amount: Double): Double = when {
        current < target -> minOf(current + amount, target)
        current > target -> maxOf(current - amount, target)
        else -> current
    }

    companion object {
        const val CITY_LOOP = "audio/neon-city-loop.ogg"
        const val PARK_LOOP = "audio/signal-garden-loop.ogg"
        const val RAIN_LOOP = "audio/gentle-rain-loop.ogg"
        const val WATERFALL_LOOP = "audio/waterfall-loop.ogg"

        /** Every audio file the browser build needs, in one list so loading can be checked up front. */
        val ALL_FILES: List<String> = listOf(
            CITY_LOOP,
            PARK_LOOP,
            RAIN_LOOP,
            WATERFALL_LOOP,
            "audio/footstep-natural-a.ogg",
            "audio/footstep-natural-b.ogg",
            "audio/footstep-pavement-a.ogg",
            "audio/footstep-pavement-b.ogg",
            "audio/ambient-vent-hiss.ogg",
            "audio/ambient-electric-spark.ogg",
            "audio/ambient-distant-horn.ogg",
        )

        private const val MASTER_VOLUME = 0.32
        private const val RAIN_VOLUME = 0.30
        private const val WATERFALL_VOLUME = 0.50
        private const val EFFECTS_VOLUME = 0.55
        private const val CROSSFADE_SECONDS = 2.5
        private const val WATERFALL_FADE_SECONDS = 0.75
        private const val GAIN_TIME_CONSTANT_SECONDS = 0.05
    }
}
