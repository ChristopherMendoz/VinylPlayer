package com.chrismdz.vinylplayer.theme

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

/** Why a theme document was refused; the message is for the user. */
internal class ThemeFormatException(message: String) : Exception(message)

internal sealed interface ThemeParse {
    data class Ok(val theme: CustomTheme) : ThemeParse
    data class Invalid(val message: String) : ThemeParse
}

/**
 * The theme as a JSON document: how it is stored and how it is exported and imported. Reading is strict:
 * a document is data, never code, and everything in it is checked (version, colours, counts, ranges)
 * before a theme exists. Nothing is read from it that is not in the model.
 *
 * Colours are `#RRGGBBAA` text. Unknown keys are ignored; missing or malformed ones refuse the document.
 */
internal object ThemeJson {
    fun toJson(theme: CustomTheme): JSONObject = JSONObject().apply {
        put("format", ThemeLimits.FORMAT_VERSION)
        put("id", theme.id)
        put("name", theme.name)
        put("dark", theme.dark)
        put("createdAt", theme.createdAt)
        put("modifiedAt", theme.modifiedAt)
        put("colors", JSONObject().apply {
            ColorRole.entries.forEach { role -> put(role.key, ColorMath.toHex(theme.color(role), includeAlpha = true)) }
        })
        put("layers", JSONArray().apply { theme.layers.forEach { put(layerToJson(it)) } })
        put("playerLayers", JSONArray().apply { theme.playerLayers.forEach { put(layerToJson(it)) } })
    }

    private fun layerToJson(layer: ThemeLayer) = JSONObject().apply {
        put("id", layer.id)
        put("enabled", layer.enabled)
        put("opacity", layer.opacity.toDouble())
        put("kind", layer.spec.kind.key)
        put("angle", layer.spec.angle.toDouble())
        put("centerX", layer.spec.centerX.toDouble())
        put("centerY", layer.spec.centerY.toDouble())
        put("radius", layer.spec.radius.toDouble())
        put("reversed", layer.spec.reversed)
        put("points", JSONArray().apply {
            layer.spec.points.forEach { point ->
                put(JSONObject().apply {
                    put("x", point.x.toDouble())
                    put("y", point.y.toDouble())
                    put("radius", point.radius.toDouble())
                    put("color", ColorMath.toHex(point.argb, includeAlpha = true))
                })
            }
        })
        put("stops", JSONArray().apply {
            layer.spec.stops.forEach { stop ->
                put(JSONObject().apply {
                    put("position", stop.position.toDouble())
                    put("color", ColorMath.toHex(stop.argb, includeAlpha = true))
                })
            }
        })
    }

    /** For exporting: the document as text. */
    fun export(theme: CustomTheme): String = toJson(theme).toString(2)

    /**
     * Reads an imported document. The theme gets a fresh id and is never built-in, so an imported file
     * cannot replace a preset or another theme.
     */
    fun parseImport(text: String, now: Long): ThemeParse {
        if (text.length > ThemeLimits.MAX_FILE_CHARS) return ThemeParse.Invalid("El archivo es demasiado grande para ser un tema.")
        return try {
            val theme = read(JSONObject(text))
            ThemeParse.Ok(theme.copy(id = newId(), builtIn = false, createdAt = now, modifiedAt = now))
        } catch (error: ThemeFormatException) {
            ThemeParse.Invalid(error.message ?: "El archivo no es un tema válido.")
        } catch (error: JSONException) {
            ThemeParse.Invalid("El archivo no es un documento de tema válido.")
        }
    }

    /** Reads one stored theme; null when it is damaged (it is then skipped, not fatal). */
    fun parseStored(json: JSONObject): CustomTheme? = try {
        read(json)
    } catch (error: ThemeFormatException) {
        null
    } catch (error: JSONException) {
        null
    }

    fun newId(): String = "theme-" + UUID.randomUUID().toString()

    private fun read(json: JSONObject): CustomTheme {
        val format = json.optInt("format", -1)
        if (format < 1) throw ThemeFormatException("Falta la versión del formato del tema.")
        if (format > ThemeLimits.FORMAT_VERSION) {
            throw ThemeFormatException("Este tema usa un formato más nuevo (v$format) que el de esta versión de VinylPlayer.")
        }
        val name = json.optString("name").trim()
        if (name.isEmpty()) throw ThemeFormatException("El tema no tiene nombre.")
        val id = json.optString("id").trim()
        if (id.isEmpty() || id.length > 80) throw ThemeFormatException("El tema no tiene un identificador válido.")
        if (!json.has("dark")) throw ThemeFormatException("Falta indicar si el tema es oscuro o claro.")

        val colorsJson = json.optJSONObject("colors") ?: throw ThemeFormatException("El tema no tiene colores.")
        val colors = ColorRole.entries.associateWith { role ->
            // Roles added after the first documents are optional: a file without them gets the default.
            if (role.optional && !colorsJson.has(role.key)) {
                CustomTheme.DEFAULT_COLORS.getValue(role)
            } else {
                ColorMath.parseHex(colorsJson.optString(role.key, "")) ?: throw ThemeFormatException("Color no válido en «${role.title}».")
            }
        }
        val layers = readLayers(json.optJSONArray("layers"), "el fondo")
        val playerLayers = readLayers(json.optJSONArray("playerLayers"), "el reproductor")
        return CustomTheme(
            id = id,
            name = name.take(ThemeLimits.MAX_NAME),
            dark = json.getBoolean("dark"),
            colors = colors,
            layers = layers,
            playerLayers = playerLayers,
            createdAt = json.optLong("createdAt", 0L),
            modifiedAt = json.optLong("modifiedAt", 0L),
            builtIn = false,
            version = format
        )
    }

