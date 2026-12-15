package jp.busmap.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateBottomPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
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
import jp.busmap.app.data.Operator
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
    val surface = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val bg = if (selected) color.copy(alpha = 0.14f).compositeOver(surface) else surface
    val contentAlpha = if (selected) 1f else 0.55f
    Box(
        modifier = modifier
            .shadow(6.dp, shape)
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

private fun operatorSubtitle(): String = "バス停・路線"

@Composable
private fun OperatorSelector(
    state: BusUiState,
    onToggleOperator: (Operator) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Operator.values().forEach { op ->
            OperatorCard(
                operator = op,
                selected = op in state.selectedOperators,
                subtitle = operatorSubtitle(),
                onClick = { onToggleOperator(op) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun BusMapApp(viewModel: BusViewModel) {
    val state by viewModel.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    Scaffold(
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
                NavigationBarItem(
                    selected = false,
                    onClick = { showSettings = true },
                    icon = {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = null
                        )
                    },
                    label = { Text("設定") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            if (tab == 0) {
                MapTab(
                    state = state,
                    onBusSelected = { viewModel.onBusSelected(it) },
                    onSelectStop = { viewModel.selectStop(it) },
                    onStopRouteSelected = { viewModel.onStopRouteSelected(it) },
                    onRouteSelected = { viewModel.onRouteSelected(it) },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onMapFocusConsumed = { viewModel.consumeMapFocus() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    OperatorSelector(
                        state = state,
                        onToggleOperator = { viewModel.toggleOperator(it) },
                        modifier = Modifier.statusBarsPadding()
                    )
                    StatusArea(state = state, onRetry = { viewModel.refresh() })
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 12.dp, top = 12.dp, end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OperatorSelector(
                            state = state,
                            onToggleOperator = { viewModel.toggleOperator(it) }
                        )
                        StatusArea(state = state, onRetry = { viewModel.refresh() })
                    }
                    StopsTab(
                        state = state,
                        onSelectStop = { viewModel.selectStop(it) },
                        onShowOnMap = {
                            viewModel.showStopOnMap(it)
                            tab = 0
                        },
                        onRouteSelected = { viewModel.onRouteSelected(it) },
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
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
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (state.loading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }
        val error = state.error
        if (error != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.97f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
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
        val label = remember(updated) {
            if (updated != null) {
                val time = SimpleDateFormat("HH:mm:ss", Locale.JAPAN).format(Date(updated))
                "最終更新 $time"
            } else {
                "データを更新"
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 4.dp,
            modifier = Modifier.clickable(onClick = onRetry)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "更新",
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall
                )
            }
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
