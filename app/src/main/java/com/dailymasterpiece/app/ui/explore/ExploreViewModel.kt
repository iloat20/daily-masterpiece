package com.dailymasterpiece.app.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.repo.ExploreFilter
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExploreUiState(
    val items: List<ExploreItem> = emptyList(),
    val category: String = "全部",
    val query: String = "",
    val loading: Boolean = false,
    val loaded: Boolean = false
)

class ExploreViewModel(private val repo: ExploreRepository) : ViewModel() {
    private val all = MutableStateFlow<List<ExploreItem>>(emptyList())
    private val category = MutableStateFlow("全部")
    private val query = MutableStateFlow("")
    private val flags = MutableStateFlow(false to false) // loading to loaded

    val state: StateFlow<ExploreUiState> =
        combine(all, category, query, flags) { items, cat, q, ld ->
            ExploreUiState(ExploreFilter.apply(items, cat, q), cat, q, ld.first, ld.second)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExploreUiState())

    init {
        // Cache-first: show previously loaded paintings instantly, only hit the
        // network when there is nothing cached. Avoids a reload on every visit.
        viewModelScope.launch {
            val cached = repo.cached()
            if (cached.isNotEmpty()) {
                all.value = cached
                flags.value = false to true
            } else {
                refresh()
            }
        }
    }

    fun refresh() = viewModelScope.launch {
        flags.value = true to flags.value.second
        val items = repo.refresh()
        all.value = items
        flags.value = false to true
    }

    fun setCategory(c: String) { category.value = c }
    fun setQuery(q: String) { query.value = q }
}