    private fun readLayers(array: JSONArray?, where: String): List<ThemeLayer> {
        if (array == null) return emptyList()
        if (array.length() > ThemeLimits.MAX_LAYERS) {
            throw ThemeFormatException("Hay más de ${ThemeLimits.MAX_LAYERS} capas en $where.")
        }
        return (0 until array.length()).map { index ->
            readLayer(array.optJSONObject(index) ?: throw ThemeFormatException("La capa ${index + 1} de $where está dañada."), index)
        }
    }

    private fun readLayer(json: JSONObject, index: Int): ThemeLayer {
        val label = "capa ${index + 1}"
        val kind = BackgroundKind.fromKey(json.optString("kind")) ?: throw ThemeFormatException("Tipo de degradado desconocido en la $label.")
        val stopsJson = json.optJSONArray("stops") ?: throw ThemeFormatException("La $label no tiene colores.")
        if (stopsJson.length() < ThemeLimits.MIN_STOPS || stopsJson.length() > ThemeLimits.MAX_STOPS) {
            throw ThemeFormatException("La $label debe tener entre ${ThemeLimits.MIN_STOPS} y ${ThemeLimits.MAX_STOPS} colores.")
        }
        val stops = (0 until stopsJson.length()).map { stopIndex ->
            val stop = stopsJson.optJSONObject(stopIndex) ?: throw ThemeFormatException("Un color de la $label está dañado.")
            GradientStop(
                number(stop, "position", 0f, 1f, label),
                ColorMath.parseHex(stop.optString("color")) ?: throw ThemeFormatException("Color no válido en la $label.")
            )
        }
        val points = readPoints(json.optJSONArray("points"), kind, label)
        return ThemeLayer(
            id = json.optString("id").ifBlank { "layer-$index" }.take(60),
            enabled = json.optBoolean("enabled", true),
            opacity = number(json, "opacity", 0f, 1f, label),
            spec = BackgroundSpec(
                kind = kind,
                stops = stops,
                angle = number(json, "angle", -720f, 720f, label),
                centerX = number(json, "centerX", -1f, 2f, label),
                centerY = number(json, "centerY", -1f, 2f, label),
                radius = number(json, "radius", 0.05f, 4f, label),
                reversed = json.optBoolean("reversed", false),
                points = points
            )
        )
    }

    /** The blobs of a mesh. Other kinds carry none; a mesh needs between the minimum and maximum. */
    private fun readPoints(array: JSONArray?, kind: BackgroundKind, label: String): List<MeshPoint> {
        val count = array?.length() ?: 0
        if (kind != BackgroundKind.MESH) return emptyList()
        if (array == null || count < ThemeLimits.MIN_MESH_POINTS || count > ThemeLimits.MAX_MESH_POINTS) {
            throw ThemeFormatException("La malla de la $label debe tener entre ${ThemeLimits.MIN_MESH_POINTS} y ${ThemeLimits.MAX_MESH_POINTS} puntos.")
        }
        return (0 until count).map { i ->
            val point = array.optJSONObject(i) ?: throw ThemeFormatException("Un punto de la malla de la $label está dañado.")
            MeshPoint(
                x = number(point, "x", -0.5f, 1.5f, label),
                y = number(point, "y", -0.5f, 1.5f, label),
                argb = ColorMath.parseHex(point.optString("color")) ?: throw ThemeFormatException("Color no válido en un punto de la $label."),
                radius = number(point, "radius", 0.05f, 2f, label)
            )
        }
    }

    /** A finite number within the range; anything else refuses the document. */
    private fun number(json: JSONObject, key: String, low: Float, high: Float, label: String): Float {
        if (!json.has(key)) throw ThemeFormatException("Falta «$key» en la $label.")
        val value = json.optDouble(key, Double.NaN)
        if (value.isNaN() || value.isInfinite() || value < low || value > high) {
            throw ThemeFormatException("Valor fuera de rango en «$key» de la $label.")
        }
        return value.toFloat()
    }
}
