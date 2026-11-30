package com.asciicity.web

import com.asciicity.render.AsciiFrame
import com.asciicity.render.AsciiViewport
import kotlinx.browser.document
import kotlin.js.unsafeCast
import org.khronos.webgl.Int32Array
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.CanvasTextAlign
import org.w3c.dom.CanvasTextBaseline
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.ImageData

/**
 * Draws an AsciiFrame into one pixel buffer and presents it with a single putImageData call.
 *
 * Per-cell fillRect and fillText calls cost too much at 60 fps, so each character is turned into
 * an alpha mask once, when the surface size changes. Each frame then blends background and
 * foreground per pixel.
 *
 * The renderer treats row 0 as the bottom of the frame (its horizon maths and the desktop y-up
 * presenter agree on this), so frame row y is drawn on screen row (height - 1 - y).
 */
class CanvasFrameRenderer(private val canvas: HTMLCanvasElement) {
    private val context = canvas.getContext("2d") as CanvasRenderingContext2D
    private var fontAdvancePerEm = 0.5
    private var cellWidth = 0
    private var cellHeight = 0
    private var pixelWidth = 0
    private var imageData: ImageData? = null
    private var pixels: Int32Array? = null
    private var masks: Array<IntArray?> = arrayOfNulls(GLYPH_LIMIT)

    /** Call once the font has loaded, so text metrics are measured against VT323. */
    fun measureFont() {
        context.font = "100px $FONT_FAMILY"
        fontAdvancePerEm = context.measureText("M").width / 100.0
    }

    /** Rebuilds the pixel buffer and glyph masks for a new viewport. */
    fun resize(viewport: AsciiViewport) {
        cellWidth = viewport.scaledCellWidth
        cellHeight = viewport.scaledCellHeight
        pixelWidth = viewport.pixelWidth
        val data = context.createImageData(viewport.pixelWidth.toDouble(), viewport.pixelHeight.toDouble())
        imageData = data
        pixels = Int32Array(data.data.buffer)
        masks = buildMasks()
    }

    fun draw(frame: AsciiFrame) {
        val buffer = pixels ?: return
        val data = imageData ?: return
        val cw = cellWidth
        val ch = cellHeight
        val width = pixelWidth

        for (y in 0 until frame.height) {
            val screenRow = frame.height - 1 - y
            for (x in 0 until frame.width) {
                val background = frame.backgroundAt(x, y)
                val foreground = frame.foregroundAt(x, y)
                val glyph = frame.glyphAt(x, y)
                val mask = if (glyph > ' '.code && glyph < GLYPH_LIMIT) masks[glyph] else null
                val backgroundWord = packRgb(channel(background, 24), channel(background, 16), channel(background, 8))
                val foregroundWord = packRgb(channel(foreground, 24), channel(foreground, 16), channel(foreground, 8))
                val originX = x * cw
                val originY = screenRow * ch

                for (dy in 0 until ch) {
                    val rowStart = (originY + dy) * width + originX
                    if (mask == null) {
                        for (dx in 0 until cw) buffer.asDynamic()[rowStart + dx] = backgroundWord
                        continue
                    }
                    val maskRow = dy * cw
                    for (dx in 0 until cw) {
                        val coverage = mask[maskRow + dx]
                        buffer.asDynamic()[rowStart + dx] = when (coverage) {
                            0 -> backgroundWord
                            MAX_COVERAGE -> foregroundWord
                            else -> blend(background, foreground, coverage)
                        }
                    }
                }
            }
        }
        context.putImageData(data, 0.0, 0.0)
    }

    private fun buildMasks(): Array<IntArray?> {
        val glyphCanvas = document.createElement("canvas") as HTMLCanvasElement
        glyphCanvas.width = cellWidth
        glyphCanvas.height = cellHeight
        // Glyph masks are read back once per resize, so ask the browser for a CPU-backed canvas.
        val glyphContext = glyphCanvas.getContext("2d", js("({ willReadFrequently: true })")) as CanvasRenderingContext2D
        glyphContext.font = "${cellWidth / fontAdvancePerEm}px $FONT_FAMILY"
        glyphContext.textAlign = "left".unsafeCast<CanvasTextAlign>()
        glyphContext.textBaseline = "middle".unsafeCast<CanvasTextBaseline>()
        glyphContext.fillStyle = "#fff"

        val result = arrayOfNulls<IntArray>(GLYPH_LIMIT)
        for (code in ' '.code + 1 until GLYPH_LIMIT) {
            glyphContext.clearRect(0.0, 0.0, cellWidth.toDouble(), cellHeight.toDouble())
            glyphContext.fillText(code.toChar().toString(), 0.0, cellHeight / 2.0)
            val alpha = glyphContext.getImageData(0.0, 0.0, cellWidth.toDouble(), cellHeight.toDouble()).data
            val mask = IntArray(cellWidth * cellHeight)
            for (index in mask.indices) {
                mask[index] = alpha.asDynamic()[index * 4 + 3] as Int
            }
            result[code] = mask
        }
        return result
    }

    private fun blend(background: Int, foreground: Int, coverage: Int): Int {
        val inverse = MAX_COVERAGE - coverage
        val red = (channel(foreground, 24) * coverage + channel(background, 24) * inverse) / MAX_COVERAGE
        val green = (channel(foreground, 16) * coverage + channel(background, 16) * inverse) / MAX_COVERAGE
        val blue = (channel(foreground, 8) * coverage + channel(background, 8) * inverse) / MAX_COVERAGE
        return packRgb(red, green, blue)
    }

    private fun channel(rgba: Int, shift: Int): Int = (rgba ushr shift) and 0xFF

    /** Canvas ImageData is RGBA in memory; on little-endian hardware that is this word order. */
    private fun packRgb(red: Int, green: Int, blue: Int): Int =
        red or (green shl 8) or (blue shl 16) or (0xFF shl 24)

    companion object {
        const val FONT_FAMILY = "VT323"
        private const val GLYPH_LIMIT = 127
        private const val MAX_COVERAGE = 255
    }
}
