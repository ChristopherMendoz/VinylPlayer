package com.chrismdz.vinylplayer.ui

import android.graphics.Bitmap

object CoverPalette {
    /** The cover's accent colors, as found in it; [secondary] is null when there is only one hue. */
    data class Accents(val primary: Int, val secondary: Int?)

    private const val HUE_BINS = 24
    /** Below this difference between channels a pixel reads as grey, black or white. */
    private const val MIN_CHROMA = 0.2f
    /** Share of the cover a hue needs, so stray compression noise never becomes the accent. */
    private const val MIN_SHARE = 0.004f
    private const val ACCENT_SIDE = 64

    private data class ColorBucket(
        var count: Int = 0,
        var red: Int = 0,
        var green: Int = 0,
        var blue: Int = 0
    ) {
        fun add(color: Int) {
            count++
            red += color shr 16 and 0xFF
            green += color shr 8 and 0xFF
            blue += color and 0xFF
        }

        fun color(): Int = (0xFF shl 24) or
            ((red / count) shl 16) or ((green / count) shl 8) or (blue / count)
    }

    fun fromPixels(pixels: IntArray): List<Int> {
        if (pixels.isEmpty()) return emptyList()
        val buckets = linkedMapOf<Int, ColorBucket>()
        var opaquePixels = 0
        pixels.forEach { color ->
            if (color ushr 24 < 0x80) return@forEach
            opaquePixels++
            val red = color shr 16 and 0xFF
            val green = color shr 8 and 0xFF
            val blue = color and 0xFF
            val key = ((red shr 4) shl 8) or ((green shr 4) shl 4) or (blue shr 4)
            buckets.getOrPut(key) { ColorBucket() }.add(color)
        }
        if (opaquePixels == 0) return emptyList()
        val ranked = buckets.values.sortedByDescending { it.count }
        if (ranked.first().count.toFloat() / opaquePixels >= 0.36f) return listOf(ranked.first().color())
        return ranked.take(3).map(ColorBucket::color)
    }

    fun fromBitmap(bitmap: Bitmap): List<Int> = fromPixels(samplePixels(bitmap))

    /**
     * Picks the cover's most *characteristic* color plus a second, different-hue one, for the album
     * backdrop. Unlike [fromPixels] (most frequent color), it favours saturated, mid-lightness
     * colors so a red logo on a black sleeve yields red, not black. Grey covers still yield their
     * grey. Returns null when there is nothing opaque to read.
     */
    fun ambienceFromPixels(pixels: IntArray): Pair<Int, Int>? {
        val buckets = linkedMapOf<Int, ColorBucket>()
        pixels.forEach { color ->
            if (color ushr 24 < 0x80) return@forEach
            val key = ((color shr 20 and 0xF) shl 8) or ((color shr 12 and 0xF) shl 4) or (color shr 4 and 0xF)
            buckets.getOrPut(key) { ColorBucket() }.add(color)
        }
        if (buckets.isEmpty()) return null
        data class Scored(val argb: Int, val hue: Float, val score: Float)
        val scored = buckets.values.map { bucket ->
            val argb = bucket.color()
            val hsl = com.chrismdz.vinylplayer.settings.AccentColorValue.toHsl(argb)
            // Vividness: saturated and away from pure black/white. The floor keeps grey covers usable.
            val vividness = 0.12f + hsl.saturation * (1f - kotlin.math.abs(hsl.lightness - 0.5f) * 1.6f).coerceAtLeast(0f)
            Scored(argb, hsl.hue, bucket.count * vividness)
        }.sortedByDescending { it.score }
        val primary = scored.first()
        val secondary = scored.drop(1).firstOrNull { candidate ->
            val distance = kotlin.math.abs(candidate.hue - primary.hue).let { minOf(it, 360f - it) }
            distance >= 28f && candidate.score >= primary.score * 0.18f
        } ?: primary
        return primary.argb to secondary.argb
    }

