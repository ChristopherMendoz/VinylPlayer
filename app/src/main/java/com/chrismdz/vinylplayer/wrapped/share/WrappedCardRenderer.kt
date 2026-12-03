package com.chrismdz.vinylplayer.wrapped.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils

internal data class CardRow(
    val rank: String,
    val title: String,
    val subtitle: String,
    val image: Bitmap?,
    val round: Boolean = false
)

/** A period at a glance, laid out like its card on screen. */
internal data class SummaryPoster(
    val badge: String,
    val title: String,
    /** Dates, for a week. */
    val footnote: String?,
    val artists: List<String>,
    val songs: List<String>,
    val minutes: String,
    val extraLabel: String,
    val extraValue: String
)

/** Everything a card shows; empty parts take no space. */
internal data class WrappedCard(
    val eyebrow: String,
    val headline: String,
    val giant: String? = null,
    val giantCaption: String? = null,
    val hero: Bitmap? = null,
    val showHero: Boolean = false,
    val roundHero: Boolean = false,
    val title: String? = null,
    val subtitle: String? = null,
    val barsMs: List<Long> = emptyList(),
    /** One letter under each bar. */
    val barLabels: String = "",
    val rows: List<CardRow> = emptyList(),
    /** Value to label. */
    val stats: List<Pair<String, String>> = emptyList(),
    val footnote: String? = null,
    /** When present, the card is drawn as the summary poster, with [hero] as its picture. */
    val poster: SummaryPoster? = null
)

/**
 * Draws a Wrapped card in a fixed 1080×1920 space. Preview and export use this same drawing.
 */
