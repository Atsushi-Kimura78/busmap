package com.atsushi.busmap.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.PointF
import android.graphics.RectF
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
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val SOURCE_ID = "buses"
private const val LAYER_ID = "buses-layer"
private const val PROP_ID = "id"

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

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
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
                style.addLayer(
                    CircleLayer(LAYER_ID, SOURCE_ID).withProperties(
                        PropertyFactory.circleRadius(7f),
                        PropertyFactory.circleColor("#1A7F37"),
                        PropertyFactory.circleStrokeColor("#FFFFFF"),
                        PropertyFactory.circleStrokeWidth(2f)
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
                    if (it.hasProperty(PROP_ID)) it.getStringProperty(PROP_ID) else null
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

    LaunchedEffect(styleReady, map, state.buses, state.polesById) {
        if (!styleReady) return@LaunchedEffect
        val source = map?.style?.getSourceAs<GeoJsonSource>(SOURCE_ID) ?: return@LaunchedEffect
        source.setGeoJson(buildFeatures(state.buses, state.polesById))
    }

    fun moveToMyLocation() {
        requestLocation(context) { lat, lon ->
            map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 15.0))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) {
            moveToMyLocation()
        } else {
            Toast.makeText(context, "位置情報の権限がないため東京周辺を表示します", Toast.LENGTH_SHORT).show()
        }
    }

    val selectedBus: BusVehicle? = selectedIds.firstOrNull()?.let { id ->
        state.buses.firstOrNull { it.id == id }
    }
    val needsKey = state.operator == Operator.TOKYU && !state.consumerKeySet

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
            } else {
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
        features.add(feature)
    }
    return FeatureCollection.fromFeatures(features)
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
