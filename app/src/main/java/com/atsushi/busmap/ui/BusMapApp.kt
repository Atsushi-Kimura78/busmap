package com.atsushi.busmap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.atsushi.busmap.data.Operator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun Operator.uiColor(): Color = when (this) {
    Operator.TOEI -> Color(0xFF00A040)
    Operator.TOKYU -> Color(0xFFD32F2F)
}

@Composable
internal fun OperatorDot(operator: Operator, size: Dp = 10.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(operator.uiColor(), CircleShape)
    )
}

@Composable
private fun BusIllustration(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 40.dp, height = 26.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.dp.toPx()
        val bodyH = h * 0.80f
        val corner = 4.dp.toPx()

        // body
        drawRoundRect(
            color = Color(0xFFFFFBF0),
            topLeft = Offset.Zero,
            size = Size(w, bodyH),
            cornerRadius = CornerRadius(corner, corner)
        )
        // stripe band
        drawRect(
            color = color,
            topLeft = Offset(stroke, h * 0.50f),
            size = Size(w - stroke * 2, h * 0.14f)
        )
        // windows
        val winColor = Color(0xFF9FD3F5)
        val margin = w * 0.07f
        val gap = w * 0.04f
        val winW = (w - margin * 2 - gap * 2) / 3f
        for (i in 0 until 3) {
            drawRoundRect(
                color = winColor,
                topLeft = Offset(margin + i * (winW + gap), h * 0.12f),
                size = Size(winW, h * 0.27f),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
            )
        }
        // outline
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(w - stroke, bodyH - stroke),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = stroke)
        )
        // wheels
        val r = h * 0.15f
        val cy = h * 0.85f
        listOf(w * 0.22f, w * 0.78f).forEach { cx ->
            drawCircle(color = Color(0xFF263238), radius = r, center = Offset(cx, cy))
            drawCircle(color = Color(0xFFB0BEC5), radius = r * 0.4f, center = Offset(cx, cy))
        }
    }
}

@Composable
private fun BusStopIllustration(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 26.dp, height = 26.dp)) {
        val w = size.width
        val cx = w / 2f
        val gray = Color(0xFF757575)
        // round sign with white band
        drawCircle(color = color, radius = w * 0.24f, center = Offset(cx, w * 0.26f))
        drawRect(color = Color.White, topLeft = Offset(cx - w * 0.24f, w * 0.17f), size = Size(w * 0.48f, w * 0.18f))
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint().apply {
                this.color = android.graphics.Color.rgb(55, 71, 79)
                textSize = w * 0.17f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textAlign = android.graphics.Paint.Align.CENTER
            }
            canvas.nativeCanvas.drawText("BUS", cx, w * 0.315f, paint)
        }
        // pole + timetable board
        drawRect(color = gray, topLeft = Offset(cx - w * 0.03f, w * 0.48f), size = Size(w * 0.06f, w * 0.08f))
        drawRoundRect(color = gray, topLeft = Offset(cx - w * 0.20f, w * 0.56f), size = Size(w * 0.40f, w * 0.38f), cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()))
        drawRect(color = Color.White, topLeft = Offset(cx - w * 0.15f, w * 0.60f), size = Size(w * 0.30f, w * 0.30f))
        for (i in 0 until 3) {
            drawRoundRect(color = gray, topLeft = Offset(cx - w * 0.10f, w * (0.65f + i * 0.09f)), size = Size(w * 0.20f, w * 0.04f), cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()))
        }
    }
}

@Composable
private fun OperatorCard(
    operator: Operator,
    selected: Boolean,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = operator.uiColor()
    val shape = RoundedCornerShape(16.dp)
    val surface = MaterialTheme.colorScheme.surface
    val bg = if (selected) color.copy(alpha = 0.14f).compositeOver(surface) else surface
    val contentAlpha = if (selected) 1f else 0.55f
    Box(
        modifier = modifier
            .background(bg, shape)
            .border(2.dp, color.copy(alpha = contentAlpha), shape)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .alpha(contentAlpha)
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(width = 40.dp, height = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (operator == Operator.TOKYU) {
                        BusStopIllustration(color = color)
                    } else {
                        BusIllustration(color = color)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = operator.labelJa,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.size(22.dp)) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(color, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "選択中",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.size(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun operatorSubtitle(state: BusUiState, operator: Operator): String {
    if (operator == Operator.TOKYU) return "バス停・路線のみ"
    val count = state.busCounts[operator]
    return "運行中 ${count?.toString() ?: "--"}台"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusMapApp(viewModel: BusViewModel) {
    val state by viewModel.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(
                    title = { Text("busmap") },
                    actions = {
                        IconButton(onClick = { viewModel.refresh() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "更新")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "設定")
                        }
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Operator.values().forEach { op ->
                        OperatorCard(
                            operator = op,
                            selected = op in state.selectedOperators,
                            subtitle = operatorSubtitle(state, op),
                            onClick = { viewModel.toggleOperator(op) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = {
                        Icon(
                            if (tab == 0) Icons.Filled.Map else Icons.Outlined.Map,
                            contentDescription = null
                        )
                    },
                    label = { Text("地図") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = {
                        Icon(
                            if (tab == 1) Icons.Filled.DirectionsBus else Icons.Outlined.DirectionsBus,
                            contentDescription = null
                        )
                    },
                    label = { Text("バス停") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            StatusArea(state = state, onRetry = { viewModel.refresh() })
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (tab == 0) {
                    MapTab(
                        state = state,
                        onBusSelected = { viewModel.onBusSelected(it) },
                        onSelectStop = { viewModel.selectStop(it) },
                        onStopRouteSelected = { viewModel.onStopRouteSelected(it) },
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        onMapFocusConsumed = { viewModel.consumeMapFocus() },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    StopsTab(
                        state = state,
                        onSelectStop = { viewModel.selectStop(it) },
                        onShowOnMap = {
                            viewModel.showStopOnMap(it)
                            tab = 0
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(onDismiss = { showSettings = false })
    }
}

@Composable
private fun StatusArea(state: BusUiState, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (state.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        val error = state.error
        if (error != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRetry) { Text("再試行") }
                }
            }
        }
        val updated = state.lastUpdatedEpochMs
        if (updated != null) {
            val label = remember(updated) {
                SimpleDateFormat("HH:mm:ss", Locale.JAPAN).format(Date(updated))
            }
            Text(
                text = "最終更新 $label",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }
    }
}


@Composable
private fun SettingsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("データ出典", style = MaterialTheme.typography.titleSmall)
                Text(
                    "バス位置・停留所・路線データ: 公共交通オープンデータセンター(ODPT)、東京都交通局、東急バス\n" +
                        "地図: © OpenStreetMap contributors / OpenFreeMap\n" +
                        "バスの位置は停留所単位の情報であり、GPSによる正確な位置ではありません。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("閉じる") }
        }
    )
}
