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

data class TodayUiState(
    val epochDay: Long = 0,
    val issue: Int = 1,
    val painting: Painting? = null,
    val poem: Poem? = null,
    val hasData: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    /**
     * The day "today" was on when this state was built. The 今日 page may be
     * showing an archived day (timeline revisit); only when [epochDay] equals
     * this one is the painting on the wall also the painting of the day.
     */
    val todayEpoch: Long = 0
)

class TodayViewModel(private val repo: DailyRepository) : ViewModel() {
    /**
     * A day picked from the timeline, together with the day it was picked on.
     *
     * The old model kept a relative offset, which drifted: leaving the app on
     * the timeline's "yesterday" entry meant the Today page showed *that*
     * painting again the next morning — the offset was still -1, but -1 now
     * pointed at yesterday, not the day the reader had chosen. An absolute
     * day plus the day it was chosen on both keeps the selection stable while
     * it is in use and returns the Today page to today when the date rolls
     * over, so the first entry of a new day is never an archived painting.
     */
    private data class Selection(val epochDay: Long, val chosenOn: Long)

    private val selection = MutableStateFlow<Selection?>(null)
    private val refreshTick = MutableStateFlow(0)
    // Fallback for an app kept in the background across midnight: ON_RESUME
    // forwarding from NavHost entries is not guaranteed on every device.
    private val dayTicks = flow {
        while (true) {
            emit(Unit)
            delay(60_000L)
        }
    }

    val state: StateFlow<TodayUiState> = combine(selection, refreshTick, dayTicks) { sel, _, _ -> sel }
        .map { sel ->
            // Catch per emission, not with Flow.catch: a terminal catch would
            // end the stream and leave the screen stuck on "loading" forever,
            // with no tick left to trigger retry().
            try {
                val today = repo.todayEpochDay()
                val day = sel?.takeIf { it.chosenOn == today }?.epochDay
                    ?.coerceIn(today - MAX_LOOKBACK_DAYS, today)
                    ?: today
                if (!repo.hasData()) {
                    TodayUiState(day, 1, null, null, hasData = false, loading = false, todayEpoch = today)
                } else {
                    val pick = repo.pickFor(day)
                    TodayUiState(
                        day, pick.issue, pick.painting, pick.poem,
                        hasData = true, loading = false, todayEpoch = today
                    )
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
     * URLs of the days adjacent to the one being viewed.
     *
     * Jumping in from the timeline used to pay a full network round-trip per
     * tap; warming these into Coil's cache turns the next jump into a decode.
     * Only adjacent days are fetched, and only inside the archive window.
     */
    val prefetchUrls: StateFlow<List<String>> = state
        .map { it.epochDay }
        .distinctUntilChanged()
        .map { day ->
            val today = repo.todayEpochDay()
            buildList {
                if (day - 1 >= today - MAX_LOOKBACK_DAYS) add(day - 1)
                if (day < today) add(day + 1)
            }.mapNotNull { neighbour ->
                runCatching { repo.pickFor(neighbour).painting.commonsUrl }.getOrNull()
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Re-runs the failed load without restarting the (still live) tick flow. */
    fun retry() { refreshTick.value++ }

    fun resetToday() {
        selection.value = null
        refreshTick.value++
    }

    fun jumpTo(epochDay: Long) {
        val today = repo.todayEpochDay()
        selection.value = Selection(epochDay.coerceIn(today - MAX_LOOKBACK_DAYS, today), today)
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

    private companion object {
        /** The timeline shows 30 days; the archive window stays at a full year. */
        const val MAX_LOOKBACK_DAYS = 364L
    }
}
