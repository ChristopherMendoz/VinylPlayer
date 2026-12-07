package com.chrismdz.vinylplayer.theme

/** One pair of colours of a theme that is hard to read. [suggested] is the colour of [role] that would fix it. */
internal data class ContrastIssue(
    val role: ColorRole,
    val against: String,
    val ratio: Double,
    val required: Double,
    val suggested: Int
)

/**
 * WCAG-style contrast checks of a theme. Over a gradient the colour behind the text changes from place to place,
 * so the background is sampled along the gradients and the worst place decides, not an average.
 * The checks only warn: the user may keep any combination, and nothing is changed without asking.
 */
internal object ThemeContrast {
    private const val SAMPLES = 9
    private const val TEXT = 4.5
    private const val SECONDARY_TEXT = 3.0
    private const val ACCENT = 3.0

    /** The colour of a gradient at [t] (0–1), blending between its stops (alpha included). */
    fun colorAt(spec: BackgroundSpec, t: Float): Int {
        val stops = spec.orderedStops()
        if (stops.isEmpty()) return 0
        when (spec.kind) {
            // Along a mesh the colour is that of one blob or another: each is a place text may end up over.
            BackgroundKind.MESH -> {
                if (spec.points.isEmpty()) return 0
                val point = spec.points[Math.round(t.coerceIn(0f, 1f) * (spec.points.size - 1))]
                return ColorMath.withAlpha(point.argb, Math.round(ColorMath.alpha(point.argb) * 0.85f))
            }
            // Hairlines and grain are texture, not a surface text is read against.
            BackgroundKind.GROOVES, BackgroundKind.GRAIN -> return 0
            // A vignette only reaches the edges of the screen.
            BackgroundKind.VIGNETTE -> return if (t >= 0.8f) stops.first().argb else 0
            else -> Unit
        }
        if (spec.kind == BackgroundKind.SOLID || stops.size == 1) return stops.first().argb
        val x = t.coerceIn(0f, 1f)
        if (x <= stops.first().position) return stops.first().argb
        if (x >= stops.last().position) return stops.last().argb
        val upper = stops.indexOfFirst { it.position >= x }
        val a = stops[upper - 1]
        val b = stops[upper]
        val span = (b.position - a.position).coerceAtLeast(1e-6f)
        val f = (x - a.position) / span
        fun mix(x1: Int, x2: Int) = Math.round(x1 + (x2 - x1) * f)
        return ColorMath.rgb(
            mix(ColorMath.alpha(a.argb), ColorMath.alpha(b.argb)),
            mix(ColorMath.red(a.argb), ColorMath.red(b.argb)),
            mix(ColorMath.green(a.argb), ColorMath.green(b.argb)),
            mix(ColorMath.blue(a.argb), ColorMath.blue(b.argb))
        )
    }

    /** What the screen background looks like at [SAMPLES] places along the gradients, all layers stacked. */
    fun backgroundSamples(theme: CustomTheme): List<Int> = List(SAMPLES) { index ->
        val t = index / (SAMPLES - 1f)
        var shown = ColorMath.opaque(theme.applied(ColorRole.BACKGROUND))
        theme.layers.forEach { layer ->
            if (layer.enabled) {
                val color = colorAt(layer.spec, t)
                val alpha = Math.round(ColorMath.alpha(color) * layer.opacity.coerceIn(0f, 1f))
                shown = ColorMath.composite(ColorMath.withAlpha(color, alpha), shown)
            }
        }
        shown
    }

    fun check(theme: CustomTheme): List<ContrastIssue> {
        val issues = mutableListOf<ContrastIssue>()
        val screen = backgroundSamples(theme)
        val card = theme.applied(ColorRole.CARD)
        val sheet = ColorMath.opaque(theme.applied(ColorRole.SHEET))
        val bars = ColorMath.opaque(theme.applied(ColorRole.NAVIGATION))
        // Cards seen over the screen background, wherever they are.
        val cardOnScreen = screen.map { ColorMath.composite(card, it) }

        fun test(role: ColorRole, against: String, backgrounds: List<Int>, required: Double) {
            val foreground = theme.applied(role)
            val worst = backgrounds.minBy { ColorMath.contrast(foreground, it) }
            val ratio = ColorMath.contrast(foreground, worst)
            if (ratio < required) {
                // Fix against the worst place, then confirm it also holds against all of them.
                var fixed = ColorMath.readableOn(foreground, worst, required)
                if (backgrounds.any { ColorMath.contrast(fixed, it) < required }) {
                    val white = ColorMath.withAlpha(0xFFFFFFFF.toInt(), ColorMath.alpha(foreground))
                    val black = ColorMath.withAlpha(0xFF000000.toInt(), ColorMath.alpha(foreground))
                    fixed = listOf(fixed, white, black).maxBy { candidate -> backgrounds.minOf { ColorMath.contrast(candidate, it) } }
                }
                issues += ContrastIssue(role, against, ratio, required, fixed)
            }
        }
        test(ColorRole.TEXT, "el fondo", screen, TEXT)
        test(ColorRole.TEXT, "las tarjetas", cardOnScreen, TEXT)
        test(ColorRole.TEXT, "los diálogos y menús", listOf(sheet), TEXT)
        test(ColorRole.TEXT, "las barras fijas", listOf(bars), TEXT)
        test(ColorRole.TEXT_SECONDARY, "el fondo", screen, SECONDARY_TEXT)
        test(ColorRole.TEXT_SECONDARY, "las tarjetas", cardOnScreen, SECONDARY_TEXT)
        test(ColorRole.ACCENT, "el fondo", screen, ACCENT)
        test(ColorRole.ACCENT, "las tarjetas", cardOnScreen, ACCENT)
        test(ColorRole.ACCENT, "las barras fijas", listOf(bars), ACCENT)
        return issues
    }

    /**
     * [theme] with the suggested colours applied. A colour may fail against several backgrounds, so the check
     * is repeated after each round until nothing is left to fix (or a few rounds have passed).
     */
    fun withFixes(theme: CustomTheme): CustomTheme {
        var current = theme
        repeat(4) {
            val issues = check(current)
            if (issues.isEmpty()) return current
            current = issues.groupBy { it.role }.entries.fold(current) { updated, (role, forRole) ->
                updated.withColor(role, forRole.minBy { it.ratio }.suggested)
            }
        }
        return current
    }
}