    /**
     * The colors that give the cover its identity. Unlike the backdrop's, they favour how vivid a hue
     * is far more than how much room it takes, so small bright lettering on a muted photograph wins
     * over the photograph. Null when the cover has no real color.
     */
    fun accentsFromPixels(pixels: IntArray): Accents? {
        class Hue(var count: Int = 0, var chroma: Float = 0f, var weight: Float = 0f, var red: Float = 0f, var green: Float = 0f, var blue: Float = 0f)

        val bins = Array(HUE_BINS) { Hue() }
        var opaque = 0
        pixels.forEach { color ->
            if (color ushr 24 < 0x80) return@forEach
            opaque++
            val red = color shr 16 and 0xFF
            val green = color shr 8 and 0xFF
            val blue = color and 0xFF
            val chroma = (maxOf(red, green, blue) - minOf(red, green, blue)) / 255f
            if (chroma < MIN_CHROMA) return@forEach
            val hsl = com.chrismdz.vinylplayer.settings.AccentColorValue.toHsl(color)
            if (hsl.lightness < 0.14f || hsl.lightness > 0.9f) return@forEach
            val bin = bins[(hsl.hue / (360f / HUE_BINS)).toInt().coerceIn(0, HUE_BINS - 1)]
            val weight = chroma * chroma
            bin.count++
            bin.chroma += chroma
            bin.weight += weight
            bin.red += red * weight
            bin.green += green * weight
            bin.blue += blue * weight
        }
        if (opaque == 0) return null

        class Candidate(val color: Int, val hue: Float, val score: Float)

        // Each hue is judged together with its neighbours, so a color split between two bins isn't lost.
        val candidates = bins.indices.mapNotNull { index ->
            if (bins[index].count == 0) return@mapNotNull null
            val near = listOf(bins[(index + HUE_BINS - 1) % HUE_BINS], bins[index], bins[(index + 1) % HUE_BINS])
            val count = near.sumOf { it.count }
            val share = count.toFloat() / opaque
            if (share < MIN_SHARE) return@mapNotNull null
            val weight = near.sumOf { it.weight.toDouble() }.toFloat()
            // Rounded: truncating would drift a shade darker than the cover's own color.
            fun channel(sum: (Hue) -> Float) = Math.round(near.sumOf { sum(it).toDouble() } / weight).toInt().coerceIn(0, 255)
            val argb = (0xFF shl 24) or (channel { it.red } shl 16) or (channel { it.green } shl 8) or channel { it.blue }
            val vivid = near.sumOf { it.chroma.toDouble() }.toFloat() / count
            // Area counts, but much less than vividness.
            val score = vivid * vivid * Math.pow(share.toDouble(), 0.35).toFloat() *
                (0.5f + 0.5f * bins[index].count / count)
            Candidate(argb, com.chrismdz.vinylplayer.settings.AccentColorValue.toHsl(argb).hue, score)
        }.sortedByDescending { it.score }
        val primary = candidates.firstOrNull() ?: return null
        val secondary = candidates.firstOrNull {
            val distance = kotlin.math.abs(it.hue - primary.hue).let { d -> minOf(d, 360f - d) }
            distance >= 40f && it.score >= primary.score * 0.3f
        }
        return Accents(primary.color, secondary?.color)
    }

    /** Sampled more finely than the backdrop, so thin lettering is not skipped over. */
    fun accentsFromBitmap(bitmap: Bitmap): Accents? = accentsFromPixels(samplePixels(bitmap, ACCENT_SIDE))

    fun ambienceFromBitmap(bitmap: Bitmap): Pair<Int, Int>? = ambienceFromPixels(samplePixels(bitmap))

    /** About [side]×[side] evenly spaced pixels: enough for color statistics, cheap on any cover size. */
    private fun samplePixels(bitmap: Bitmap, side: Int = 32): IntArray {
        val stepX = ((bitmap.width + side - 1) / side).coerceAtLeast(1)
        val stepY = ((bitmap.height + side - 1) / side).coerceAtLeast(1)
        val pixels = ArrayList<Int>(side * side)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                pixels += bitmap.getPixel(x, y)
                x += stepX
            }
            y += stepY
        }
        return pixels.toIntArray()
    }
}
