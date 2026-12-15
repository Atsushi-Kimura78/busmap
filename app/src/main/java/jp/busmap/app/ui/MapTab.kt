package jp.busmap.app.ui


import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import jp.busmap.app.data.BusStopPole
import jp.busmap.app.data.BusVehicle
import jp.busmap.app.data.Operator
import jp.busmap.app.data.visibleStops
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val SOURCE_ID = "buses"
private const val LAYER_ID = "buses-layer"
private const val PROP_ID = "id"
private const val PROP_OPERATOR = "operator"
private const val PROP_FACING = "facing"
private const val PROP_KIND = "kind"

private const val IMG_BUS_TOEI_R = "bus-toei-r"
private const val IMG_BUS_TOEI_L = "bus-toei-l"
private const val IMG_BUS_TOKYU_R = "bus-tokyu-r"
private const val IMG_STOP_TOEI = "stop-toei"
private const val IMG_STOP_TOKYU = "stop-tokyu"
private const val IMG_BUS_TOKYU_L = "bus-tokyu-l"
private const val IMG_ME_PERSON = "my-location-person"
private const val IMG_ROUTE_START = "route-start"
private const val IMG_ROUTE_END = "route-end"
private const val IMG_ROUTE_ARROW = "route-arrow"

private const val ROUTE_LINE_SOURCE_ID = "route-line"
private const val ROUTE_PINS_SOURCE_ID = "route-pins"
private const val ROUTE_CASING_LAYER_ID = "route-line-casing"
private const val ROUTE_LINE_LAYER_ID = "route-line-layer"
private const val ROUTE_PINS_LAYER_ID = "route-pins-layer"
private const val ROUTE_ARROWS_LAYER_ID = "route-arrows-layer"
private const val PROP_SEGMENT = "segment"
private const val SEGMENT_PAST = "past"
private const val SEGMENT_UPCOMING = "upcoming"
private const val ROUTE_PIN_ICON_SIZE = 0.62f

private const val ME_DOT_SOURCE_ID = "my-location-dot"
private const val ME_ACC_SOURCE_ID = "my-location-accuracy"
private const val ME_ACC_FILL_LAYER_ID = "my-location-accuracy-fill"
private const val ME_ACC_LINE_LAYER_ID = "my-location-accuracy-line"
private const val ME_DOT_LAYER_ID = "my-location-dot-layer"
private const val ME_COLOR = "#1a73e8"

private const val FAV_SOURCE_ID = "favorite-stops"
private const val FAV_LAYER_ID = "favorite-stops-layer"
private const val FAV_IMAGE_PREFIX = "fav:"
private const val PROP_POLE_ID = "poleId"
private const val PROP_ICON = "icon"

private const val STOPS_SOURCE_ID = "bus-stops"
private const val STOPS_LAYER_ID = "bus-stops-layer"
private const val STOP_HL_SOURCE_ID = "selected-stop-highlight"
private const val STOP_HL_LAYER_ID = "selected-stop-highlight-layer"

// Badge bitmaps are 144px with a ~130px badge circle (about 3x final size).
// Rendered dp ~= bitmapPx * iconSize / density => 130 * 0.42 / 2.75 ~= 20dp on a Pixel 9a.
private const val BADGE_ICON_SIZE = 0.42f

// バスは横長・色ベタ、バス停は前の丸バッジ型に戻す。
// Pixel 9a (density 2.75) でバス約35x25dp、バス停バッジ約24dp。
private const val BUS_ICON_SIZE = 0.58f
private const val STOP_ICON_SIZE = 0.51f
private const val BADGE_CANVAS = 144
private const val BADGE_CX = 72f
private const val BADGE_CY = 70f
private const val BADGE_R = 65f
private const val BADGE_RING = 12f

// ズームバー用: 表示するズーム範囲
private const val ZOOM_BAR_MIN = 9.0
private const val ZOOM_BAR_MAX = 17.0
private const val ZOOM_BAR_SEGMENTS = 5

private fun busKey(bus: BusVehicle): String = bus.operator.name + "|" + bus.id

// Draws white circular badge with colored ring and subtle shadow.
private fun drawBadge(c: Canvas, ringColor: Int) {
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x44000000
    }
    c.drawCircle(BADGE_CX, BADGE_CY + 4f, BADGE_R, shadow)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    c.drawCircle(BADGE_CX, BADGE_CY, BADGE_R, fill)
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ringColor
        strokeWidth = BADGE_RING
    }
    c.drawCircle(BADGE_CX, BADGE_CY, BADGE_R - BADGE_RING / 2f, ring)
}

// Side-view bus facing RIGHT, drawn in an 84x56 coordinate space.
private fun drawBusIcon(c: Canvas, bandColor: Int) {
    val body = RectF(4f, 4f, 80f, 45f)
    val radius = 9f
    val wheelY = 45f
    val wheelR = 8f
    val wheelXs = floatArrayOf(22f, 62f)

    val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    val whiteStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 5f
        strokeJoin = Paint.Join.ROUND
    }

    c.drawRoundRect(body, radius, radius, whiteStroke)
    for (x in wheelXs) c.drawCircle(x, wheelY, wheelR + 2.5f, white)

    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = bandColor
    }
    c.drawRoundRect(body, radius, radius, fill)

    val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFE8F6FF.toInt()
    }
    var wx = 9f
    for (i in 0 until 4) {
        c.drawRoundRect(RectF(wx, 12f, wx + 11f, 25f), 2.5f, 2.5f, glass)
        wx += 14f
    }
    c.drawRoundRect(RectF(65f, 12f, 76f, 28f), 4f, 4f, glass)

    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 2.5f
    }
    c.drawRoundRect(body, radius, radius, edge)

    val tire = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF263238.toInt()
    }
    val hub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    for (x in wheelXs) {
        c.drawCircle(x, wheelY, wheelR, tire)
        c.drawCircle(x, wheelY, 3.5f, hub)
    }
}

