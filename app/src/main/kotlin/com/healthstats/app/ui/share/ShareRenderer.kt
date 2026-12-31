package com.healthstats.app.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import androidx.core.content.res.ResourcesCompat
import com.healthstats.app.R
import com.healthstats.app.data.model.RoutePoint
import com.healthstats.app.data.remote.MapTile
import com.healthstats.app.data.remote.MapTiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

/** Size of the picture, in pixels. */
enum class ShareFormat(val width: Int, val height: Int) {
    Story(1080, 1920),
    Portrait(1080, 1350),
    Square(1080, 1080),
}

/** What is behind the route. Sticker = transparent, to put over one's own photo in a story. */
enum class ShareBackground { Map, DarkMap, Color, Photo, Sticker }

class ShareStat(val label: String, val value: String)

class ShareSpec(
    val format: ShareFormat,
    val background: ShareBackground,
    val accent: Int,
    val title: String,
    val subtitle: String,
    val stats: List<ShareStat>,
    val route: List<RoutePoint>,
    val photo: Bitmap? = null,
)

/** [mapMissing]: some map squares could not be downloaded. */
class ShareResult(val bitmap: Bitmap, val mapMissing: Boolean)

private fun worldX(lon: Double): Double = (lon + 180.0) / 360.0
private fun worldY(lat: Double): Double {
    val r = lat.coerceIn(-85.0, 85.0) * PI / 180.0
    return (1.0 - ln(tan(PI / 4 + r / 2)) / PI) / 2.0
}

/** Where the world lands on the picture. [world] = side of the whole world in pixels. */
private class Frame(val world: Double, val left: Double, val top: Double) {
    fun x(lon: Double) = (worldX(lon) * world - left).toFloat()
    fun y(lat: Double) = (worldY(lat) * world - top).toFloat()
}

/** A frame that puts the whole route inside [area] of the picture. */
private fun frameFor(route: List<RoutePoint>, area: RectF): Frame {
    val xs = route.map { worldX(it.lng) }
    val ys = route.map { worldY(it.lat) }
    val spanX = (xs.max() - xs.min()).coerceAtLeast(2e-6)
    val spanY = (ys.max() - ys.min()).coerceAtLeast(2e-6)
    val world = min(area.width() / spanX, area.height() / spanY)
    val cx = (xs.max() + xs.min()) / 2
    val cy = (ys.max() + ys.min()) / 2
    return Frame(world, cx * world - area.centerX(), cy * world - area.centerY())
}

private class MapInk(
    val land: Int, val water: Int, val green: Int, val building: Int,
    val street: Int, val main: Int, val motorway: Int, val label: Int,
)

private val LightInk = MapInk(0xFFF4F1EC.toInt(), 0xFFAFD3E8.toInt(), 0xFFD3E8C8.toInt(), 0xFFE3DED6.toInt(), 0xFFFFFFFF.toInt(), 0xFFFBE7B0.toInt(), 0xFFF6C879.toInt(), 0xFF57534E.toInt())
private val DarkInk = MapInk(0xFF15171C.toInt(), 0xFF0C2438.toInt(), 0xFF152419.toInt(), 0xFF1F2229.toInt(), 0xFF2B2F37.toInt(), 0xFF3B4049.toInt(), 0xFF51576A.toInt(), 0xFF9CA3AF.toInt())

/** Draws the OpenStreetMap squares that cover the picture. Returns true if one is missing. */
private suspend fun drawMap(canvas: Canvas, frame: Frame, width: Int, height: Int, ink: MapInk, ppd: Float): Boolean {
    val zoom = log2(frame.world / (512.0 * ppd))
    val tz = floor(zoom).toInt().coerceIn(0, MapTiles.MAX_ZOOM)
    val n = 1 shl tz
    val side = frame.world / n
    val columns = floor(frame.left / side).toInt()..floor((frame.left + width) / side).toInt()
    val rows = floor(frame.top / side).toInt().coerceAtLeast(0)..floor((frame.top + height) / side).toInt().coerceAtMost(n - 1)
    canvas.drawColor(ink.land)
    // All squares are asked for before drawing: the picture is never shared half loaded
    val tiles = coroutineScope {
        columns.flatMap { c -> rows.map { r -> c to r } }.map { (c, r) ->
            async { Triple(c, r, MapTiles.load(tz, c.mod(n), r) ?: MapTiles.load(tz, c.mod(n), r)) }
        }.awaitAll()
    }
    var missing = false
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.label; textSize = 13f * ppd; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    val labels = ArrayList<Triple<Float, Float, String>>()
    val k = (side / MapTile.EXTENT).toFloat()
    for ((c, r, tile) in tiles) {
        if (tile == null) { missing = true; continue }
        val x = (c * side - frame.left).toFloat()
        val y = (r * side - frame.top).toFloat()
        val wide = max(1f, tz - 11f)
        fun stroke(dp: Float, color: Int) = line.apply { this.color = color; strokeWidth = dp * MapTile.EXTENT / 512f }
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(k, k)
        canvas.clipRect(0f, 0f, MapTile.EXTENT, MapTile.EXTENT)
        fun area(p: androidx.compose.ui.graphics.Path, color: Int) { fill.color = color; canvas.drawPath(p.asAndroidPath(), fill) }
        area(tile.green, ink.green)
        area(tile.water, ink.water)
        canvas.drawPath(tile.rivers.asAndroidPath(), stroke(1.5f, ink.water))
        if (tz >= 14) area(tile.buildings, ink.building)
        if (tz >= 13) canvas.drawPath(tile.paths.asAndroidPath(), stroke(0.8f, ink.street))
        if (tz >= 12) canvas.drawPath(tile.streets.asAndroidPath(), stroke(1.2f * wide, ink.street))
        if (tz >= 7) canvas.drawPath(tile.mainRoads.asAndroidPath(), stroke(1.4f * wide, ink.main))
        canvas.drawPath(tile.motorways.asAndroidPath(), stroke(1.8f * wide, ink.motorway))
        canvas.restore()
        for (l in tile.labels) {
            if (l.kind == "city" || l.kind == "town" || tz >= 12) labels.add(Triple(x + l.x * k, y + l.y * k, l.name))
        }
    }
    val used = ArrayList<RectF>()
    for ((x, y, name) in labels) {
        val w = labelPaint.measureText(name)
        val box = RectF(x - w / 2 - 8, y - labelPaint.textSize, x + w / 2 + 8, y + 8)
        if (x < 0 || x > width || y < 0 || y > height || used.any { RectF.intersects(it, box) }) continue
        used.add(box)
        canvas.drawText(name, x, y, labelPaint)
    }
    return missing
}