internal object WrappedCardRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1920
    private const val W = WIDTH.toFloat()
    private const val H = HEIGHT.toFloat()
    private const val MARGIN = 90f
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val MUTED = 0xB3FFFFFF.toInt()
    private const val SURFACE = 0xFF181818.toInt()
    private const val BACKGROUND = 0xFF090909.toInt()
    private const val GOLD = 0xFFE4B45B.toInt()
    private const val CREAM = 0xFFF3E9D2.toInt()
    private const val RECORD = 0xFF080706.toInt()

    private val bold: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val regular: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val serif: Typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)

    fun draw(canvas: Canvas, card: WrappedCard, accent: Int) {
        card.poster?.let { return poster(canvas, card, it) }
        canvas.drawColor(BACKGROUND)
        glow(canvas, W * 0.1f, H * 0.05f, W, accent, 0.30f)
        glow(canvas, W * 0.95f, H * 0.92f, W * 0.8f, accent, 0.18f)
        grooves(canvas, accent)

        var y = MARGIN
        y = centered(canvas, card.eyebrow.uppercase(), paint(30f, accent, bold).apply { letterSpacing = 0.24f }, y) + 26f
        y = centered(canvas, card.headline, paint(68f, WHITE, serif), y) + 48f

        card.giant?.let { giant ->
            val giantPaint = paint(250f, accent, bold)
            while (giantPaint.measureText(giant) > W - MARGIN * 2 && giantPaint.textSize > 80f) giantPaint.textSize -= 6f
            y = centered(canvas, giant, giantPaint, y) + 6f
        }
        card.giantCaption?.let { y = centered(canvas, it, paint(44f, MUTED, medium), y) + 56f }

        if (card.showHero) {
            val side = 700f
            val rect = RectF((W - side) / 2f, y, (W + side) / 2f, y + side)
            picture(canvas, card.hero, rect, if (card.roundHero) side / 2f else 34f, accent, card.title)
            y = rect.bottom + 52f
        }
        card.title?.let { y = centered(canvas, it, paint(62f, WHITE, bold), y) + 16f }
        card.subtitle?.let { y = centered(canvas, it, paint(40f, MUTED, regular), y) + 44f }

        if (card.barsMs.isNotEmpty()) y = bars(canvas, card.barsMs, card.barLabels, accent, y) + 56f

        card.rows.forEach { row ->
            val rect = RectF(MARGIN - 20f, y, W - MARGIN + 20f, y + 164f)
            canvas.drawRoundRect(rect, 30f, 30f, fill(withAlpha(SURFACE, 0.86f)))
            val rank = paint(48f, accent, bold).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(row.rank, rect.left + 54f, rect.centerY() - (rank.ascent() + rank.descent()) / 2f, rank)
            val image = RectF(rect.left + 108f, rect.top + 18f, rect.left + 236f, rect.bottom - 18f)
            picture(canvas, row.image, image, if (row.round) 64f else 16f, accent, row.title)
            val textX = image.right + 32f
            val width = rect.right - 32f - textX
            line(canvas, row.title, paint(42f, WHITE, bold), textX, rect.top + 34f, width)
            line(canvas, row.subtitle, paint(32f, MUTED, regular), textX, rect.top + 94f, width)
            y = rect.bottom + 18f
        }

        if (card.stats.isNotEmpty()) {
            val top = (y + 28f).coerceAtMost(H - 380f)
            val column = (W - MARGIN * 2) / card.stats.size
            card.stats.forEachIndexed { index, (value, label) ->
                val x = MARGIN + column * index + column / 2f
                line(canvas, value, paint(64f, accent, bold), x, top, column - 20f, Paint.Align.CENTER)
                line(canvas, label, paint(30f, MUTED, regular), x, top + 86f, column - 20f, Paint.Align.CENTER)
            }
        }

        card.footnote?.let { line(canvas, it, paint(28f, MUTED, regular), W / 2f, H - 172f, W - MARGIN * 2, Paint.Align.CENTER) }
        brand(canvas, accent)
    }

    private fun poster(canvas: Canvas, card: WrappedCard, poster: SummaryPoster) {
        canvas.drawColor(BACKGROUND)
        glow(canvas, W * 0.9f, H * 0.95f, W, GOLD, 0.28f)
        glow(canvas, W * 0.1f, H * 0.1f, W * 0.9f, GOLD, 0.2f)
        canvas.drawRoundRect(RectF(36f, 36f, W - 36f, H - 36f), 46f, 46f, stroke(GOLD, 4f))
        canvas.drawRoundRect(RectF(58f, 58f, W - 58f, H - 58f), 32f, 32f, stroke(withAlpha(GOLD, 0.35f), 2f))

        centered(canvas, poster.badge, paint(36f, GOLD, serif).apply { letterSpacing = 0.18f }, 108f)
        centered(canvas, poster.title, paint(72f, CREAM, serif), 172f)
        poster.footnote?.let { centered(canvas, it, paint(30f, withAlpha(CREAM, 0.7f), regular), 1710f) }

        // The record, with the picture as its label.
        val cy = 610f
        canvas.drawCircle(W / 2f, cy, 320f, fill(RECORD))
        var ring = 306f
        while (ring > 222f) {
            canvas.drawCircle(W / 2f, cy, ring, stroke(withAlpha(WHITE, 0.08f), 2f))
            ring -= 14f
        }
        canvas.drawCircle(W / 2f, cy, 320f, stroke(withAlpha(GOLD, 0.6f), 3f))
        picture(canvas, card.hero, RectF(W / 2f - 212f, cy - 212f, W / 2f + 212f, cy + 212f), 212f, GOLD, poster.artists.firstOrNull())
        canvas.drawCircle(W / 2f, cy, 13f, fill(RECORD))

        centered(canvas, poster.minutes, paint(150f, CREAM, serif), 950f)
        centered(canvas, "minutos girando", paint(38f, GOLD, regular), 1122f)

        val label = paint(28f, GOLD, serif)
        val name = paint(36f, CREAM, regular)
        listOf(Triple(104f, "CARA A · TEMAS", poster.songs), Triple(560f, "CARA B · VOCES", poster.artists)).forEach { (x, title, names) ->
            line(canvas, title, label, x, 1220f, 416f)
            names.forEachIndexed { index, entry -> line(canvas, "${index + 1}. $entry", name, x, 1280f + index * 58f, 416f) }
        }
        centered(canvas, "${poster.extraLabel}: ${poster.extraValue}", paint(40f, GOLD, serif), 1640f)
        brand(canvas, GOLD)
    }

    private fun bars(canvas: Canvas, values: List<Long>, labels: String, accent: Int, top: Float): Float {
        val height = 340f
        val gap = 16f
        val width = (W - MARGIN * 2 - gap * (values.size - 1)) / values.size
        val max = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        values.forEachIndexed { index, value ->
            val x = MARGIN + index * (width + gap)
            val barHeight = if (value > 0) (height * value / max).coerceAtLeast(10f) else 4f
            val color = if (value == max) accent else withAlpha(accent, 0.4f)
            canvas.drawRoundRect(RectF(x, top + height - barHeight, x + width, top + height), 10f, 10f, fill(color))
            val label = paint(28f, MUTED, medium).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(labels.getOrElse(index) { ' ' }.toString(), x + width / 2f, top + height + 44f, label)
        }
        return top + height + 56f
    }

    /** Faint record grooves behind the content: the app's own signature. */
    private fun grooves(canvas: Canvas, accent: Int) {
        val paint = stroke(withAlpha(accent, 0.07f), 2f)
        var radius = 180f
        while (radius < 760f) {
            canvas.drawCircle(W, 0f, radius, paint)
            radius += 38f
        }
    }

    private fun brand(canvas: Canvas, accent: Int) {
        val paint = paint(32f, MUTED, medium)
        val label = "VinylPlayer · Vinyl Wrapped"
        val start = (W - (paint.measureText(label) + 34f)) / 2f
        val baseline = H - 84f
        canvas.drawCircle(start + 9f, baseline - 11f, 9f, fill(accent))
        canvas.drawText(label, start + 34f, baseline, paint)
    }

    private fun picture(canvas: Canvas, bitmap: Bitmap?, rect: RectF, radius: Float, accent: Int, name: String?) {
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        if (bitmap != null && !bitmap.isRecycled) {
            val side = minOf(bitmap.width, bitmap.height)
            val source = Rect((bitmap.width - side) / 2, (bitmap.height - side) / 2, (bitmap.width + side) / 2, (bitmap.height + side) / 2)
            canvas.drawBitmap(bitmap, source, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRect(rect, fill(SURFACE))
            canvas.drawRect(rect, fill(withAlpha(accent, 0.22f)))
            val initial = paint(rect.height() * 0.42f, WHITE, serif).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(
                name?.trim()?.take(1)?.uppercase()?.ifEmpty { null } ?: "♪",
                rect.centerX(), rect.centerY() - (initial.ascent() + initial.descent()) / 2f, initial
            )
        }
        canvas.restore()
    }

    /** One centered, ellipsized line with its top at [top]; returns its bottom. */
    private fun centered(canvas: Canvas, text: String, paint: TextPaint, top: Float): Float {
        line(canvas, text, paint, W / 2f, top, W - MARGIN * 2, Paint.Align.CENTER)
        return top + paint.descent() - paint.ascent()
    }

    private fun line(canvas: Canvas, text: String, paint: TextPaint, x: Float, top: Float, maxWidth: Float, align: Paint.Align = Paint.Align.LEFT) {
        paint.textAlign = align
        val fitted = TextUtils.ellipsize(text, paint, maxWidth.coerceAtLeast(1f), TextUtils.TruncateAt.END).toString()
        canvas.drawText(fitted, x, top - paint.ascent(), paint)
    }

    private fun glow(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int, alpha: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = RadialGradient(cx, cy, radius, withAlpha(color, alpha), withAlpha(color, 0f), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, paint)
    }

    private fun paint(size: Float, color: Int, typeface: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        this.typeface = typeface
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or (color and 0x00FFFFFF)
}
