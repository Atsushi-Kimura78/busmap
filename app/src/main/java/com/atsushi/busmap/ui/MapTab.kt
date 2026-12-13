package com.atsushi.busmap.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.RectF
import android.location.Location
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.atsushi.busmap.data.BusStopPole
import com.atsushi.busmap.data.BusVehicle
import com.atsushi.busmap.data.Operator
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
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.cos

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val SOURCE_ID = "buses"
private const val LAYER_ID = "buses-layer"
private const val PROP_ID = "id"
private const val PROP_OPERATOR = "operator"

private const val ME_DOT_SOURCE_ID = "my-location-dot"
private const val ME_ACC_SOURCE_ID = "my-location-accuracy"
private const val ME_ACC_FILL_LAYER_ID = "my-location-accuracy-fill"
private const val ME_ACC_LINE_LAYER_ID = "my-location-accuracy-line"
private const val ME_DOT_LAYER_ID = "my-location-dot-layer"
private const val ME_COLOR = "#1a73e8"

private fun busKey(bus: BusVehicle): String = bus.operator.name + "|" + bus.id

@Composable
fun MapTab(
    state: BusUiState,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var permissionGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var myLocation by remember { mutableStateOf<Location?>(null) }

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
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(35.69, 139.73))
                .zoom(11.0)
                .build()
            m.setStyle(STYLE_URL) { style ->
                style.addSource(
                    GeoJsonSource(SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>()))
                )
                val colorExpr = Expression.match(
                    Expression.get(PROP_OPERATOR),
                    Expression.color(Operator.TOEI.uiColor().toArgb()),
                    Expression.stop(Operator.TOEI.name, Expression.color(Operator.TOEI.uiColor().toArgb())),
                    Expression.stop(Operator.TOKYU.name, Expression.color(Operator.TOKYU.uiColor().toArgb()))
                )
                style.addLayer(
                    CircleLayer(LAYER_ID, SOURCE_ID).withProperties(
                        PropertyFactory.circleRadius(7f),
                        PropertyFactory.circleColor(colorExpr),
                        PropertyFactory.circleStrokeColor("#FFFFFF"),
                        PropertyFactory.circleStrokeWidth(2f)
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
                    CircleLayer(ME_DOT_LAYER_ID, ME_DOT_SOURCE_ID).withProperties(
                        PropertyFactory.circleRadius(8f),
                        PropertyFactory.circleColor(ME_COLOR),
                        PropertyFactory.circleStrokeColor("#FFFFFF"),
                        PropertyFactory.circleStrokeWidth(3f)
                    )
                )
                styleReady = true
            }
            m.addOnMapClickListener { latLng ->
                val p = m.projection.toScreenLocation(latLng)
                val pad = 24f
                val rect = RectF(p.x - pad, p.y - pad, p.x + pad, p.y + pad)
                val features = m.queryRenderedFeatures(rect, LAYER_ID)
                val ids = features.mapNotNull {
                    if (it.hasProperty(PROP_ID) && it.hasProperty(PROP_OPERATOR)) {
                        it.getStringProperty(PROP_OPERATOR) + "|" + it.getStringProperty(PROP_ID)
                    } else {
                        null
                    }
                }.distinct()
                selectedIds = ids
                ids.isNotEmpty()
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
    val needsKey = state.needsKey
    val showCount = state.selectedOperators.any { it != Operator.TOKYU || state.consumerKeySet }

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
            if (needsKey) {
                KeyGuidanceCard(onOpenSettings = onOpenSettings)
            }
            if (showCount) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(
                        text = "運行中 ${state.buses.size}台",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.End
        ) {
            FloatingActionButton(
                onClick = {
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
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = "現在地")
            }
            if (selectedBus != null) {
                Spacer(Modifier.height(12.dp))
                SelectedBusCard(
                    bus = selectedBus,
                    state = state,
                    othersCount = selectedIds.size - 1,
                    onClose = { selectedIds = emptyList() }
                )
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
    val patternTitle = bus.patternId?.let { state.patternsById[it]?.title }
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OperatorDot(bus.operator)
                    Text(
                        bus.operator.labelJa,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                Text(bus.note, style = MaterialTheme.typography.titleMedium)
                Text(
                    "現在の停留所: $stopTitle",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (patternTitle != null) {
                    Text(
                        patternTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (othersCount > 0) {
                    Text(
                        "この付近に他に${othersCount}台",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "閉じる")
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
        val pole = bus.fromPoleId?.let { poles[it] }
            ?: bus.toPoleId?.let { poles[it] }
            ?: continue
        val feature = Feature.fromGeometry(Point.fromLngLat(pole.lon, pole.lat))
        feature.addStringProperty(PROP_ID, bus.id)
        feature.addStringProperty(PROP_OPERATOR, bus.operator.name)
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
