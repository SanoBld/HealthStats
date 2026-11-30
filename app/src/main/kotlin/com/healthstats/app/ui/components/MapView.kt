package com.healthstats.app.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.view.View
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.healthstats.app.data.model.RoutePoint
import com.healthstats.app.util.thin
import kotlin.math.abs
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay

/** Everything that belongs to ONE MapView instance (kept in the view's tag). */
private class MapHolder(val observer: LifecycleEventObserver) {
    var geoRef: Any? = null
    var color: Int = 0
    var line: Polyline? = null
    var dot: Marker? = null
}

/**
 * OpenStreetMap with the route as a line and an optional round marker (linked to the chart cursor).
 * A NEW MapView is built every time the view is created. A lazy list throws views away when they scroll
 * off the screen, and osmdroid shuts its tile threads down when a MapView is detached,
 * so the same instance must never be attached a second time (that was the crash).
 */
@Composable
fun RouteMap(
    points: List<RoutePoint>,
    marker: RoutePoint?,
    lineColor: Int,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val owner = LocalLifecycleOwner.current

    // Only valid GPS points (osmdroid crashes on NaN or out of range values)
    val geo = remember(points) {
        thin(points, 1500)
            .filter { it.lat.isFinite() && it.lng.isFinite() && abs(it.lat) <= 85.0 && abs(it.lng) <= 180.0 }
            .map { GeoPoint(it.lat, it.lng) }
    }

    AndroidView<View>(
        factory = { ctx ->
            // A map that cannot start must never take the whole app down: show an empty view instead
            try { buildMap(ctx, owner) } catch (e: Throwable) { View(ctx) }
        },
        modifier = modifier,
        onRelease = { v ->
            // The view detaches itself from the window (osmdroid stops its threads there): only forget the observer
            (v.tag as? MapHolder)?.let { owner.lifecycle.removeObserver(it.observer) }
        },
        update = { v ->
            val m = v as? MapView ?: return@AndroidView
            val h = m.tag as? MapHolder ?: return@AndroidView
            try {
                updateMap(m, h, geo, lineColor, dark, marker)
            } catch (e: Throwable) {
                // never crash because of the map
            }
        },
    )
}

/** A MapView that swallows drawing / touch errors of osmdroid (a broken tile must not close the app). */
private class SafeMapView(ctx: Context) : MapView(ctx) {
    override fun dispatchDraw(canvas: Canvas) {
        try { super.dispatchDraw(canvas) } catch (e: Throwable) { /* ignore */ }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean =
        try { super.dispatchTouchEvent(ev) } catch (e: Throwable) { false }
}

private fun buildMap(ctx: Context, owner: LifecycleOwner): MapView =
    SafeMapView(ctx).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        isTilesScaledToDpi = true
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        // Let the map move inside a scrolling screen
        setOnTouchListener { v, ev ->
            if (ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE) {
                v.parent?.requestDisallowInterceptTouchEvent(true)
            }
            false
        }
        val map = this
        val obs = LifecycleEventObserver { _, e ->
            try {
                when (e) {
                    Lifecycle.Event.ON_RESUME -> map.onResume()
                    Lifecycle.Event.ON_PAUSE -> map.onPause()
                    else -> {}
                }
            } catch (t: Throwable) { /* ignore */ }
        }
        owner.lifecycle.addObserver(obs)
        tag = MapHolder(obs)
    }

private fun updateMap(m: MapView, h: MapHolder, geo: List<GeoPoint>, lineColor: Int, dark: Boolean, marker: RoutePoint?) {
    m.overlayManager.tilesOverlay.setColorFilter(if (dark) TilesOverlay.INVERT_COLORS else null)
    if (h.geoRef !== geo || h.color != lineColor || h.line == null) {
        h.geoRef = geo
        h.color = lineColor
        val line = Polyline().apply {
            setPoints(geo)
            outlinePaint.color = lineColor
            outlinePaint.strokeWidth = 10f
            outlinePaint.strokeCap = Paint.Cap.ROUND
        }
        val dot = Marker(m).apply {
            setInfoWindow(null)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(AColor.WHITE)
                setStroke(7, lineColor)
                setSize(40, 40)
            }
        }
        h.line = line
        h.dot = dot
        m.overlays.clear()
        m.overlays.add(line)
        m.overlays.add(dot)
        if (geo.isNotEmpty()) {
            m.post {
                try {
                    val box = BoundingBox.fromGeoPoints(geo)
                    if (geo.size >= 2 && (box.latitudeSpan > 1e-5 || box.longitudeSpan > 1e-5)) {
                        m.zoomToBoundingBox(box, false, 90)
                    } else {
                        m.controller.setZoom(17.0)
                        m.controller.setCenter(geo.first())
                    }
                } catch (e: Throwable) {
                    // a map that is not zoomed is better than a crash
                }
            }
        }
    }
    val dot = h.dot
    if (dot != null) {
        if (marker != null && marker.lat.isFinite() && marker.lng.isFinite()) {
            dot.position = GeoPoint(marker.lat, marker.lng)
            dot.isEnabled = true
        } else {
            dot.isEnabled = false
        }
    }
    m.invalidate()
}
