package com.chrismdz.vinylplayer.theme

/** Limits that keep editing and drawing cheap, and imported files bounded. */
internal object ThemeLimits {
    const val FORMAT_VERSION = 1
    const val MAX_LAYERS = 4
    const val MIN_STOPS = 2
    const val MAX_STOPS = 8
    const val MIN_MESH_POINTS = 2
    const val MAX_MESH_POINTS = 6
    const val MAX_NAME = 40
    const val MAX_THEMES = 40
    const val MAX_FILE_CHARS = 256 * 1024
}

/**
 * What a layer paints. The first five fill the area with colour; the last three are effects that lay a pattern
 * (vinyl grooves, grain, a darkened edge) over what is below, using the first colour of the layer.
 */
enum class BackgroundKind(val title: String, val key: String, val isEffect: Boolean = false) {
    SOLID("Sólido", "solid"),
    LINEAR("Lineal", "linear"),
    RADIAL("Radial", "radial"),
    SWEEP("Barrido", "sweep"),
    MESH("Malla", "mesh"),
    GROOVES("Surcos de vinilo", "grooves", isEffect = true),
    GRAIN("Grano", "grain", isEffect = true),
    VIGNETTE("Viñeta", "vignette", isEffect = true);

    companion object {
        fun fromKey(key: String): BackgroundKind? = entries.firstOrNull { it.key == key }
    }
}

/** A colour of a gradient at [position] (0–1). [argb] may be translucent. */
data class GradientStop(val position: Float, val argb: Int)

/** A blob of colour of a mesh gradient: where it is (0–1 of the area), its colour and how far it reaches. */
data class MeshPoint(val x: Float, val y: Float, val argb: Int, val radius: Float = 0.7f)

/**
 * One fill: a solid colour, a gradient, a mesh of colour blobs or an effect. Angles are in degrees, clockwise on the screen:
 * for a linear gradient 0° runs left to right and 90° top to bottom; for a sweep it is where it starts.
 * Centres and radius are fractions of the area; [reversed] flips the order of the colours.
 */
data class BackgroundSpec(
    val kind: BackgroundKind,
    val stops: List<GradientStop>,
    val angle: Float = 90f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    /** Radial only: fraction of the larger side. */
    val radius: Float = 0.8f,
    val reversed: Boolean = false,
    /** Mesh only: 2–6 blobs of colour blended smoothly into one another. */
    val points: List<MeshPoint> = emptyList()
) {
    companion object {
        fun solid(argb: Int) = BackgroundSpec(BackgroundKind.SOLID, listOf(GradientStop(0f, argb), GradientStop(1f, argb)))
    }
}

/** A layer of the background: a fill, drawn with its own opacity over the layers below. */
data class ThemeLayer(
    val id: String,
    val spec: BackgroundSpec,
    val enabled: Boolean = true,
    val opacity: Float = 1f
)

/**
 * What each colour of a theme is for. Every role maps onto the tokens that MaterialTheme already
 * serves to the whole app, so a theme reaches every screen without each one knowing about it.
 */
enum class ColorRole(
    val key: String,
    val title: String,
    val group: String,
    val hint: String,
    /** Lowest opacity that is applied; the picker offers alpha only when [alphaEditable]. */
    val minAlpha: Float,
    val alphaEditable: Boolean,
    /** Added after the first version of the format: a document without it is still valid and gets the default. */
    val optional: Boolean = false
) {
    BACKGROUND("background", "Fondo general", "Fondo", "Debajo de todas las capas y detrás de las pantallas.", 1f, false),
    CARD("card", "Tarjetas y paneles", "Superficies", "Tarjetas, filas, barras fijas y paneles.", 0.6f, true),
    SHEET("sheet", "Diálogos, menús y hojas", "Superficies", "Diálogos, menús y hojas inferiores.", 1f, false),
    ACCENT("accent", "Acento", "Acento", "Botones, selección, progreso e indicadores.", 1f, false),
    TEXT("text", "Texto principal", "Texto", "Títulos y texto de lectura.", 1f, false),
    TEXT_SECONDARY("text_secondary", "Texto secundario", "Texto", "Descripciones y detalles.", 1f, false),
    OUTLINE("outline", "Líneas y bordes", "Detalles", "Separadores y contornos.", 0f, true),
    NAVIGATION("navigation", "Barras fijas", "Navegación", "Barra inferior, barra superior y paneles anclados.", 1f, false, optional = true),
    TEXT_DISABLED("text_disabled", "Texto deshabilitado", "Texto", "Opciones no disponibles en píldoras y controles propios.", 0f, true, optional = true);

    companion object {
        fun fromKey(key: String): ColorRole? = entries.firstOrNull { it.key == key }
    }
}

/**
 * A complete custom theme. Pure data, so it is stored as one JSON document and can be copied,
 * edited as a draft and compared. [dark] only says whether the system bars and the parts of the
 * app that follow dark or light rules should treat it as a dark theme; the colours are the user's own.
 */
data class CustomTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val colors: Map<ColorRole, Int>,
    val layers: List<ThemeLayer>,
    /** Own background for the player when its background is set to a solid colour; empty means the general layers. */
    val playerLayers: List<ThemeLayer> = emptyList(),
    val createdAt: Long,
    val modifiedAt: Long,
    val builtIn: Boolean = false,
    val version: Int = ThemeLimits.FORMAT_VERSION
) {
    fun color(role: ColorRole): Int = colors[role] ?: DEFAULT_COLORS.getValue(role)

    /** The colour as it is applied: roles without editable alpha are opaque, the others keep at least their minimum. */
    fun applied(role: ColorRole): Int {
        val argb = color(role)
        val alpha = if (role.alphaEditable) maxOf(ColorMath.alpha(argb), Math.round(role.minAlpha * 255f)) else 255
        return ColorMath.withAlpha(argb, alpha)
    }

    fun withColor(role: ColorRole, argb: Int): CustomTheme = copy(colors = colors + (role to argb))

    companion object {
        /** A neutral dark theme: what a new one starts from. */
        val DEFAULT_COLORS: Map<ColorRole, Int> = mapOf(
            ColorRole.BACKGROUND to 0xFF0B0B10.toInt(),
            ColorRole.CARD to 0xFF1A1A22.toInt(),
            ColorRole.SHEET to 0xFF14141B.toInt(),
            ColorRole.ACCENT to 0xFF8E7CFF.toInt(),
            ColorRole.TEXT to 0xFFFFFFFF.toInt(),
            ColorRole.TEXT_SECONDARY to 0xFFB5B5C2.toInt(),
            ColorRole.OUTLINE to 0x38FFFFFF,
            ColorRole.NAVIGATION to 0xFF14141B.toInt(),
            ColorRole.TEXT_DISABLED to 0x66FFFFFF
        )
    }
}
