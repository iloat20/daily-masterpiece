package com.dailymasterpiece.app.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.repo.ExploreFilter
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val loaded: Boolean = false,
    val source: String = ExploreRepository.SOURCE_CLEVELAND,
    val searching: Boolean = false,
    val degraded: Boolean = false
)

private data class ExploreMeta(
    val loading: Boolean,
    val loaded: Boolean,
    val source: String,
    val degraded: Boolean
)

class ExploreViewModel(private val repo: ExploreRepository) : ViewModel() {
    private val all = MutableStateFlow<List<ExploreItem>>(emptyList())
    private val results = MutableStateFlow<List<ExploreItem>>(emptyList())
    private val category = MutableStateFlow("全部")
    private val query = MutableStateFlow("")
    private val flags = MutableStateFlow(false to false) // loading to loaded
    private val source = MutableStateFlow(ExploreRepository.SOURCE_CLEVELAND)
    private val degraded = MutableStateFlow(false)
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var refreshSeq = 0
    // Session-level memo: repeat searches are instant even before Room is hit.
    // Bounded LRU — a long browsing session used to keep every keyword's 40
    // items alive until the (long-lived) nav entry was popped.
    private val memory = object : LinkedHashMap<String, List<ExploreItem>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<ExploreItem>>?): Boolean =
            size > MEMORY_LIMIT
    }

    val state: StateFlow<ExploreUiState> = combine(
        all,
        results,
        category,
        query,
        combine(flags, source, degraded) { f, s, d -> ExploreMeta(f.first, f.second, s, d) }
    ) { browse, found, cat, q, meta ->
        val visible = if (q.isBlank()) ExploreFilter.apply(browse, cat, q) else found
        ExploreUiState(
            items = visible,
            category = cat,
            query = q,
            loading = meta.loading,
            loaded = meta.loaded,
            source = meta.source,
            searching = q.isNotBlank() && meta.loading,
            degraded = meta.degraded
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExploreUiState())

    init {
        // Cache-first: show the last browse result instantly.
        viewModelScope.launch {
            // A detail-page link can switch the wing before this cache read
            // returns; without the guard the previous wing's items land under
            // the new wing's name.
            val initial = source.value
            val cached = try {
                repo.cached(repo.sourceKey(initial))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "cache read failed", e)
                emptyList()
            }
            if (source.value != initial) return@launch
            if (cached.isNotEmpty()) {
                all.value = cached
                flags.value = false to true
            } else {
                loadBrowse()
            }
        }
    }

    private fun loadBrowse() {
        browseJob?.cancel()
        val src = source.value
        val seq = ++refreshSeq
        flags.value = true to flags.value.second
        browseJob = viewModelScope.launch {
            try {
                val res = repo.browse(src)
                if (seq == refreshSeq && source.value == src) {
                    // Keep the browse pool warm even when a linked query is
                    // showing: clearing the search should not land on an empty grid.
                    all.value = res.items
                    if (query.value.isBlank()) degraded.value = res.degraded
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "browse failed for $src", e)
                if (seq == refreshSeq && query.value.isBlank()) degraded.value = true
            } finally {
                if (seq == refreshSeq) flags.value = false to true
            }
        }
    }

    /** Debounced online search; results are cached per source+keyword. */
    fun setQuery(q: String) = enqueueQuery(q, SEARCH_DEBOUNCE_MS)

    /**
     * Jumps to a wing with a pre-filled search, as a detail-page label does.
     *
     * There is no debounce: the query did not come from typing, so waiting
     * 350ms before showing anything would just look broken.
     */
    fun applyRequest(sourceKey: String, queryText: String, categoryName: String) {
        category.value = categoryName.ifBlank { "全部" }
        if (sourceKey.isNotBlank() && sourceKey != source.value) {
            source.value = sourceKey
            all.value = emptyList()
            results.value = emptyList()
            degraded.value = false
            refreshSeq++
            loadBrowse()
        }
        enqueueQuery(queryText.trim(), 0L)
    }

    private fun enqueueQuery(q: String, debounceMs: Long) {
        query.value = q
        searchJob?.cancel()
        if (q.isBlank()) {
            results.value = emptyList()
            degraded.value = false
            return
        }
        val key = repo.sourceKey(source.value, q)
        memory[key]?.let {
            results.value = it
            degraded.value = false
            flags.value = false to true
            return
        }
        val src = source.value
        searchJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            flags.value = true to flags.value.second
            try {
                val res = repo.search(src, q)
                if (query.value.trim() == q.trim() && source.value == src) {
                    results.value = res.items
                    degraded.value = res.degraded
                    if (res.items.isNotEmpty() && !res.degraded) memory[key] = res.items
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "search failed for $q", e)
                if (query.value.trim() == q.trim()) degraded.value = true
            } finally {
                if (query.value.trim() == q.trim()) flags.value = false to true
            }
        }
    }

    fun clearQuery() = setQuery("")

    fun refresh() {
        memory.clear()
        if (query.value.isBlank()) loadBrowse() else setQuery(query.value)
    }

    fun setSource(s: String) {
        if (source.value == s) return
        source.value = s
        results.value = emptyList()
        degraded.value = false
        refreshSeq++
        // Re-run whatever the user was doing against the new source.
        if (query.value.isBlank()) {
            all.value = emptyList()
            loadBrowse()
        } else {
            val q = query.value
            query.value = ""
            setQuery(q)
        }
    }

    fun setCategory(c: String) { category.value = c }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
        private const val MEMORY_LIMIT = 16
        private const val TAG = "ExploreViewModel"
    }
}
