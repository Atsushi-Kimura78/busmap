package com.atsushi.busmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.atsushi.busmap.data.BusStopPole

private const val MAX_RESULTS = 100

@Composable
fun StopsTab(
    state: BusUiState,
    onSelectStop: (String?) -> Unit,
    onShowOnMap: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }

    val searchResult = remember(state.polesById, query) {
        val q = query.trim()
        val all = state.polesById.values
        val filtered = if (q.isEmpty()) {
            all.toList()
        } else {
            all.filter { it.title.contains(q, ignoreCase = true) || it.kana.contains(q, ignoreCase = true) }
        }
        val sorted = filtered.sortedWith(compareBy({ it.kana }, { it.id }))
        Pair(sorted.take(MAX_RESULTS), sorted.size)
    }
    val results = searchResult.first
    val totalCount = searchResult.second

    val favorites = remember(state.favoritePoleIds, state.polesById) {
        state.favoritePoleIds.mapNotNull { state.polesById[it] }
    }
    val selectedPole = state.selectedStopPoleId?.let { state.polesById[it] }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "クリア")
                        }
                    }
                },
                label = { Text("停留所名・よみがなで検索") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (selectedPole != null) {
            item(key = "selected") {
                SelectedStopCard(
                    pole = selectedPole,
                    state = state,
                    isFavorite = state.favoritePoleIds.contains(selectedPole.id),
                    onToggleFavorite = { onToggleFavorite(selectedPole.id) },
                    onClose = { onSelectStop(null) }
                )
            }
        }

        if (favorites.isNotEmpty() && query.isBlank()) {
            item(key = "fav-header") {
                SectionHeader("お気に入り")
            }
            items(favorites, key = { "fav:" + it.id }) { pole ->
                StopRow(
                    pole = pole,
                    state = state,
                    isFavorite = true,
                    selected = pole.id == state.selectedStopPoleId,
                    onClick = { onShowOnMap(pole.id) },
                    onToggleFavorite = { onToggleFavorite(pole.id) }
                )
            }
        }

        item(key = "res-header") {
            SectionHeader(if (query.isBlank()) "バス停一覧" else "検索結果 ${totalCount}件")
        }

        if (results.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = if (state.polesById.isEmpty()) {
                        "バス停データを読み込み中、または未取得です"
                    } else {
                        "該当するバス停がありません"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            items(results, key = { "res:" + it.id }) { pole ->
                StopRow(
                    pole = pole,
                    state = state,
                    isFavorite = state.favoritePoleIds.contains(pole.id),
                    selected = pole.id == state.selectedStopPoleId,
                    onClick = { onShowOnMap(pole.id) },
                    onToggleFavorite = { onToggleFavorite(pole.id) }
                )
            }
            if (totalCount > results.size) {
                item(key = "more") {
                    Text(
                        text = "上位${MAX_RESULTS}件を表示中。検索で絞り込めます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun StarButton(isFavorite: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Icons.Default.Star,
            contentDescription = if (isFavorite) "お気に入りから外す" else "お気に入りに追加",
            tint = if (isFavorite) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun StopRow(
    pole: BusStopPole,
    state: BusUiState,
    isFavorite: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val destination = pole.patternIds.firstNotNullOfOrNull { state.patternsById[it]?.title }
    ListItem(
        headlineContent = { Text(pole.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val sub = if (destination != null) "${pole.kana}  ・  $destination" else pole.kana
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = { OperatorDot(pole.operator) },
        trailingContent = { StarButton(isFavorite, onToggleFavorite) },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
        ),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
internal fun SelectedStopCard(
    pole: BusStopPole,
    state: BusUiState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(pole.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        pole.kana,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OperatorDot(pole.operator, 8.dp)
                        Text(
                            pole.operator.labelJa,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
                StarButton(isFavorite, onToggleFavorite)
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "閉じる")
                }
            }
            val shape = state.routeShape
            if (shape != null && (shape.originName != null || shape.destinationName != null)) {
                Text(
                    "路線 始 ${shape.originName ?: "?"} → 終 ${shape.destinationName ?: "?"}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp, end = 12.dp)
                )
            }
            if (state.departures.isNotEmpty()) {
                Text(
                    "次の発車（時刻表）",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                )
                val now = java.time.LocalTime.now()
                state.departures.forEach { dep ->
                    val parts = dep.time.split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    val diff = (h % 24) * 60 + m - (now.hour * 60 + now.minute)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${dep.time}  ${dep.destination?.let { it + "行き" } ?: ""}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            if (diff >= 0) "あと${diff}分" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    "※時刻表ベース。遅延は反映されません",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
            Text(
                "接近中のバス",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )
            if (state.approaching.isEmpty()) {
                Text(
                    "接近中のバスはありません",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp)
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    state.approaching.forEach { item ->
                        Column {
                            Text(
                                "あと${item.stopsAway}停・約${item.etaMinutes}分",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OperatorDot(item.vehicle.operator, 8.dp)
                                Text(
                                    "${item.vehicle.operator.labelJa}  ${item.vehicle.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                            Text(
                                "現在: ${item.currentStopTitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Text(
                "※ 位置は停留所単位、所要時間は停留所数からの概算です",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
