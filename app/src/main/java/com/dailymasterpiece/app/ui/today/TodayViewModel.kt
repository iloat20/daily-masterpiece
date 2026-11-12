package com.dailymasterpiece.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    val canForward: Boolean = false
)

class TodayViewModel(private val repo: DailyRepository) : ViewModel() {
    private val offset = MutableStateFlow(0L)

    val state: StateFlow<TodayUiState> = offset.map { off ->
        val day = repo.todayEpochDay() + off
        val d = LocalDate.ofEpochDay(day)
        val label = "${d.year}年${d.monthValue}月${d.dayOfMonth}日 " +
            d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
        if (!repo.hasData()) {
            TodayUiState(day, 1, null, null, label, off < 0)
        } else {
            val pick = repo.pickFor(day)
            TodayUiState(day, pick.issue, pick.painting, pick.poem, label, off < 0)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState())

    fun shiftDay(delta: Int) { offset.value = (offset.value + delta).coerceIn(-364, 0) }

    fun resetToday() { offset.value = 0 }

    fun jumpTo(epochDay: Long) {
        offset.value = (epochDay - repo.todayEpochDay()).coerceIn(-364, 0)
    }

    fun markViewed() = viewModelScope.launch {
        val s = state.value
        s.painting?.let { repo.markViewed(s.epochDay, it.id) }
    }
}
