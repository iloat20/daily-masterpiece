package com.dailymasterpiece.app.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.FavoriteItem
import com.dailymasterpiece.app.data.repo.FavoritesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

data class DayCell(
    val epochDay: Long,
    val dayNum: Int,
    val weekday: String,
    val paintingId: Int,
    val title: String,
    val artist: String,
    val issue: Int,
    val commonsUrl: String
)

data class TimelineUiState(
    val days: List<DayCell> = emptyList(),
    val read: Set<Long> = emptySet(),
    val loading: Boolean = true,
    val error: String? = null
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TimelineViewModel(
    private val repo: DailyRepository,
    favorites: FavoritesRepository
) : ViewModel() {
    private val retry = MutableStateFlow(0)

    /**
     * Live rather than part of [state]: unfavouriting on a detail page must
     * empty the strip at the top without the reader pulling a refresh, and
     * that page lives on another tab's backstack.
     */
    val saved: StateFlow<List<FavoriteItem>> = favorites.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // A retry counter rather than a one-shot flow: a failed load must be
    // repeatable from the UI instead of leaving an empty screen forever.
    val state: StateFlow<TimelineUiState> = retry
        .flatMapLatest {
            flow {
                val next = try {
                    build()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    TimelineUiState(loading = false, error = e.message ?: "载入失败")
                }
                emit(next)
            }.flowOn(Dispatchers.Default)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TimelineUiState())

    private suspend fun build(): TimelineUiState {
        if (!repo.hasData()) return TimelineUiState(loading = false)
        val today = repo.todayEpochDay()
        val read = repo.history().map { it.epochDay }.toSet()
        val cells = (0..29).map { off ->
            val day = today - off
            val pick = repo.pickFor(day)
            val d = LocalDate.ofEpochDay(day)
            DayCell(
                day, d.dayOfMonth,
                d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA),
                pick.painting.id, pick.painting.title, pick.painting.artist, pick.issue,
                pick.painting.commonsUrl
            )
        }
        return TimelineUiState(cells, read, loading = false)
    }

    fun refresh() { retry.value++ }
}
