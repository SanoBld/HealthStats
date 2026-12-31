package com.healthstats.app.util

import com.healthstats.app.data.model.RoutePoint
import java.time.Instant
import java.util.Locale

private fun xml(s: String) = buildString {
    for (c in s) when (c) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        else -> if (c >= ' ' || c == '\n' || c == '\t') append(c)
    }
}

/** A GPX 1.1 track, readable by Strava, Komoot, Garmin... */
fun gpxOf(name: String, points: List<RoutePoint>): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"HealthStats\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
    append("<trk><name>").append(xml(name)).append("</name><trkseg>\n")
    for (p in points) {
        append(String.format(Locale.ROOT, "<trkpt lat=\"%.7f\" lon=\"%.7f\">", p.lat, p.lng))
        if (p.alt.isFinite()) append(String.format(Locale.ROOT, "<ele>%.1f</ele>", p.alt))
        if (p.time > 0) append("<time>").append(Instant.ofEpochMilli(p.time)).append("</time>")
        append("</trkpt>\n")
    }
    append("</trkseg></trk>\n</gpx>\n")
}

/**
 * The route without its first and last [meters]: hides where the person lives.
 * Too short a route gives nothing rather than revealing its ends.
 */
fun trimEnds(points: List<RoutePoint>, meters: Double): List<RoutePoint> {
    if (meters <= 0 || points.size < 2) return points
    val along = DoubleArray(points.size)
    for (i in 1 until points.size) along[i] = along[i - 1] + distanceBetween(points[i - 1], points[i])
    val total = along.last()
    if (total <= 2 * meters) return emptyList()
    return points.filterIndexed { i, _ -> along[i] >= meters && along[i] <= total - meters }
}

/** Great-circle distance in meters. */
fun distanceBetween(a: RoutePoint, b: RoutePoint): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = Math.sin(dLat / 2).let { it * it } +
        Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) * Math.sin(dLng / 2).let { it * it }
    return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(h)))
}
