package com.ysfclc.busybee.drivercommandcentre

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Locale

internal enum class MapEventMarkerKind { ROADWORKS, HAZARD, CLOSURE, WEATHER, OTHER }
internal enum class MapControlIcon { MENU, SEARCH, LAYERS, RECENTER, REPORT }

internal object MapIconPolicy {
    fun eventKind(category: String): MapEventMarkerKind {
        val value = category.trim().lowercase(Locale.ROOT)
        return when {
            value.contains("roadwork") || value.contains("road work") || value.contains("construction") -> MapEventMarkerKind.ROADWORKS
            value.contains("closure") || value.contains("closed") -> MapEventMarkerKind.CLOSURE
            value.contains("flood") || value.contains("waterlogged") || value.contains("weather") ||
                value.contains("snow") || value.contains("ice") -> MapEventMarkerKind.WEATHER
            value.contains("hazard") || value.contains("crash") || value.contains("accident") ||
                value.contains("pothole") || value.contains("surface") || value.contains("obstruction") ||
                value.contains("debris") -> MapEventMarkerKind.HAZARD
            else -> MapEventMarkerKind.OTHER
        }
    }
}

/** One coherent, drawn icon family for map events, routes, controls and workspace navigation. */
internal object MapIconArtwork {
    private val mint = Color.rgb(39, 217, 162)
    private val amber = Color.rgb(255, 183, 77)
    private val red = Color.rgb(255, 103, 96)
    private val blue = Color.rgb(103, 190, 245)
    private val ink = Color.rgb(13, 35, 43)

