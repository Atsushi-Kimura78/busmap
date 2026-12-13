package com.atsushi.busmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.atsushi.busmap.data.Operator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusMapApp(viewModel: BusViewModel) {
    val state by viewModel.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            Column(modifier = Modifier) {
                TopAppBar(
                    title = { Text("busmap") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    actions = {
                        IconButton(onClick = { viewModel.refresh() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "更新")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "設定")
                        }
                    }
                )
                Surface(color = MaterialTheme.colorScheme.surface) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        val ops = Operator.values()
                        ops.forEachIndexed { index, op ->
                            SegmentedButton(
                                selected = state.operator == op,
                                onClick = { viewModel.selectOperator(op) },
                                shape = SegmentedButtonDefaults.itemShape(index, ops.size)
                            ) {
                                Text(op.labelJa)
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Place, contentDescription = null) },
                    label = { Text("地図") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Search, contentDescription = null) },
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
                        onOpenSettings = { showSettings = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    StopsTab(
                        state = state,
                        onSelectStop = { viewModel.selectStop(it) },
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        onOpenSettings = { showSettings = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            consumerKeySet = state.consumerKeySet,
            onSave = { key ->
                viewModel.setConsumerKey(key)
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun StatusArea(state: BusUiState, onRetry: () -> Unit) {
    val needsKey = state.operator == Operator.TOKYU && !state.consumerKeySet
    Column(modifier = Modifier.fillMaxWidth()) {
        if (state.loading && !needsKey) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        val error = state.error
        if (error != null && !needsKey) {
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
        if (updated != null && !needsKey) {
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
internal fun KeyGuidanceCard(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ODPTトークンが必要です", style = MaterialTheme.typography.titleMedium)
            Text(
                "東急バスのデータを表示するには、ODPT(公共交通オープンデータセンター)のコンシューマキーを設定画面で入力してください。",
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onOpenSettings) { Text("設定を開く") }
        }
    }
}

@Composable
private fun SettingsDialog(
    consumerKeySet: Boolean,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("ODPTコンシューマキー(東急バス用)", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (consumerKeySet) "状態: 設定済み" else "状態: 未設定",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    singleLine = true,
                    label = { Text("コンシューマキー") },
                    placeholder = { Text(if (consumerKeySet) "新しいキーで上書き" else "キーを入力") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "入力したキーはこの端末内にのみ保存され、ODPTのAPIへのリクエスト以外には送信されません。都営バスはキーなしで利用できます。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
            Row {
                TextButton(
                    onClick = { onSave(null) },
                    enabled = consumerKeySet
                ) { Text("クリア") }
                TextButton(
                    onClick = { onSave(key.trim().ifBlank { null }) },
                    enabled = key.isNotBlank()
                ) { Text("保存") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("閉じる") }
        }
    )
}
