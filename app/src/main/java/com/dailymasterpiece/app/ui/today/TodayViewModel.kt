package com.dailymasterpiece.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

data class TodayUiState(
    val epochDay: Long = 0,
    val issue: Int = 1,
    val painting: Painting? = null,
    val poem: Poem? = null,
    val dateLabel: String = "",
    val canForward: Boolean = false,
    val hasData: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null
)

class TodayViewModel(private val repo: DailyRepository) : ViewModel() {
    private val offset = MutableStateFlow(0L)
    // todayEpochDay() is a plain function: without a tick, an app left open
    // across midnight kept showing yesterday, and resetToday() was a no-op
    // because StateFlow deduplicates offset.value = 0.
    private val refreshTick = MutableStateFlow(0)
    // Fallback for an app kept in the background across midnight: ON_RESUME
    // forwarding from NavHost entries is not guaranteed on every device.
    private val dayTicks = flow {
        while (true) {
            emit(Unit)
            delay(60_000L)
        }
    }

    val state: StateFlow<TodayUiState> = combine(offset, refreshTick, dayTicks) { off, _, _ -> off }
        .map { off ->
            // Catch per emission, not with Flow.catch: a terminal catch would
            // end the stream and leave the screen stuck on "loading" forever,
            // with no tick left to trigger retry().
            try {
                val day = repo.todayEpochDay() + off
                val d = LocalDate.ofEpochDay(day)
                val label = "${d.year}年${d.monthValue}月${d.dayOfMonth}日 " +
                    d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
                if (!repo.hasData()) {
                    TodayUiState(day, 1, null, null, label, off < 0, hasData = false, loading = false)
                } else {
                    val pick = repo.pickFor(day)
                    TodayUiState(day, pick.issue, pick.painting, pick.poem, label, off < 0, hasData = true, loading = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TodayUiState(loading = false, error = e.message ?: "载入失败")
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState())

    /**
     * URLs of the days the user can walk to next.
     *
     * Stepping through the archive used to pay a full network round-trip per
     * tap; warming these into Coil's cache turns the second ‹ into a decode.
     * Only adjacent days are fetched, and only backwards-excursion targets the
     * UI actually allows.
     */
    val prefetchUrls: StateFlow<List<String>> = state
        .map { it.epochDay }
        .distinctUntilChanged()
        .map { day ->
            val today = repo.todayEpochDay()
            buildList {
                if (day - 1 >= today - 364) add(day - 1)
                if (day < today) add(day + 1)
            }.mapNotNull { neighbour ->
                runCatching { repo.pickFor(neighbour).painting.commonsUrl }.getOrNull()
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Re-runs the failed load without restarting the (still live) tick flow. */
    fun retry() { refreshTick.value++ }

    fun shiftDay(delta: Int) { offset.value = (offset.value + delta).coerceIn(-364, 0) }

    fun resetToday() {
        offset.value = 0
        refreshTick.value++
    }

    fun jumpTo(epochDay: Long) {
        offset.value = (epochDay - repo.todayEpochDay()).coerceIn(-364, 0)
    }

    /** Called on ON_RESUME so returning to the app re-evaluates "today". */
    fun onResume() { refreshTick.value++ }

    fun markViewed() = viewModelScope.launch {
        try {
            val s = state.value
            s.painting?.let { repo.markViewed(s.epochDay, it.id) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A history write is not worth crashing the app over.
            android.util.Log.w("TodayViewModel", "markViewed failed", e)
        }
    }
}