    private fun bitmap(context: Context, sizeDp: Int, draw: (Canvas) -> Unit): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (sizeDp * density).toInt().coerceAtLeast(1)
        val image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.scale(density, density)
        draw(canvas)
        return image
    }

    private fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, width: Float = 1.8f) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.style = style
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    private fun markerBase(canvas: Canvas, night: Boolean, accent: Int) {
        canvas.drawCircle(29f, 30f, 26f, paint(0x55000000))
        canvas.drawCircle(29f, 28f, 24f, paint(if (night) 0xFF102D36.toInt() else 0xFFF7FBF8.toInt()))
        canvas.drawCircle(29f, 28f, 23f, paint(accent, Paint.Style.STROKE, 1.6f))
    }

    fun roadEvent(context: Context, category: String, night: Boolean): Bitmap {
        val kind = MapIconPolicy.eventKind(category)
        val accent = when (kind) {
            MapEventMarkerKind.ROADWORKS -> amber
            MapEventMarkerKind.CLOSURE -> red
            MapEventMarkerKind.HAZARD -> red
            MapEventMarkerKind.WEATHER -> blue
            MapEventMarkerKind.OTHER -> mint
        }
        return bitmap(context, 58) { canvas ->
            markerBase(canvas, night, accent)
            when (kind) {
                MapEventMarkerKind.ROADWORKS -> {
                    val cone = Path().apply { moveTo(29f, 13f); lineTo(42f, 42f); lineTo(16f, 42f); close() }
                    canvas.drawPath(cone, paint(accent))
                    canvas.drawLine(22f, 31f, 36f, 31f, paint(Color.WHITE, Paint.Style.STROKE, 3f))
                    canvas.drawRoundRect(RectF(14f, 42f, 44f, 46f), 2f, 2f, paint(Color.WHITE))
                }
                MapEventMarkerKind.HAZARD -> {
                    val triangle = Path().apply { moveTo(29f, 12f); lineTo(45f, 42f); lineTo(13f, 42f); close() }
                    canvas.drawPath(triangle, paint(accent))
                    canvas.drawLine(29f, 22f, 29f, 32f, paint(Color.WHITE, Paint.Style.STROKE, 3.2f))
                    canvas.drawCircle(29f, 37f, 1.9f, paint(Color.WHITE))
                }
                MapEventMarkerKind.CLOSURE -> {
                    canvas.drawRoundRect(RectF(13f, 20f, 45f, 38f), 4f, 4f, paint(accent))
                    val stripe = paint(Color.WHITE, Paint.Style.STROKE, 3f)
                    canvas.drawLine(19f, 22f, 14f, 30f, stripe)
                    canvas.drawLine(29f, 22f, 24f, 30f, stripe)
                    canvas.drawLine(39f, 22f, 34f, 30f, stripe)
                    canvas.drawLine(17f, 41f, 41f, 41f, paint(Color.WHITE, Paint.Style.STROKE, 2.5f))
                }
                MapEventMarkerKind.WEATHER -> {
                    val cloud = paint(Color.WHITE)
                    canvas.drawCircle(23f, 29f, 7f, cloud)
                    canvas.drawCircle(32f, 25f, 9f, cloud)
                    canvas.drawCircle(39f, 30f, 6f, cloud)
                    canvas.drawRoundRect(RectF(18f, 29f, 44f, 37f), 4f, 4f, cloud)
                    val rain = paint(blue, Paint.Style.STROKE, 2.4f)
                    canvas.drawLine(23f, 40f, 20f, 45f, rain)
                    canvas.drawLine(33f, 40f, 30f, 45f, rain)
                    canvas.drawLine(42f, 40f, 39f, 45f, rain)
                }
                MapEventMarkerKind.OTHER -> {
                    canvas.drawCircle(29f, 28f, 10f, paint(accent, Paint.Style.STROKE, 3f))
                    canvas.drawCircle(29f, 28f, 3f, paint(Color.WHITE))
                }
            }
        }
    }

    /** Compact pictograms keep POI identity on the map without opaque text-label rectangles. */
    fun place(context: Context, kind: MapPlaceKind, night: Boolean): Bitmap {
        val accent = when (kind) {
            MapPlaceKind.FUEL -> Color.rgb(232, 164, 59)
            MapPlaceKind.PARKING -> Color.rgb(87, 149, 209)
            MapPlaceKind.CHARGING -> Color.rgb(56, 167, 123)
            MapPlaceKind.FOOD -> Color.rgb(226, 139, 88)
            MapPlaceKind.HEALTH -> Color.rgb(179, 109, 199)
            MapPlaceKind.TOILETS -> Color.rgb(101, 169, 198)
            MapPlaceKind.BUILDING -> Color.rgb(90, 180, 160)
            MapPlaceKind.ENTRANCE -> amber
        }
        val foreground = if (night) Color.WHITE else ink
        return bitmap(context, 46) { canvas ->
            canvas.save()
            canvas.scale(46f / 58f, 46f / 58f)
            markerBase(canvas, night, accent)
            when (kind) {
                MapPlaceKind.FUEL -> {
                    val outline = paint(foreground, Paint.Style.STROKE, 2.4f)
                    canvas.drawRoundRect(RectF(19f, 17f, 34f, 41f), 2f, 2f, outline)
                    canvas.drawRect(RectF(22f, 20f, 31f, 27f), paint(accent))
                    canvas.drawLine(22f, 33f, 31f, 33f, outline)
                    canvas.drawLine(34f, 22f, 40f, 27f, outline)
                    canvas.drawLine(40f, 27f, 40f, 38f, outline)
                    canvas.drawLine(37f, 38f, 42f, 38f, outline)
                    canvas.drawLine(22f, 42f, 32f, 42f, outline)
                }
                MapPlaceKind.PARKING -> {
                    val glyph = paint(foreground).apply {
                        textSize = 29f
                        typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                    }
                    canvas.drawText("P", 20f, 39f, glyph)
                }
                MapPlaceKind.CHARGING -> {
                    val bolt = Path().apply {
                        moveTo(32f, 13f); lineTo(20f, 31f); lineTo(28f, 31f)
                        lineTo(24f, 44f); lineTo(39f, 25f); lineTo(31f, 25f); close()
                    }
                    canvas.drawPath(bolt, paint(foreground))
                }
                MapPlaceKind.FOOD -> {
                    val utensil = paint(foreground, Paint.Style.STROKE, 2.4f)
                    canvas.drawLine(20f, 16f, 20f, 27f, utensil)
                    canvas.drawLine(16f, 16f, 16f, 23f, utensil)
                    canvas.drawLine(24f, 16f, 24f, 23f, utensil)
                    canvas.drawLine(16f, 23f, 24f, 23f, utensil)
                    canvas.drawLine(20f, 27f, 20f, 43f, utensil)
                    canvas.drawOval(RectF(32f, 15f, 41f, 29f), utensil)
                    canvas.drawLine(36.5f, 29f, 36.5f, 43f, utensil)
                }
                MapPlaceKind.HEALTH -> {
                    canvas.drawRoundRect(RectF(25f, 15f, 33f, 43f), 1.5f, 1.5f, paint(foreground))
                    canvas.drawRoundRect(RectF(15f, 25f, 43f, 33f), 1.5f, 1.5f, paint(foreground))
                }
                MapPlaceKind.TOILETS -> {
                    val glyph = paint(foreground).apply {
                        textSize = 18f
                        typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
                    }
                    canvas.drawText("WC", 15f, 35f, glyph)
                }
                MapPlaceKind.BUILDING, MapPlaceKind.ENTRANCE -> {
                    canvas.drawRoundRect(RectF(18f, 18f, 40f, 40f), 2f, 2f, paint(foreground, Paint.Style.STROKE, 2.4f))
                    canvas.drawLine(24f, 24f, 24f, 30f, paint(foreground, Paint.Style.STROKE, 2f))
                    canvas.drawLine(34f, 24f, 34f, 30f, paint(foreground, Paint.Style.STROKE, 2f))
                }
            }
            canvas.restore()
        }
    }

    fun driverReport(context: Context, category: String, night: Boolean): Bitmap {
        val kind=MapIconPolicy.eventKind(category)
        val accent=when(kind) {
            MapEventMarkerKind.ROADWORKS -> amber
            MapEventMarkerKind.CLOSURE, MapEventMarkerKind.HAZARD -> red
            MapEventMarkerKind.WEATHER -> blue
            MapEventMarkerKind.OTHER -> mint
        }
        return bitmap(context,58) { canvas ->
            markerBase(canvas,night,accent)
            val bubble=Path().apply {
                moveTo(17f,16f);lineTo(41f,16f);quadTo(45f,16f,45f,20f)
                lineTo(45f,34f);quadTo(45f,38f,41f,38f);lineTo(30f,38f)
                lineTo(21f,45f);lineTo(22f,38f);lineTo(17f,38f)
                quadTo(13f,38f,13f,34f);lineTo(13f,20f);quadTo(13f,16f,17f,16f);close()
            }
            canvas.drawPath(bubble,paint(accent))
            val foreground=Color.WHITE
            when(kind) {
                MapEventMarkerKind.ROADWORKS -> {
                    val cone=Path().apply { moveTo(29f,20f);lineTo(37f,34f);lineTo(21f,34f);close() }
                    canvas.drawPath(cone,paint(foreground))
                    canvas.drawLine(25f,29f,33f,29f,paint(accent,Paint.Style.STROKE,2.2f))
                }
                MapEventMarkerKind.CLOSURE -> {
                    val p=paint(foreground,Paint.Style.STROKE,3.2f)
                    canvas.drawLine(23f,22f,35f,34f,p)
                    canvas.drawLine(35f,22f,23f,34f,p)
                }
                MapEventMarkerKind.HAZARD -> {
                    val triangle=Path().apply { moveTo(29f,20f);lineTo(38f,35f);lineTo(20f,35f);close() }
                    canvas.drawPath(triangle,paint(foreground))
                    canvas.drawLine(29f,25f,29f,30f,paint(accent,Paint.Style.STROKE,2.2f))
                    canvas.drawCircle(29f,33f,1.1f,paint(accent))
                }
                MapEventMarkerKind.WEATHER -> {
                    canvas.drawCircle(24f,27f,5f,paint(foreground))
                    canvas.drawCircle(32f,25f,7f,paint(foreground))
                    canvas.drawCircle(37f,29f,4f,paint(foreground))
                    canvas.drawLine(23f,35f,21f,38f,paint(accent,Paint.Style.STROKE,2f))
                    canvas.drawLine(31f,35f,29f,38f,paint(accent,Paint.Style.STROKE,2f))
                }
                MapEventMarkerKind.OTHER -> {
                    listOf(22f,29f,36f).forEach { canvas.drawCircle(it,27f,2.1f,paint(foreground)) }
                }
            }
        }
    }

    fun routeEndpoint(context: Context, destination: Boolean, night: Boolean): Bitmap = bitmap(context, 58) { canvas ->
        val accent = if (destination) amber else mint
        markerBase(canvas, night, accent)
        if (!destination) {
            canvas.drawCircle(29f, 28f, 11f, paint(accent, Paint.Style.STROKE, 3f))
            canvas.drawCircle(29f, 28f, 5f, paint(Color.WHITE))
        } else {
            canvas.drawLine(23f, 14f, 23f, 44f, paint(Color.WHITE, Paint.Style.STROKE, 2.8f))
            val flag = Path().apply { moveTo(25f, 16f); lineTo(43f, 20f); lineTo(25f, 27f); close() }
            canvas.drawPath(flag, paint(accent))
            canvas.drawCircle(23f, 45f, 2.5f, paint(Color.WHITE))
        }
    }

    fun control(context: Context, kind: MapControlIcon): Bitmap = bitmap(context, 24) { canvas ->
        val p = paint(Color.WHITE, Paint.Style.STROKE, 2.1f)
        when (kind) {
            MapControlIcon.MENU -> {
                canvas.drawLine(4f, 6f, 20f, 6f, p)
                canvas.drawLine(4f, 12f, 20f, 12f, p)
                canvas.drawLine(4f, 18f, 20f, 18f, p)
            }
            MapControlIcon.SEARCH -> {
                canvas.drawCircle(10f, 10f, 6f, p)
                canvas.drawLine(14.5f, 14.5f, 21f, 21f, p)
            }
            MapControlIcon.LAYERS -> {
                val upper = Path().apply { moveTo(12f, 3f); lineTo(21f, 8f); lineTo(12f, 13f); lineTo(3f, 8f); close() }
                canvas.drawPath(upper, p)
                canvas.drawLine(4f, 12f, 12f, 16.5f, p)
                canvas.drawLine(20f, 12f, 12f, 16.5f, p)
                canvas.drawLine(4f, 16f, 12f, 20.5f, p)
                canvas.drawLine(20f, 16f, 12f, 20.5f, p)
            }
            MapControlIcon.RECENTER -> {
                canvas.drawCircle(12f, 12f, 7.5f, p)
                canvas.drawCircle(12f, 12f, 2f, paint(mint))
                canvas.drawLine(12f, 1.5f, 12f, 4f, p)
                canvas.drawLine(12f, 20f, 12f, 22.5f, p)
                canvas.drawLine(1.5f, 12f, 4f, 12f, p)
                canvas.drawLine(20f, 12f, 22.5f, 12f, p)
            }
            MapControlIcon.REPORT -> {
                val pin = Path().apply { moveTo(12f, 22f); cubicTo(10f, 18f, 4f, 13f, 4f, 9f); cubicTo(4f, 3f, 20f, 3f, 20f, 9f); cubicTo(20f, 13f, 14f, 18f, 12f, 22f); close() }
                canvas.drawPath(pin, p)
                canvas.drawLine(12f, 6.5f, 12f, 11f, p)
                canvas.drawCircle(12f, 14.5f, 0.9f, paint(Color.WHITE))
            }
        }
    }

    fun tab(context: Context, tab: String): Bitmap = bitmap(context, 22) { canvas ->
        val p = paint(Color.WHITE, Paint.Style.STROKE, 1.9f)
        when (tab.uppercase(Locale.ROOT)) {
            "MAP" -> {
                val map = Path().apply { moveTo(3f, 5f); lineTo(8.5f, 3f); lineTo(14f, 5f); lineTo(19f, 3f); lineTo(19f, 17f); lineTo(14f, 19f); lineTo(8.5f, 17f); lineTo(3f, 19f); close() }
                canvas.drawPath(map, p); canvas.drawLine(8.5f, 3f, 8.5f, 17f, p); canvas.drawLine(14f, 5f, 14f, 19f, p)
            }
            "OFFERS" -> {
                val ticket = Path().apply { moveTo(4f, 5f); lineTo(18f, 5f); lineTo(18f, 9f); quadTo(14f, 11f, 18f, 13f); lineTo(18f, 17f); lineTo(4f, 17f); lineTo(4f, 13f); quadTo(8f, 11f, 4f, 9f); close() }
                canvas.drawPath(ticket, p); canvas.drawLine(10f, 7f, 10f, 15f, p)
            }
            "EARNINGS" -> {
                canvas.drawLine(4f, 18f, 4f, 4f, p); canvas.drawLine(4f, 18f, 20f, 18f, p)
                canvas.drawRoundRect(RectF(7f, 11f, 10f, 18f), 1f, 1f, paint(Color.WHITE))
                canvas.drawRoundRect(RectF(12f, 7f, 15f, 18f), 1f, 1f, paint(Color.WHITE))
                canvas.drawRoundRect(RectF(17f, 9f, 20f, 18f), 1f, 1f, paint(Color.WHITE))
            }
            "DRIVER HUB" -> {
                canvas.drawRoundRect(RectF(3f, 8f, 19f, 16f), 3f, 3f, p)
                canvas.drawRoundRect(RectF(6f, 5f, 16f, 10f), 2f, 2f, p)
                canvas.drawCircle(7f, 17f, 1.7f, paint(Color.WHITE)); canvas.drawCircle(15f, 17f, 1.7f, paint(Color.WHITE))
            }
            else -> {
                canvas.drawLine(6f, 6f, 16f, 16f, p); canvas.drawLine(16f, 6f, 6f, 16f, p)
                canvas.drawCircle(5f, 5f, 2.8f, p); canvas.drawCircle(17f, 5f, 2.8f, p); canvas.drawCircle(5f, 17f, 2.8f, p); canvas.drawCircle(17f, 17f, 2.8f, p)
            }
        }
    }
}