private fun createBusBitmap(bandColor: Int): Bitmap {
    // 案A: 丸バッジをやめ、事業者色ベタの横長車両そのものをマーカーにする。
    val bmp = Bitmap.createBitmap(168, 120, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.save()
    c.translate(0f, 4f)
    c.scale(2f, 2f)
    drawBusIcon(c, bandColor)
    c.restore()
    return bmp
}

// Bus-stop sign: round BUS sign on top, timetable board below, in a white badge.
private fun createBusStopBitmap(bandColor: Int): Bitmap {
    val bmp = Bitmap.createBitmap(BADGE_CANVAS, BADGE_CANVAS, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    drawBadge(c, bandColor)
    val signColor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = bandColor
    }
    val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    val gray = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF757575.toInt()
    }
    // round sign with white band (kept clear of the badge top)
    c.save()
    val clip = Path().apply { addCircle(BADGE_CX, 50f, 20f, Path.Direction.CW) }
    c.clipPath(clip)
    c.drawCircle(BADGE_CX, 50f, 20f, signColor)
    c.drawRect(RectF(BADGE_CX - 20f, 42f, BADGE_CX + 20f, 58f), white)
    c.restore()
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF37474F.toInt()
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val fm = text.fontMetrics
    c.drawText("BUS", BADGE_CX, 50f - (fm.ascent + fm.descent) / 2f, text)
    c.drawRect(RectF(BADGE_CX - 2.5f, 69f, BADGE_CX + 2.5f, 75f), gray)
    // timetable board
    c.drawRoundRect(RectF(BADGE_CX - 17f, 75f, BADGE_CX + 17f, 109f), 3f, 3f, gray)
    c.drawRect(RectF(BADGE_CX - 13f, 79f, BADGE_CX + 13f, 105f), white)
    for (i in 0 until 3) {
        val y = 84f + i * 6f
        c.drawRoundRect(RectF(BADGE_CX - 9f, y, BADGE_CX + 9f, y + 3f), 1.5f, 1.5f, gray)
    }
    return bmp
}

private fun flipHorizontally(src: Bitmap): Bitmap {
    val m = Matrix().apply { postScale(-1f, 1f) }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
}

// Circular pin with white ring and a white bold label (始 / 終).
private fun createRoutePinBitmap(fillColor: Int, label: String): Bitmap {
    val bmp = Bitmap.createBitmap(BADGE_CANVAS, BADGE_CANVAS, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = BADGE_CANVAS / 2f
    val cy = BADGE_CANVAS / 2f
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    c.drawCircle(cx, cy, 66f, ringPaint)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    c.drawCircle(cx, cy, 54f, fill)
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 68f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val fm = text.fontMetrics
    val baseline = cy - (fm.ascent + fm.descent) / 2f
    c.drawText(label, cx, baseline, text)
    return bmp
}

// White chevron placed along the upcoming route line; MapLibre rotates it
// to the line direction, so it is drawn pointing right.
private fun createRouteArrowBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 11f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val path = Path().apply {
        moveTo(16f, 10f)
        lineTo(40f, 28f)
        lineTo(16f, 46f)
    }
    c.drawPath(path, paint)
    return bmp
}

// Full-body pictogram drawn in a 48x72 coordinate space.
private fun drawPersonIcon(c: Canvas) {
    val headCx = 24f
    val headCy = 12f
    val headR = 9f
    val torso = RectF(15f, 24f, 33f, 48f)
    val torsoR = 7f

    val blue = 0xFF1A73E8.toInt()

    val blueLimb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = blue
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = blue
    }

    c.drawLine(18f, 29f, 7f, 45f, blueLimb)
    c.drawLine(30f, 29f, 41f, 45f, blueLimb)
    c.drawLine(20f, 46f, 18f, 65f, blueLimb)
    c.drawLine(28f, 46f, 30f, 65f, blueLimb)
    c.drawRoundRect(torso, torsoR, torsoR, fill)
    c.drawCircle(headCx, headCy, headR, fill)
}

private fun createPersonBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(BADGE_CANVAS, BADGE_CANVAS, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    drawBadge(c, 0xFF1A73E8.toInt())
    val s = 1.05f
    c.save()
    c.translate(BADGE_CX - 24f * s, BADGE_CY - 36f * s)
    c.scale(s, s)
    drawPersonIcon(c)
    c.restore()
    return bmp
}

