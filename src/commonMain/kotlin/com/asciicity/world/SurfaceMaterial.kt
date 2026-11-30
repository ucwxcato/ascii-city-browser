package com.asciicity.world

data class SurfaceMaterial(
    val id: String,
    val glyphRamp: String,
    val paletteKey: String,
    val animation: SurfaceAnimation,
    val animationRate: Double,
    val phaseScale: Double,
    val tags: Set<String>,
    val accentPaletteKeys: List<String> = emptyList(),
) {
    /** Computed once so per-pixel hashing does not rehash the id string. */
    val idHash: Int = id.hashCode()

    /** Computed once so per-pixel rendering does not look up tag strings. */
    val flags: MaterialFlags = MaterialFlags.of(tags)

    /** Palette colours, resolved once by MaterialRegistry.create. */
    var colorsResolved: Boolean = false
        private set
    var paletteRgba: Int = 0
        private set
    var accentRgba: IntArray = IntArray(0)
        private set

    internal fun resolveColors(lookup: (String) -> Int) {
        paletteRgba = lookup(paletteKey)
        accentRgba = IntArray(accentPaletteKeys.size) { lookup(accentPaletteKeys[it]) }
        colorsResolved = true
    }
}

enum class SurfaceAnimation {
    STATIC,
    DATA_STREAM,
    SIGNAL_PULSE,
    GLITCH_FLICKER,
}
