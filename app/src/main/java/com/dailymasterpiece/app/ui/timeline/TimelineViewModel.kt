package com.dailymasterpiece.app.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.repo.DailyRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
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

data class TimelineUiState(val days: List<DayCell> = emptyList(), val read: Set<Long> = emptySet())

class TimelineViewModel(private val repo: DailyRepository) : ViewModel() {
    val state: StateFlow<TimelineUiState> = flow {
        if (!repo.hasData()) {
            emit(TimelineUiState())
            return@flow
        }
        val today = repo.todayEpochDay()
        val read = repo.history().map { it.epochDay }.toSet()
        val cells = (0..6).map { off ->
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
        emit(TimelineUiState(cells, read))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TimelineUiState())
}