// White pill label with a yellow star and the stop name. Drawn at device density so iconSize=1 is true dp.
private fun createFavoriteStopBitmap(title: String, density: Float): Bitmap {
    val d = density
    val h = 28f * d
    val margin = 5f * d
    val padH = 10f * d
    val starSize = 16f * d
    val gap = 4f * d
    val maxPillW = 160f * d
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF333333.toInt()
        textSize = 13f * d
        typeface = Typeface.DEFAULT_BOLD
    }
    val maxTextW = maxPillW - padH * 2f - starSize - gap
    var label = title
    if (textPaint.measureText(label) > maxTextW) {
        var n = label.length
        while (n > 0 && textPaint.measureText(label.substring(0, n) + "…") > maxTextW) n--
        label = label.substring(0, n) + "…"
    }
    val textW = textPaint.measureText(label)
    val pillW = padH * 2f + starSize + gap + textW
    val bmp = Bitmap.createBitmap(
        (pillW + margin * 2f).toInt() + 1,
        (h + margin * 2f).toInt() + 1,
        Bitmap.Config.ARGB_8888
    )
    val c = Canvas(bmp)
    val pill = RectF(margin, margin, margin + pillW, margin + h)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
        setShadowLayer(3f * d, 0f, 1f * d, 0x55000000)
    }
    c.drawRoundRect(pill, h / 2f, h / 2f, fill)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFF9A825.toInt()
        strokeWidth = 1f * d
    }
    c.drawRoundRect(pill, h / 2f, h / 2f, stroke)

    val cx = margin + padH + starSize / 2f
    val cy = margin + h / 2f
    val outer = starSize / 2f
    val inner = outer * 0.42f
    val star = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outer else inner
        val ang = -Math.PI / 2.0 + i * Math.PI / 5.0
        val x = cx + (r * cos(ang)).toFloat()
        val y = cy + (r * sin(ang)).toFloat()
        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close()
    val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFF9A825.toInt()
    }
    c.drawPath(star, starPaint)

    val fm = textPaint.fontMetrics
    val baseline = cy - (fm.ascent + fm.descent) / 2f
    c.drawText(label, margin + padH + starSize + gap, baseline, textPaint)
    return bmp
}

private fun computeBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val dLon = Math.toRadians(lon2 - lon1)
    val y = sin(dLon) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
    val deg = Math.toDegrees(atan2(y, x))
    return (deg + 360.0) % 360.0
}