private fun drawRoute(canvas: Canvas, frame: Frame, route: List<RoutePoint>, accent: Int, casing: Int, s: Float) {
    val path = Path()
    route.forEachIndexed { i, p -> if (i == 0) path.moveTo(frame.x(p.lng), frame.y(p.lat)) else path.lineTo(frame.x(p.lng), frame.y(p.lat)) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    paint.color = casing
    paint.strokeWidth = 28f * s
    canvas.drawPath(path, paint)
    paint.color = accent
    paint.strokeWidth = 18f * s
    canvas.drawPath(path, paint)
    val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    for ((p, color) in listOf(route.first() to 0xFF34C759.toInt(), route.last() to 0xFFFF3B30.toInt())) {
        dot.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(frame.x(p.lng), frame.y(p.lat), 24f * s, dot)
        dot.color = color
        canvas.drawCircle(frame.x(p.lng), frame.y(p.lat), 16f * s, dot)
    }
}

/** Center crop of a photo over the whole picture. */
private fun drawPhoto(canvas: Canvas, photo: Bitmap, width: Int, height: Int) {
    val scale = max(width.toFloat() / photo.width, height.toFloat() / photo.height)
    val w = (width / scale).toInt()
    val h = (height / scale).toInt()
    val src = Rect((photo.width - w) / 2, (photo.height - h) / 2, (photo.width + w) / 2, (photo.height + h) / 2)
    canvas.drawBitmap(photo, src, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
}

private fun mix(a: Int, b: Int, f: Float): Int {
    fun c(shift: Int) = (((a shr shift) and 0xFF) * (1 - f) + ((b shr shift) and 0xFF) * f).toInt()
    return (0xFF shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
}

/** Shrinks the text until it fits in [max] pixels. */
private fun fit(paint: Paint, text: String, size: Float, max: Float) {
    paint.textSize = size
    val w = paint.measureText(text)
    if (w > max && w > 0) paint.textSize = size * max / w
}

/** The picture to share. The preview and the exported file come from this same function. */
suspend fun renderShare(context: Context, spec: ShareSpec): ShareResult {
    val width = spec.format.width
    val height = spec.format.height
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val s = 1f
    val margin = 64f
    // Instagram draws its own bars over the top and bottom of a story
    val topSafe = if (spec.format == ShareFormat.Story) 170f else 56f
    val bottomSafe = if (spec.format == ShareFormat.Story) 180f else 56f
    val font = try { ResourcesCompat.getFont(context, R.font.google_sans_flex) } catch (e: Exception) { null } ?: Typeface.DEFAULT
    // The app font is variable: the weight is an axis of the one file
    val bold = "'wght' 800"
    val medium = "'wght' 500"

    val perRow = if (spec.stats.size <= 3) max(spec.stats.size, 1) else if (spec.stats.size == 4) 2 else 3
    val rows = if (spec.stats.isEmpty()) 0 else (spec.stats.size + perRow - 1) / perRow
    val rowH = 140f
    val statsH = if (rows == 0) 0f else rows * rowH + 48f
    val headerH = 190f
    val routeArea = RectF(margin + 30, topSafe + headerH + 30, width - margin - 30, height - bottomSafe - statsH - 70f)

    val isMap = (spec.background == ShareBackground.Map || spec.background == ShareBackground.DarkMap) && spec.route.size >= 2
    val lightText = spec.background != ShareBackground.Map || spec.route.size < 2
    var missing = false
    val frame = if (spec.route.size >= 2) frameFor(spec.route, routeArea) else null

    when {
        isMap -> {
            val dark = spec.background == ShareBackground.DarkMap
            missing = drawMap(canvas, frame!!, width, height, if (dark) DarkInk else LightInk, 2.6f)
        }
        spec.background == ShareBackground.Photo && spec.photo != null -> {
            drawPhoto(canvas, spec.photo, width, height)
            canvas.drawColor(0x40000000)
        }
        spec.background == ShareBackground.Sticker -> Unit
        else -> {
            val p = Paint()
            p.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), mix(spec.accent, 0xFF000000.toInt(), 0.35f), mix(spec.accent, 0xFF000000.toInt(), 0.82f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        }
    }

    withContext(Dispatchers.Default) {
        // Fades behind the texts
        if (spec.background != ShareBackground.Sticker) {
            val tint = if (lightText) 0 else 0xFFFFFF
            val p = Paint()
            val solid = (0xE6 shl 24) or tint
            p.shader = LinearGradient(0f, 0f, 0f, topSafe + headerH + 60, solid, tint, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), topSafe + headerH + 60, p)
            val from = height - bottomSafe - statsH - 140f
            p.shader = LinearGradient(0f, from, 0f, height.toFloat(), intArrayOf(tint, solid, solid), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, from, width.toFloat(), height.toFloat(), p)
        }

        if (frame != null) {
            val accent = if (spec.background == ShareBackground.Color) 0xFFFFFFFF.toInt() else spec.accent
            val casing = if (spec.background == ShareBackground.Color) 0x40000000 else 0xFFFFFFFF.toInt()
            drawRoute(canvas, frame, spec.route, accent, casing, s)
        }

        val ink = if (lightText) 0xFFFFFFFF.toInt() else 0xFF16181D.toInt()
        val soft = if (lightText) 0xCCFFFFFF.toInt() else 0xFF4B5058.toInt()
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        text.typeface = font
        if (spec.background == ShareBackground.Sticker || spec.background == ShareBackground.Photo) {
            text.setShadowLayer(12f, 0f, 2f, 0xB3000000.toInt())
        }
        val textW = width - 2 * margin
        text.fontVariationSettings = bold
        text.color = ink
        if (spec.title.isNotEmpty()) {
            fit(text, spec.title, 76f, textW)
            canvas.drawText(spec.title, margin, topSafe + 80f, text)
        }
        text.fontVariationSettings = medium
        text.color = soft
        if (spec.subtitle.isNotEmpty()) {
            fit(text, spec.subtitle, 38f, textW)
            canvas.drawText(spec.subtitle, margin, topSafe + 140f, text)
        }

        if (frame == null && spec.background != ShareBackground.Photo && spec.stats.isNotEmpty()) {
            // Nothing else to show: the values are the picture, spread and centred in the free space
            val columns = if (spec.stats.size <= 3) 1 else 2
            val lines = (spec.stats.size + columns - 1) / columns
            val areaTop = topSafe + headerH
            val areaH = height - bottomSafe - 50f - areaTop
            val cellH = min(areaH / lines, 300f)
            val cellW = textW / columns
            val first = areaTop + (areaH - cellH * lines) / 2f
            val valueSize = min(if (columns == 1) 150f else 96f, cellH * 0.55f)
            text.textAlign = Paint.Align.CENTER
            spec.stats.forEachIndexed { i, stat ->
                // A last value alone on its line sits in the middle
                val alone = i == spec.stats.lastIndex && i % columns == 0
                val x = if (alone) width / 2f else margin + (i % columns) * cellW + cellW / 2
                val y = first + (i / columns) * cellH + cellH / 2
                text.fontVariationSettings = bold
                text.color = ink
                fit(text, stat.value, valueSize, if (alone) textW else cellW - 30)
                canvas.drawText(stat.value, x, y + valueSize * 0.2f, text)
                text.fontVariationSettings = medium
                text.color = soft
                fit(text, stat.label, 38f, if (alone) textW else cellW - 30)
                canvas.drawText(stat.label, x, y + valueSize * 0.2f + 54f, text)
            }
            text.textAlign = Paint.Align.LEFT
        } else {
            val top = height - bottomSafe - statsH
            val colW = textW / perRow
            spec.stats.forEachIndexed { i, stat ->
                val x = margin + (i % perRow) * colW
                val y = top + (i / perRow) * rowH
                text.fontVariationSettings = medium
                text.color = soft
                fit(text, stat.label, 32f, colW - 20)
                canvas.drawText(stat.label, x, y + 34f, text)
                text.fontVariationSettings = bold
                text.color = ink
                fit(text, stat.value, 68f, colW - 20)
                canvas.drawText(stat.value, x, y + 108f, text)
            }
        }

        text.fontVariationSettings = bold
        text.color = soft
        text.textSize = 32f
        canvas.drawText("HealthStats", margin, height - bottomSafe + 8f, text)
        if (isMap) {
            text.fontVariationSettings = medium
            text.textSize = 22f
            text.textAlign = Paint.Align.RIGHT
            canvas.drawText(MapTiles.ATTRIBUTION, width - margin, height - bottomSafe + 6f, text)
        }
    }
    return ShareResult(bitmap, missing)
}
