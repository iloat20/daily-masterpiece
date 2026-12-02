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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExploreUiState(
    val items: List<ExploreItem> = emptyList(),
    val category: String = "全部",
    val query: String = "",
    val loading: Boolean = false,
    /** Browse-only loading: pull-to-refresh must not spin for a search. */
    val browseLoading: Boolean = false,
    val loaded: Boolean = false,
    val source: String = ExploreRepository.SOURCE_CLEVELAND,
    val searching: Boolean = false,
    val degraded: Boolean = false
)

private data class ExploreMeta(
    val loading: Boolean,
    val browseLoading: Boolean,
    val loaded: Boolean,
    val source: String,
    val degraded: Boolean
)

class ExploreViewModel(private val repo: ExploreRepository) : ViewModel() {
    private val all = MutableStateFlow<List<ExploreItem>>(emptyList())
    private val results = MutableStateFlow<List<ExploreItem>>(emptyList())
    private val category = MutableStateFlow("全部")
    private val query = MutableStateFlow("")
    // Browse and search load independently: one shared "loading" bit used to be
    // cleared by whichever job finished first, so a search in flight could flash
    // "没有找到" or leave the spinner stuck after the query was cleared.
    private val browseLoading = MutableStateFlow(false)
    private val searchLoading = MutableStateFlow(false)
    private val loaded = MutableStateFlow(false)
    private val source = MutableStateFlow(ExploreRepository.SOURCE_CLEVELAND)
    private val degraded = MutableStateFlow(false)
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var refreshSeq = 0
    private var searchSeq = 0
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
        combine(browseLoading, searchLoading, source, degraded, loaded) { b, s, src, d, l ->
            ExploreMeta(loading = b || s, browseLoading = b, loaded = l, source = src, degraded = d)
        }
    ) { browse, found, cat, q, meta ->
        val visible = if (q.isBlank()) ExploreFilter.apply(browse, cat, q) else found
        ExploreUiState(
            items = visible,
            category = cat,
            query = q,
            loading = meta.loading,
            browseLoading = meta.browseLoading,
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
                loaded.value = true
            } else {
                loadBrowse()
            }
        }
    }

    private fun loadBrowse() {
        browseJob?.cancel()
        val src = source.value
        val seq = ++refreshSeq
        browseLoading.value = true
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
                if (seq == refreshSeq) {
                    browseLoading.value = false
                    loaded.value = true
                }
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
        if (sourceKey.isNotBlank() && sourceKey != source.value) switchWing(sourceKey)
        enqueueQuery(queryText.trim(), 0L)
    }

    private fun enqueueQuery(raw: String, debounceMs: Long) {
        val q = raw
        val previous = query.value
        query.value = q
        // Keep the wall honest while the next results are loading: showing the
        // previous keyword's works under the new keyword is a search bug even
        // for the 350ms debounce window.
        if (previous.trim() != q.trim()) results.value = emptyList()
        searchJob?.cancel()
        val seq = ++searchSeq
        if (q.isBlank()) {
            results.value = emptyList()
            degraded.value = false
            searchLoading.value = false
            return
        }
        degraded.value = false
        val key = repo.searchAllKey(q)
        memory[key]?.let {
            results.value = it
            searchLoading.value = false
            loaded.value = true
            return
        }
        searchLoading.value = true
        searchJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            var latest: List<ExploreItem> = emptyList()
            var latestDegraded = false
            try {
                // Search is deliberately source-independent: the query means
                // "look in every museum", not "look only in the chip I happen
                // to have selected". The flow paints each hall as it answers,
                // so the local indexes do not wait for the Met fan-out.
                repo.searchAll(q).collect { res ->
                    latest = res.items
                    latestDegraded = res.degraded
                    if (seq == searchSeq && query.value.trim() == q.trim()) {
                        results.value = res.items
                        degraded.value = res.degraded
                    }
                }
                if (seq == searchSeq && query.value.trim() == q.trim() &&
                    latest.isNotEmpty() && !latestDegraded
                ) {
                    memory[key] = latest
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "search failed for $q", e)
                if (seq == searchSeq && query.value.trim() == q.trim()) degraded.value = true
            } finally {
                if (seq == searchSeq) {
                    searchLoading.value = false
                    loaded.value = true
                }
            }
        }
    }

    fun clearQuery() = setQuery("")

    fun refresh() {
        memory.clear()
        // "重新检索" is an explicit retry, not typing: no debounce.
        if (query.value.isBlank()) loadBrowse() else enqueueQuery(query.value, 0L)
    }

    fun setSource(s: String) {
        if (source.value == s) return
        switchWing(s)
        // Re-run whatever the user was doing against the new source.
        val q = query.value
        if (q.isNotBlank()) {
            enqueueQuery(q, 0L)
        } else {
            searchJob?.cancel()
            searchLoading.value = false
        }
    }

    /**
     * Every wing switch clears the old hall and warms the new one, even while a
     * search is showing. The old code skipped the browse load in that case and
     * kept the previous museum's pool in memory — clearing the search then
     * revealed Cleveland works under a Getty / V&A chip.
     */
    private fun switchWing(target: String) {
        source.value = target
        results.value = emptyList()
        degraded.value = false
        all.value = emptyList()
        refreshSeq++
        loadBrowse()
    }

    fun setCategory(c: String) { category.value = c }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
        private const val MEMORY_LIMIT = 16
        private const val TAG = "ExploreViewModel"
    }
}