@Composable
fun MapTab(
    state: BusUiState,
    onBusSelected: (BusVehicle?) -> Unit,
    onSelectStop: (String?) -> Unit,
    onStopRouteSelected: (String) -> Unit,
    onRouteSelected: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onMapFocusConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    topContent: @Composable ColumnScope.() -> Unit = {}
) {
    val context = LocalContext.current
    val currentOnSelectStop by rememberUpdatedState(onSelectStop)
    val currentOnStopRouteSelected by rememberUpdatedState(onStopRouteSelected)
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var permissionGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var myLocation by remember { mutableStateOf<Location?>(null) }
    // 現在のカメラ状態（コンパス／ズームバー用）
    var cameraBearing by remember { mutableStateOf(0.0) }
    var cameraZoom by remember { mutableStateOf(11.0) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    permissionGranted = hasLocationPermission(context)
                }
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        val lifecycle = lifecycleOwner.lifecycle
        lifecycle.addObserver(observer)

        mapView.getMapAsync { m ->
            map = m
            // 組み込みコンパスは独自コンパスに置き換えるため無効化
            m.uiSettings.isCompassEnabled = false
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(35.69, 139.73))
                .zoom(11.0)
                .build()
            // カメラ移動に追従して bearing / zoom を State に反映
            m.addOnCameraMoveListener {
                val pos = m.cameraPosition
                cameraBearing = pos.bearing
                cameraZoom = pos.zoom
            }
            m.setStyle(STYLE_URL) { style ->
                // Route highlight (below the bus layer)
                style.addSource(
                    GeoJsonSource(ROUTE_LINE_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                style.addSource(
                    GeoJsonSource(ROUTE_PINS_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                style.addImage(IMG_ROUTE_START, createRoutePinBitmap(0xFF2E9E4F.toInt(), "始"))
                style.addImage(IMG_ROUTE_END, createRoutePinBitmap(0xFFD32F2F.toInt(), "終"))
                style.addImage(IMG_ROUTE_ARROW, createRouteArrowBitmap())
                val segmentOpacityExpr = Expression.match(
                    Expression.get(PROP_SEGMENT),
                    Expression.literal(1f),
                    Expression.stop(SEGMENT_PAST, Expression.literal(0.28f)),
                    Expression.stop(SEGMENT_UPCOMING, Expression.literal(1f))
                )
                val segmentWidthExpr = Expression.match(
                    Expression.get(PROP_SEGMENT),
                    Expression.literal(7f),
                    Expression.stop(SEGMENT_PAST, Expression.literal(5f)),
                    Expression.stop(SEGMENT_UPCOMING, Expression.literal(7f))
                )
                val casingWidthExpr = Expression.match(
                    Expression.get(PROP_SEGMENT),
                    Expression.literal(11f),
                    Expression.stop(SEGMENT_PAST, Expression.literal(8f)),
                    Expression.stop(SEGMENT_UPCOMING, Expression.literal(11f))
                )
                style.addLayer(
                    LineLayer(ROUTE_CASING_LAYER_ID, ROUTE_LINE_SOURCE_ID).withProperties(
                        PropertyFactory.lineColor(0xFFFFFFFF.toInt()),
                        PropertyFactory.lineWidth(casingWidthExpr),
                        PropertyFactory.lineOpacity(segmentOpacityExpr),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                    )
                )
                val routeColorExpr = Expression.match(
                    Expression.get(PROP_OPERATOR),
                    Expression.color(0xFF00A040.toInt()),
                    Expression.stop(Operator.TOEI.name, Expression.color(0xFF00A040.toInt())),
                    Expression.stop(Operator.TOKYU.name, Expression.color(0xFFD32F2F.toInt()))
                )
                style.addLayer(
                    LineLayer(ROUTE_LINE_LAYER_ID, ROUTE_LINE_SOURCE_ID).withProperties(
                        PropertyFactory.lineColor(routeColorExpr),
                        PropertyFactory.lineWidth(segmentWidthExpr),
                        PropertyFactory.lineOpacity(segmentOpacityExpr),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                    )
                )
                // Direction arrows only on the part after the selected stop.
                style.addLayer(
                    SymbolLayer(ROUTE_ARROWS_LAYER_ID, ROUTE_LINE_SOURCE_ID).withProperties(
                        PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
                        PropertyFactory.symbolSpacing(90f),
                        PropertyFactory.iconImage(IMG_ROUTE_ARROW),
                        PropertyFactory.iconSize(0.55f),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true)
                    ).withFilter(
                        Expression.eq(Expression.get(PROP_SEGMENT), Expression.literal(SEGMENT_UPCOMING))
                    )
                )
                val pinIconExpr = Expression.match(
                    Expression.get(PROP_KIND),
                    Expression.literal(IMG_ROUTE_START),
                    Expression.stop("start", Expression.literal(IMG_ROUTE_START)),
                    Expression.stop("end", Expression.literal(IMG_ROUTE_END))
                )
                style.addLayer(
                    SymbolLayer(ROUTE_PINS_LAYER_ID, ROUTE_PINS_SOURCE_ID).withProperties(
                        PropertyFactory.iconImage(pinIconExpr),
                        PropertyFactory.iconSize(ROUTE_PIN_ICON_SIZE),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true)
                    )
                )

                // Bus stops for both operators. Vehicle markers are added after
                // this layer so the selected route's buses stay visible above stops.
                style.addSource(
                    GeoJsonSource(STOPS_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                style.addImage(IMG_STOP_TOEI, createBusStopBitmap(0xFF00A040.toInt()))
                style.addImage(IMG_STOP_TOKYU, createBusStopBitmap(0xFFD32F2F.toInt()))
                val stopIconExpr = Expression.match(
                    Expression.get(PROP_OPERATOR),
                    Expression.literal(IMG_STOP_TOEI),
                    Expression.stop(Operator.TOEI.name, Expression.literal(IMG_STOP_TOEI)),
                    Expression.stop(Operator.TOKYU.name, Expression.literal(IMG_STOP_TOKYU))
                )
                style.addLayer(
                    SymbolLayer(STOPS_LAYER_ID, STOPS_SOURCE_ID).withProperties(
                        PropertyFactory.iconImage(stopIconExpr),
                        PropertyFactory.iconSize(STOP_ICON_SIZE),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true)
                    )
                )

                style.addSource(
                    GeoJsonSource(SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                val toeiR = createBusBitmap(0xFF00A040.toInt())
                val tokyuR = createBusBitmap(0xFFD32F2F.toInt())
                style.addImage(IMG_BUS_TOEI_R, toeiR)
                style.addImage(IMG_BUS_TOEI_L, flipHorizontally(toeiR))
                style.addImage(IMG_BUS_TOKYU_R, tokyuR)
                style.addImage(IMG_BUS_TOKYU_L, flipHorizontally(tokyuR))
                style.addImage(IMG_ME_PERSON, createPersonBitmap())
                val toeiExpr = Expression.match(
                    Expression.get(PROP_FACING),
                    Expression.literal(IMG_BUS_TOEI_R),
                    Expression.stop("l", Expression.literal(IMG_BUS_TOEI_L))
                )
                val tokyuExpr = Expression.match(
                    Expression.get(PROP_FACING),
                    Expression.literal(IMG_BUS_TOKYU_R),
                    Expression.stop("l", Expression.literal(IMG_BUS_TOKYU_L))
                )
                val iconExpr = Expression.match(
                    Expression.get(PROP_OPERATOR),
                    Expression.literal(IMG_BUS_TOEI_R),
                    Expression.stop(Operator.TOEI.name, toeiExpr),
                    Expression.stop(Operator.TOKYU.name, tokyuExpr)
                )
                // バスは横長の色ベタマーカーにする。
                style.addLayer(
                    SymbolLayer(LAYER_ID, SOURCE_ID).withProperties(
                        PropertyFactory.iconImage(iconExpr),
                        PropertyFactory.iconSize(BUS_ICON_SIZE),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true)
                    )
                )

                // Selected stop highlight (above the bus layer, below favorite stars)
                style.addSource(
                    GeoJsonSource(STOP_HL_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                style.addLayer(
                    CircleLayer(STOP_HL_LAYER_ID, STOP_HL_SOURCE_ID).withProperties(
                        PropertyFactory.circleRadius(14f),
                        PropertyFactory.circleColor("#F9A825"),
                        PropertyFactory.circleOpacity(0.25f),
                        PropertyFactory.circleStrokeColor("#FFFFFF"),
                        PropertyFactory.circleStrokeWidth(2f)
                    )
                )

                // Favorite stop stars (above highlight, below my-location)
                style.addSource(
                    GeoJsonSource(FAV_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                style.addLayer(
                    SymbolLayer(FAV_LAYER_ID, FAV_SOURCE_ID).withProperties(
                        PropertyFactory.iconImage(Expression.get(PROP_ICON)),
                        PropertyFactory.iconSize(1f),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true)
                    )
                )

                // My-location layers (above the bus layer)
                style.addSource(
                    GeoJsonSource(ME_ACC_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                style.addSource(
                    GeoJsonSource(ME_DOT_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                style.addLayer(
                    FillLayer(ME_ACC_FILL_LAYER_ID, ME_ACC_SOURCE_ID).withProperties(
                        PropertyFactory.fillColor(ME_COLOR),
                        PropertyFactory.fillOpacity(0.15f)
                    )
                )
                style.addLayer(
                    LineLayer(ME_ACC_LINE_LAYER_ID, ME_ACC_SOURCE_ID).withProperties(
                        PropertyFactory.lineColor(ME_COLOR),
                        PropertyFactory.lineOpacity(0.4f),
                        PropertyFactory.lineWidth(1f)
                    )
                )
                style.addLayer(
                    SymbolLayer(ME_DOT_LAYER_ID, ME_DOT_SOURCE_ID).withProperties(
                        PropertyFactory.iconImage(IMG_ME_PERSON),
                        PropertyFactory.iconSize(BADGE_ICON_SIZE),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true)
                    )
                )
                styleReady = true
            }
            m.addOnMapClickListener { latLng ->
                val p = m.projection.toScreenLocation(latLng)
                val pad = 28f
                val rect = RectF(p.x - pad, p.y - pad, p.x + pad, p.y + pad)

                val starPoleId = m.queryRenderedFeatures(rect, FAV_LAYER_ID).firstNotNullOfOrNull {
                    if (it.hasProperty(PROP_POLE_ID)) it.getStringProperty(PROP_POLE_ID) else null
                }
                if (starPoleId != null) {
                    selectedIds = emptyList()
                    currentOnStopRouteSelected(starPoleId)
                    return@addOnMapClickListener true
                }

                // 路線選択後に表示されるバスは、重なったバス停より優先してタップできる。
                val busFeatures = m.queryRenderedFeatures(rect, LAYER_ID)
                val ids = busFeatures.mapNotNull {
                    if (it.hasProperty(PROP_ID) && it.hasProperty(PROP_OPERATOR)) {
                        it.getStringProperty(PROP_OPERATOR) + "|" + it.getStringProperty(PROP_ID)
                    } else {
                        null
                    }
                }.distinct()
                if (ids.isNotEmpty()) {
                    selectedIds = ids
                    return@addOnMapClickListener true
                }

                val stopPoleId = m.queryRenderedFeatures(rect, STOPS_LAYER_ID).firstNotNullOfOrNull {
                    if (it.hasProperty(PROP_POLE_ID)) it.getStringProperty(PROP_POLE_ID) else null
                }
                if (stopPoleId != null) {
                    selectedIds = emptyList()
                    currentOnStopRouteSelected(stopPoleId)
                    return@addOnMapClickListener true
                }

                selectedIds = emptyList()
                currentOnSelectStop(null)
                false
            }
        }

        onDispose {
            lifecycle.removeObserver(observer)
            val st = lifecycle.currentState
            if (st.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (st.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            if (st.isAtLeast(Lifecycle.State.CREATED)) mapView.onDestroy()
        }
    }

    // Location updates while the tab is shown and permission is granted.
    DisposableEffect(permissionGranted, lifecycleOwner) {
        if (!permissionGranted) {
            myLocation = null
            return@DisposableEffect onDispose { }
        }
        val lifecycle = lifecycleOwner.lifecycle
        val client = try {
            LocationServices.getFusedLocationProviderClient(context)
        } catch (e: Exception) {
            null
        }
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation
                if (loc != null) myLocation = loc
            }
        }
        var active = false

        @SuppressLint("MissingPermission")
        fun startUpdates() {
            if (active || client == null) return
            if (!hasLocationPermission(context)) return
            try {
                val fine = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val priority = if (fine) Priority.PRIORITY_HIGH_ACCURACY
                else Priority.PRIORITY_BALANCED_POWER_ACCURACY
                val request = LocationRequest.Builder(priority, 5000L)
                    .setMinUpdateIntervalMillis(2000L)
                    .build()
                client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                active = true
                client.lastLocation.addOnSuccessListener { last ->
                    if (last != null && myLocation == null) myLocation = last
                }
            } catch (e: SecurityException) {
                active = false
            } catch (e: Exception) {
                active = false
            }
        }

        fun stopUpdates() {
            if (!active) return
            try {
                client?.removeLocationUpdates(callback)
            } catch (e: Exception) {
                // ignore
            }
            active = false
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> startUpdates()
                Lifecycle.Event.ON_STOP -> stopUpdates()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startUpdates()

        onDispose {
            lifecycle.removeObserver(observer)
            stopUpdates()
        }
    }

    LaunchedEffect(styleReady, map, state.buses, state.polesById) {
        if (!styleReady) return@LaunchedEffect
        val source = map?.style?.getSourceAs<GeoJsonSource>(SOURCE_ID) ?: return@LaunchedEffect
        source.setGeoJson(buildFeatures(state.buses, state.polesById))
    }

    LaunchedEffect(
        styleReady,
        map,
        state.routeShape,
        state.selectedStopPoleId,
        state.patternsById,
        state.polesById
    ) {
        if (!styleReady) return@LaunchedEffect
        val style = map?.style ?: return@LaunchedEffect
        val lineSource = style.getSourceAs<GeoJsonSource>(ROUTE_LINE_SOURCE_ID) ?: return@LaunchedEffect
        val pinsSource = style.getSourceAs<GeoJsonSource>(ROUTE_PINS_SOURCE_ID) ?: return@LaunchedEffect
        val shape = state.routeShape
        if (shape == null || shape.points.size < 2) {
            val empty = FeatureCollection.fromFeatures(emptyList<Feature>())
            lineSource.setGeoJson(empty)
            pinsSource.setGeoJson(empty)
            return@LaunchedEffect
        }
        val pts = shape.points.map { Point.fromLngLat(it.lon, it.lat) }
        // Split at the selected stop: before it faint, from it onward strong.
        // Fallback shapes have one point per stop; road shapes use the nearest point.
        val pattern = state.patternsById[shape.patternId]
        val selectedPole = state.selectedStopPoleId?.let { state.polesById[it] }
        val selectedIndex = if (pattern != null && state.selectedStopPoleId != null) {
            pattern.poleIdsInOrder.indexOf(state.selectedStopPoleId)
        } else {
            -1
        }
        val splitIndex = when {
            selectedPole == null || selectedIndex < 0 -> 0
            pts.size == pattern?.poleIdsInOrder?.size -> selectedIndex.coerceIn(0, pts.lastIndex)
            else -> shape.points.indices.minByOrNull { i ->
                val dLat = shape.points[i].lat - selectedPole.lat
                val dLon = shape.points[i].lon - selectedPole.lon
                dLat * dLat + dLon * dLon
            } ?: 0
        }
        val lineFeatures = ArrayList<Feature>()
        fun addSegment(points: List<Point>, segment: String) {
            if (points.size < 2) return
            val feature = Feature.fromGeometry(LineString.fromLngLats(points))
            feature.addStringProperty(PROP_OPERATOR, shape.operator.name)
            feature.addStringProperty(PROP_SEGMENT, segment)
            lineFeatures.add(feature)
        }
        addSegment(pts.subList(0, splitIndex + 1), SEGMENT_PAST)
        addSegment(pts.subList(splitIndex, pts.size), SEGMENT_UPCOMING)
        lineSource.setGeoJson(FeatureCollection.fromFeatures(lineFeatures))

        val startFeature = Feature.fromGeometry(pts.first())
        startFeature.addStringProperty(PROP_KIND, "start")
        val endFeature = Feature.fromGeometry(pts.last())
        endFeature.addStringProperty(PROP_KIND, "end")
        pinsSource.setGeoJson(FeatureCollection.fromFeatures(listOf(startFeature, endFeature)))
    }

    LaunchedEffect(styleReady, map, myLocation, permissionGranted) {
        if (!styleReady) return@LaunchedEffect
        val style = map?.style ?: return@LaunchedEffect
        val dotSource = style.getSourceAs<GeoJsonSource>(ME_DOT_SOURCE_ID) ?: return@LaunchedEffect
        val accSource = style.getSourceAs<GeoJsonSource>(ME_ACC_SOURCE_ID) ?: return@LaunchedEffect
        val loc = myLocation
        if (!permissionGranted || loc == null) {
            val empty = FeatureCollection.fromFeatures(emptyList<Feature>())
            dotSource.setGeoJson(empty)
            accSource.setGeoJson(empty)
            return@LaunchedEffect
        }
        dotSource.setGeoJson(
            Feature.fromGeometry(Point.fromLngLat(loc.longitude, loc.latitude))
        )
        val acc = if (loc.hasAccuracy()) loc.accuracy.toDouble() else 0.0
        if (acc > 0.0) {
            accSource.setGeoJson(
                Feature.fromGeometry(accuracyPolygon(loc.latitude, loc.longitude, acc.coerceAtMost(10000.0)))
            )
        } else {
            accSource.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
        }
    }

    val addedFavImages = remember { mutableSetOf<String>() }

    LaunchedEffect(
        styleReady,
        map,
        state.favoritePoleIds,
        state.polesById,
        state.selectedOperators,
        state.selectedPatternId,
        state.patternsById
    ) {
        if (!styleReady) return@LaunchedEffect
        val style = map?.style ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(FAV_SOURCE_ID) ?: return@LaunchedEffect
        val density = context.resources.displayMetrics.density
        val features = ArrayList<Feature>()
        val current = HashSet<String>()
        val visiblePoleIds = visibleStops(
            poles = state.polesById.values,
            selectedOperators = state.selectedOperators,
            selectedPatternId = state.selectedPatternId,
            patternsById = state.patternsById
        ).map { it.id }.toSet()
        for (poleId in state.favoritePoleIds) {
            if (poleId !in visiblePoleIds) continue
            val pole = state.polesById[poleId] ?: continue
            val imageName = FAV_IMAGE_PREFIX + pole.id
            style.addImage(imageName, createFavoriteStopBitmap(pole.title, density))
            current.add(imageName)
            val feature = Feature.fromGeometry(Point.fromLngLat(pole.lon, pole.lat))
            feature.addStringProperty(PROP_POLE_ID, pole.id)
            feature.addStringProperty(PROP_ICON, imageName)
            features.add(feature)
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
        for (name in addedFavImages) {
            if (name !in current) style.removeImage(name)
        }
        addedFavImages.clear()
        addedFavImages.addAll(current)
    }

    LaunchedEffect(
        styleReady,
        map,
        state.polesById,
        state.selectedOperators,
        state.selectedPatternId,
        state.patternsById
    ) {
        if (!styleReady) return@LaunchedEffect
        val style = map?.style ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(STOPS_SOURCE_ID) ?: return@LaunchedEffect
        val features = visibleStops(
            poles = state.polesById.values,
            selectedOperators = state.selectedOperators,
            selectedPatternId = state.selectedPatternId,
            patternsById = state.patternsById
        )
            .map { pole ->
                Feature.fromGeometry(Point.fromLngLat(pole.lon, pole.lat)).apply {
                    addStringProperty(PROP_POLE_ID, pole.id)
                    addStringProperty(PROP_OPERATOR, pole.operator.name)
                }
            }
        source.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    LaunchedEffect(styleReady, map, state.selectedStopPoleId, state.polesById) {
        if (!styleReady) return@LaunchedEffect
        val style = map?.style ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(STOP_HL_SOURCE_ID) ?: return@LaunchedEffect
        val pole = state.selectedStopPoleId?.let { state.polesById[it] }
        if (pole == null) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
        } else {
            source.setGeoJson(Feature.fromGeometry(Point.fromLngLat(pole.lon, pole.lat)))
        }
    }

    LaunchedEffect(styleReady, map, state.mapFocusSeq) {
        if (!styleReady) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val poleId = state.mapFocusPoleId ?: return@LaunchedEffect
        val pole = state.polesById[poleId]
        if (pole != null) {
            m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pole.lat, pole.lon), 16.0))
        }
        onMapFocusConsumed()
    }

    fun moveToMyLocation() {
        requestLocation(context) { lat, lon ->
            map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 15.0))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted = hasLocationPermission(context)
        if (result.values.any { it }) {
            moveToMyLocation()
        } else {
            Toast.makeText(context, "位置情報の権限がないため東京周辺を表示します", Toast.LENGTH_SHORT).show()
        }
    }

    val selectedBus: BusVehicle? = selectedIds.firstOrNull()?.let { key ->
        state.buses.firstOrNull { busKey(it) == key }
    }

    LaunchedEffect(selectedBus?.operator, selectedBus?.id) {
        onBusSelected(selectedBus)
    }

    // 路線を切り替えたら、前の路線で選んでいたバスカードは閉じる。
    LaunchedEffect(state.selectedPatternId, state.buses) {
        val visibleIds = state.buses.map { busKey(it) }.toSet()
        val filtered = selectedIds.filter { it in visibleIds }
        if (filtered != selectedIds) selectedIds = filtered
    }

    val selectedStopPole: BusStopPole? =
        if (selectedBus == null) state.selectedStopPoleId?.let { state.polesById[it] } else null

    Box(modifier = modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            topContent()
            if (selectedBus != null) {
                SelectedBusCard(
                    bus = selectedBus,
                    state = state,
                    othersCount = selectedIds.size - 1,
                    onClose = { selectedIds = emptyList() }
                )
            }
            if (selectedStopPole != null) {
                SelectedStopCard(
                    pole = selectedStopPole,
                    state = state,
                    isFavorite = selectedStopPole.id in state.favoritePoleIds,
                    onToggleFavorite = { onToggleFavorite(selectedStopPole.id) },
                    onRouteSelected = onRouteSelected,
                    onClose = { onSelectStop(null) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            // 地図コントロール（右寄せ。カードの下に自然に配置される）
            MapControlCluster(
                bearing = cameraBearing,
                zoom = cameraZoom,
                onCompassClick = {
                    map?.let { m ->
                        val cur = m.cameraPosition
                        m.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder(cur).bearing(0.0).build()
                            )
                        )
                    }
                },
                onMyLocationClick = {
                    if (hasLocationPermission(context)) {
                        permissionGranted = true
                        moveToMyLocation()
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                onZoomIn = { map?.animateCamera(CameraUpdateFactory.zoomIn()) },
                onZoomOut = { map?.animateCamera(CameraUpdateFactory.zoomOut()) },
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

// コンパス + すりガラス風カプセル（現在地 / ＋ / ズームバー / −）
@Composable
private fun MapControlCluster(
    bearing: Double,
    zoom: Double,
    onCompassClick: () -> Unit,
    onMyLocationClick: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 北向き(|bearing| < 0.5°)のときはコンパスをフェードアウト
    val compassVisible = abs(bearing) >= 0.5
    val compassAlpha by animateFloatAsState(
        targetValue = if (compassVisible) 1f else 0f,
        label = "compassAlpha"
    )
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val capsuleShape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // コンパス（非表示でもスペースは確保する）
        Box(
            modifier = Modifier
                .size(42.dp)
                .alpha(compassAlpha)
                .shadow(3.dp, CircleShape)
                .background(Color.White.copy(alpha = 0.92f), CircleShape)
                .then(
                    if (compassVisible) Modifier.clickable(onClick = onCompassClick) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            ComposeCanvas(
                modifier = Modifier
                    .size(42.dp)
                    .rotate(-bearing.toFloat())
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val h = 14.dp.toPx()
                val w = 5.dp.toPx()
                val north = ComposePath().apply {
                    moveTo(cx, cy - h)
                    lineTo(cx - w, cy)
                    lineTo(cx + w, cy)
                    close()
                }
                val south = ComposePath().apply {
                    moveTo(cx - w, cy)
                    lineTo(cx + w, cy)
                    lineTo(cx, cy + h)
                    close()
                }
                drawPath(south, Color(0xFF9E9E9E))
                drawPath(north, Color(0xFFD32F2F))
            }
        }

        // すりガラス風カプセル
        Column(
            modifier = Modifier
                .width(52.dp)
                .shadow(6.dp, capsuleShape)
                .background(surface.copy(alpha = 0.86f), capsuleShape)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    capsuleShape
                )
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 現在地ボタン
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(Color(0xFF14532D), CircleShape)
                    .clickable(onClick = onMyLocationClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = "現在地",
                    tint = Color(0xFFDFF5E3),
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .height(1.dp)
                    .background(onSurface.copy(alpha = 0.12f))
            )
            // ＋
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clickable(onClick = onZoomIn),
                contentAlignment = Alignment.Center
            ) {
                Text("+", fontSize = 23.sp, color = onSurface)
            }
            // ズームバー（下から上へ埋まるレベルメーター）
            val filled = (((zoom - ZOOM_BAR_MIN) / (ZOOM_BAR_MAX - ZOOM_BAR_MIN)) * ZOOM_BAR_SEGMENTS)
                .roundToInt()
                .coerceIn(0, ZOOM_BAR_SEGMENTS)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0 until ZOOM_BAR_SEGMENTS) {
                    val on = (ZOOM_BAR_SEGMENTS - 1 - i) < filled
                    Box(
                        modifier = Modifier
                            .width(15.dp)
                            .height(3.dp)
                            .background(
                                if (on) Color(0xFF00A040) else onSurface.copy(alpha = 0.18f),
                                RoundedCornerShape(2.dp)
                            )
                    )
                }
            }
            // −
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clickable(onClick = onZoomOut),
                contentAlignment = Alignment.Center
            ) {
                Text("−", fontSize = 23.sp, color = onSurface)
            }
        }
    }
}

@Composable
private fun SelectedBusCard(
    bus: BusVehicle,
    state: BusUiState,
    othersCount: Int,
    onClose: () -> Unit
) {
    val stopTitle = currentStopTitle(bus, state.polesById)
    val shape = state.routeShape?.takeIf { bus.patternId != null && it.patternId == bus.patternId }
    val tokens = bus.note.split(Regex("\\s+")).filter { it.isNotBlank() }
    val badgeText = tokens.firstOrNull()
    val destinationText: String? =
        shape?.destinationName?.takeIf { it.isNotBlank() }?.let { "${it}行き" }
            ?: tokens.getOrNull(1)?.takeIf { "→" !in it }
    val arrowToken = tokens.firstOrNull { "→" in it }
    val noteOrigin = arrowToken?.substringBefore("→")?.takeIf { it.isNotBlank() }
    val noteDest = arrowToken?.substringAfter("→")?.takeIf { it.isNotBlank() }
    val originName: String?
    val destName: String?
    if (shape?.originName != null && shape.destinationName != null) {
        originName = shape.originName
        destName = shape.destinationName
    } else if (noteOrigin != null && noteDest != null) {
        originName = noteOrigin
        destName = noteDest
    } else {
        originName = null
        destName = null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OperatorDot(bus.operator)
                Text(
                    bus.operator.labelJa,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (badgeText != null) {
                    Surface(
                        color = bus.operator.uiColor(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            badgeText,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                }
                if (destinationText != null) {
                    Text(
                        destinationText,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = if (badgeText != null) 10.dp else 0.dp)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "閉じる")
                }
            }
            if (originName != null && destName != null) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFF2E9E4F), fontWeight = FontWeight.Bold)) {
                            append("始")
                        }
                        append(" $originName → ")
                        withStyle(SpanStyle(color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold)) {
                            append("終")
                        }
                        append(" $destName")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
            Text(
                "現在地付近：$stopTitle",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 12.dp)
            )
            if (othersCount > 0) {
                Text(
                    "この付近に他に${othersCount}台",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
        }
    }
}

private fun currentStopTitle(bus: BusVehicle, poles: Map<String, BusStopPole>): String {
    val fromTitle = bus.fromPoleId?.let { poles[it]?.title }
    if (fromTitle != null) return fromTitle
    val toTitle = bus.toPoleId?.let { poles[it]?.title }
    if (toTitle != null) return toTitle
    return bus.note.substringAfterLast(' ', bus.note)
}

private fun buildFeatures(
    buses: List<BusVehicle>,
    poles: Map<String, BusStopPole>
): FeatureCollection {
    val features = ArrayList<Feature>(buses.size)
    for (bus in buses) {
        val fromPole = bus.fromPoleId?.let { poles[it] }
        val toPole = bus.toPoleId?.let { poles[it] }
        val pole = fromPole ?: toPole ?: continue
        val feature = Feature.fromGeometry(Point.fromLngLat(pole.lon, pole.lat))
        val bearing = if (fromPole != null && toPole != null &&
            (fromPole.lat != toPole.lat || fromPole.lon != toPole.lon)
        ) {
            computeBearing(fromPole.lat, fromPole.lon, toPole.lat, toPole.lon)
        } else {
            0.0
        }
        val facing = if (bearing >= 0.0 && bearing < 180.0) "r" else "l"
        feature.addStringProperty(PROP_ID, bus.id)
        feature.addStringProperty(PROP_OPERATOR, bus.operator.name)
        feature.addStringProperty(PROP_FACING, facing)
        features.add(feature)
    }
    return FeatureCollection.fromFeatures(features)
}

private fun accuracyPolygon(lat: Double, lon: Double, radiusMeters: Double): Polygon {
    val steps = 64
    val metersPerDegLat = 111320.0
    val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.01)
    val metersPerDegLon = metersPerDegLat * cosLat
    val ring = ArrayList<Point>(steps + 1)
    for (i in 0 until steps) {
        val angle = 2.0 * Math.PI * i / steps
        val dLat = radiusMeters * Math.sin(angle) / metersPerDegLat
        val dLon = radiusMeters * Math.cos(angle) / metersPerDegLon
        ring.add(Point.fromLngLat(lon + dLon, lat + dLat))
    }
    ring.add(ring[0])
    return Polygon.fromLngLats(listOf(ring))
}

private fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
}

@SuppressLint("MissingPermission")
private fun requestLocation(context: Context, onLocation: (Double, Double) -> Unit) {
    if (!hasLocationPermission(context)) return
    val failed = {
        Toast.makeText(context, "現在地を取得できませんでした", Toast.LENGTH_SHORT).show()
    }
    try {
        val client = LocationServices.getFusedLocationProviderClient(context)
        client.getCurrentLocation(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            CancellationTokenSource().token
        ).addOnSuccessListener { loc ->
            if (loc != null) {
                onLocation(loc.latitude, loc.longitude)
            } else {
                client.lastLocation
                    .addOnSuccessListener { last ->
                        if (last != null) onLocation(last.latitude, last.longitude) else failed()
                    }
                    .addOnFailureListener { failed() }
            }
        }.addOnFailureListener { failed() }
    } catch (e: SecurityException) {
        failed()
    }
}
