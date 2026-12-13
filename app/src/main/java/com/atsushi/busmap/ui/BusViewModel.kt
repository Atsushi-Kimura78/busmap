package com.atsushi.busmap.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.atsushi.busmap.data.ApproachingBus
import com.atsushi.busmap.data.BusRepository
import com.atsushi.busmap.data.BusStopPole
import com.atsushi.busmap.data.BusVehicle
import com.atsushi.busmap.data.Operator
import com.atsushi.busmap.data.RoutePattern
import com.atsushi.busmap.data.SettingsStore
import com.atsushi.busmap.data.computeApproaching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BusUiState(
    val operator: Operator = Operator.TOEI,
    val buses: List<BusVehicle> = emptyList(),
    val polesById: Map<String, BusStopPole> = emptyMap(),
    val patternsById: Map<String, RoutePattern> = emptyMap(),
    val loading: Boolean = false,
    val error: String? = null,
    val lastUpdatedEpochMs: Long? = null,
    val consumerKeySet: Boolean = false,
    val favoritePoleIds: List<String> = emptyList(),
    val selectedStopPoleId: String? = null,
    val approaching: List<ApproachingBus> = emptyList()
)

class BusViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BusRepository()
    private val settings = SettingsStore(application)

    private val _state = MutableStateFlow(
        BusUiState(
            operator = Operator.TOEI,
            consumerKeySet = settings.consumerKey != null,
            favoritePoleIds = settings.favoritePoleIds(Operator.TOEI)
        )
    )
    val state: StateFlow<BusUiState> = _state.asStateFlow()

    private var loopJob: Job? = null

    init {
        startLoop()
    }

    fun selectOperator(operator: Operator) {
        if (operator == _state.value.operator) return
        loopJob?.cancel()
        _state.update {
            it.copy(
                operator = operator,
                buses = emptyList(),
                polesById = emptyMap(),
                patternsById = emptyMap(),
                loading = false,
                error = null,
                lastUpdatedEpochMs = null,
                consumerKeySet = settings.consumerKey != null,
                favoritePoleIds = settings.favoritePoleIds(operator),
                selectedStopPoleId = null,
                approaching = emptyList()
            )
        }
        startLoop()
    }

    fun refresh() {
        startLoop()
    }

    fun setConsumerKey(key: String?) {
        settings.consumerKey = key
        val isSet = settings.consumerKey != null
        _state.update { it.copy(consumerKeySet = isSet, error = null) }
        if (_state.value.operator == Operator.TOKYU) {
            if (!isSet) {
                loopJob?.cancel()
                _state.update {
                    it.copy(
                        buses = emptyList(),
                        loading = false,
                        approaching = emptyList(),
                        lastUpdatedEpochMs = null
                    )
                }
            } else {
                startLoop()
            }
        }
    }

    fun toggleFavorite(poleId: String) {
        val operator = _state.value.operator
        val isFavorite = poleId in settings.favoritePoleIds(operator)
        settings.setFavorite(operator, poleId, !isFavorite)
        _state.update { it.copy(favoritePoleIds = settings.favoritePoleIds(operator)) }
    }

    fun selectStop(poleId: String?) {
        _state.update { current ->
            current.copy(
                selectedStopPoleId = poleId,
                approaching = approachingFor(poleId, current)
            )
        }
    }

    private fun approachingFor(poleId: String?, s: BusUiState): List<ApproachingBus> {
        if (poleId == null) return emptyList()
        return computeApproaching(poleId, s.buses, s.patternsById, s.polesById)
    }

    private fun startLoop() {
        loopJob?.cancel()
        val operator = _state.value.operator
        loopJob = viewModelScope.launch {
            while (true) {
                val proceed = loadOnce(operator)
                if (!proceed) return@launch
                delay(REFRESH_INTERVAL_MS)
            }
        }
    }

    /** Returns false if the loop should stop (e.g. API key required but missing). */
    private suspend fun loadOnce(operator: Operator): Boolean {
        val key: String? = if (operator == Operator.TOKYU) settings.consumerKey else null
        if (operator == Operator.TOKYU && key == null) {
            _state.update {
                if (it.operator != operator) it else it.copy(
                    buses = emptyList(),
                    loading = false,
                    error = null,
                    consumerKeySet = false,
                    approaching = emptyList(),
                    lastUpdatedEpochMs = null
                )
            }
            return false
        }

        _state.update { if (it.operator != operator) it else it.copy(loading = true, error = null) }

        if (_state.value.polesById.isEmpty()) {
            try {
                val (poles, patterns) = repository.loadStatic(operator, key)
                val polesMap = poles.associateBy { it.id }
                val patternsMap = patterns.associateBy { it.id }
                _state.update {
                    if (it.operator != operator) it else it.copy(
                        polesById = polesMap,
                        patternsById = patternsMap
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    if (it.operator != operator) it else it.copy(
                        loading = false,
                        error = "バス停・路線データの取得に失敗しました。通信状況を確認して再試行してください。"
                    )
                }
                return true
            }
        }

        try {
            val buses = repository.refreshBuses(operator, key)
            _state.update { current ->
                if (current.operator != operator) {
                    current
                } else {
                    val updated = current.copy(
                        buses = buses,
                        loading = false,
                        error = null,
                        lastUpdatedEpochMs = System.currentTimeMillis()
                    )
                    updated.copy(approaching = approachingFor(updated.selectedStopPoleId, updated))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                if (it.operator != operator) it else it.copy(
                    loading = false,
                    error = "バスの位置情報を取得できませんでした。通信状況やAPIキーを確認してください。"
                )
            }
        }
        return true
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 30_000L
    }
}
