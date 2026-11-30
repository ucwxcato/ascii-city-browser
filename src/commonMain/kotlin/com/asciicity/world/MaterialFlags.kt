package com.asciicity.world

/**
 * Tag membership for a material, computed once when the material is created. Per-pixel rendering
 * reads these booleans instead of hashing tag strings on every sample.
 */
class MaterialFlags private constructor(tags: Set<String>) {
    val roadAsphalt = "road-asphalt" in tags
    val solidInteriorWall = "solid-interior-wall" in tags
    val whiteTile = "white-tile" in tags
    val ceiling = "ceiling" in tags
    val facade = "facade" in tags
    val interior = "interior" in tags
    val neon = "neon" in tags
    val wallTileGrid = "wall-tile-grid" in tags
    val ceilingTileGrid = "ceiling-tile-grid" in tags
    val facadeWindowGrid = "facade-window-grid" in tags
    val facadeRibbed = "facade-ribbed" in tags
    val roadDetail = "road-detail" in tags
    val sidewalkDetail = "sidewalk-detail" in tags

    companion object {
        fun of(tags: Set<String>): MaterialFlags = MaterialFlags(tags)
    }
}
