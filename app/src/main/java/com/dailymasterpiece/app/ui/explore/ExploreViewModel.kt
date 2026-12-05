package com.dailymasterpiece.app.ui.explore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.Immutable
import com.dailymasterpiece.app.data.repo.ExploreFilter
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.SearchHistory
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
@Immutable
data class ExploreUiState( val items: List<ExploreItem> = emptyList(), val category: String = "全部", val query: String = "", val loading: Boolean = false, val browseLoading: Boolean = false, val loaded: Boolean = false,
    val source: String = ExploreRepository.SOURCE_CLEVELAND, val searching: Boolean = false, val degraded: Boolean = false, val recentSearches: List<String> = emptyList() )
sealed interface ExploreIntent {
    data class QueryChanged(val value: String) : ExploreIntent
    data class SourceSelected(val source: String) : ExploreIntent
    data class CategorySelected(val category: String) : ExploreIntent
    data class ApplyRequest(val source: String, val query: String, val category: String) : ExploreIntent
    data class RecentSearchPicked(val query: String) : ExploreIntent
    data object ClearQuery : ExploreIntent
    data object SubmitSearch : ExploreIntent
    data object ClearRecentSearches : ExploreIntent
    data object Refresh : ExploreIntent }
class ExploreViewModel(private val repo: ExploreRepository, private val history: SearchHistory? = null) : ViewModel() {
    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()
    @Volatile
    private var browse: List<ExploreItem> = emptyList()
    @Volatile
    private var results: List<ExploreItem> = emptyList()
    @Volatile
    private var browseLoading = false
    @Volatile
    private var searchLoading = false
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    @Volatile
    private var refreshSeq = 0
    @Volatile
    private var searchSeq = 0
    private val memory = object : LinkedHashMap<String, List<ExploreItem>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<ExploreItem>>?): Boolean =
            size > MEMORY_LIMIT }
    private fun cachedMemory(key: String): List<ExploreItem>? = synchronized(memory) { memory[key] }
    private fun putMemory(key: String, value: List<ExploreItem>) { synchronized(memory) { memory[key] = value } }
    private fun clearMemory() { synchronized(memory) { memory.clear() } }
    init {
        history?.let { source ->
            viewModelScope.launch {
                source.recentSearchesFlow.collect { recent ->
                    _state.update { it.copy(recentSearches = recent) } } } }
        viewModelScope.launch {
            val initial = _state.value.source
            val cached = try {
                repo.cached(repo.sourceKey(initial))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "cache read failed", e)
                emptyList() }
            if (_state.value.source != initial) return@launch
            if (cached.isNotEmpty()) {
                browse = cached
                _state.update { it.copy(loaded = true) }
                publishVisible()
            } else {
                loadBrowse() } } }
    fun onIntent(intent: ExploreIntent) { when (intent) {
        is ExploreIntent.QueryChanged -> updateQuery(intent.value, SEARCH_DEBOUNCE_MS)
        is ExploreIntent.SourceSelected -> selectSource(intent.source)
        is ExploreIntent.CategorySelected -> {
            _state.update { it.copy(category = intent.category) }
            publishVisible() }
        is ExploreIntent.ApplyRequest -> handleApplyRequest(intent.source, intent.query, intent.category)
        is ExploreIntent.RecentSearchPicked -> {
            updateQuery(intent.query, 0L)
            recordQuery(intent.query) }
        ExploreIntent.ClearQuery -> updateQuery("", 0L)
        ExploreIntent.SubmitSearch -> submitSearch()
        ExploreIntent.ClearRecentSearches -> clearRecentSearches()
        ExploreIntent.Refresh -> refresh() } }
    fun setQuery(q: String) = onIntent(ExploreIntent.QueryChanged(q))
    fun clearQuery() = onIntent(ExploreIntent.ClearQuery)
    fun setSource(s: String) = onIntent(ExploreIntent.SourceSelected(s))
    fun setCategory(c: String) = onIntent(ExploreIntent.CategorySelected(c))
    fun applyRequest(sourceKey: String, queryText: String, categoryName: String) = onIntent(ExploreIntent.ApplyRequest(sourceKey, queryText, categoryName))
    fun refresh() {
        clearMemory()
        if (_state.value.query.isBlank()) loadBrowse() else updateQuery(_state.value.query, 0L) }
    private fun handleApplyRequest(sourceKey: String, queryText: String, categoryName: String) {
        _state.update { it.copy(category = categoryName.ifBlank { "全部" }) }
        if (sourceKey.isNotBlank() && sourceKey != _state.value.source) selectSource(sourceKey, searchQuery = false)
        updateQuery(queryText.trim(), 0L)
        recordQuery(queryText) }
    private fun submitSearch() {
        val query = _state.value.query
        if (query.isBlank()) return
        recordQuery(query)
        // IME 的「搜索」应该立即发请求，而不是继续等 QueryChanged 的 350ms 防抖。
        updateQuery(query, 0L) }
    private fun recordQuery(raw: String) {
        val source = history ?: return
        val query = raw.trim()
        if (query.isEmpty()) return
        viewModelScope.launch {
            try {
                source.recordSearch(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "search history write failed", e) } } }
    private fun clearRecentSearches() {
        val source = history ?: return
        viewModelScope.launch {
            try {
                source.clearRecentSearches()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "search history clear failed", e) } } }
    private fun updateQuery(raw: String, debounceMs: Long) {
        val trimmed = raw.trim()
        val previous = _state.value.query
        _state.update { it.copy(query = raw) }
        if (previous.trim() != trimmed) {
            results = emptyList()
            _state.update { it.copy(items = emptyList()) } }
        searchJob?.cancel()
        val seq = ++searchSeq
        if (trimmed.isEmpty()) {
            searchLoading = false
            _state.update { it.copy(degraded = false) }
            updateFlags()
            publishVisible()
            return }
        _state.update { it.copy(degraded = false) }
        val key = repo.searchAllKey(trimmed)
        cachedMemory(key)?.let { cached ->
            results = cached
            searchLoading = false
            _state.update { it.copy(loaded = true) }
            updateFlags()
            publishVisible()
            return }
        searchLoading = true
        updateFlags()
        searchJob = viewModelScope.launch(Dispatchers.Default) {
            var local: List<ExploreItem> = emptyList()
            try {
                local = try {
                    repo.localSearch(trimmed, ExploreRepository.LOCAL_SEARCH_LIMIT)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "local search failed for $trimmed", e)
                    emptyList() }
                if (seq == searchSeq && _state.value.query.trim() == trimmed) {
                    results = local
                    _state.update { it.copy(loaded = true) }
                    publishVisible() }
                if (debounceMs > 0) delay(debounceMs)
                var latest: List<ExploreItem> = emptyList()
                var latestDegraded = false
                repo.searchAll(trimmed).collect { res ->
                    latest = res.items
                    latestDegraded = res.degraded
                    if (seq == searchSeq && _state.value.query.trim() == trimmed) {
                        results = if (res.items.isEmpty()) local else (local + res.items).distinctBy { it.id }
                        _state.update { it.copy(degraded = res.degraded) }
                        publishVisible() } }
                if (seq == searchSeq && _state.value.query.trim() == trimmed && latest.isNotEmpty() && !latestDegraded) {
                    putMemory(key, (local + latest).distinctBy { it.id }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "search failed for $trimmed", e)
                if (seq == searchSeq && _state.value.query.trim() == trimmed) _state.update { it.copy(degraded = true) }
            } finally {
                if (seq == searchSeq) {
                    searchLoading = false
                    _state.update { it.copy(loaded = true) }
                    updateFlags()
                    publishVisible() } } } }
    private fun loadBrowse() {
        browseJob?.cancel()
        val src = _state.value.source
        val seq = ++refreshSeq
        browseLoading = true
        updateFlags()
        browseJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val res = repo.browse(src)
                if (seq == refreshSeq && _state.value.source == src) {
                    browse = res.items
                    if (_state.value.query.isBlank()) _state.update { it.copy(degraded = res.degraded) }
                    publishVisible() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "browse failed for $src", e)
                if (seq == refreshSeq && _state.value.query.isBlank()) _state.update { it.copy(degraded = true) }
            } finally {
                if (seq == refreshSeq) {
                    browseLoading = false
                    _state.update { it.copy(loaded = true) }
                    updateFlags()
                    publishVisible() } } } }
    private fun selectSource(target: String, searchQuery: Boolean = true) {
        if (_state.value.source == target) return
        _state.update { it.copy(source = target) }
        browse = emptyList()
        results = emptyList()
        _state.update { it.copy(items = emptyList(), degraded = false) }
        refreshSeq++
        searchJob?.cancel()
        searchSeq++
        searchLoading = false
        loadBrowse()
        val q = _state.value.query
        if (q.isNotBlank() && searchQuery) {
            updateQuery(q, 0L)
        } else {
            updateFlags()
            publishVisible() } }
    private fun publishVisible() {
        _state.update { s ->
            val visible = if (s.query.isBlank()) ExploreFilter.apply(browse, s.category, "") else results
            if (visible != s.items) s.copy(items = visible) else s } }
    private fun updateFlags() {
        _state.update { s -> s.copy( loading = browseLoading || searchLoading, browseLoading = browseLoading, searching = s.query.isNotBlank() && searchLoading
        ) } }
    companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
        private const val MEMORY_LIMIT = 16
        private const val TAG = "ExploreViewModel" } }
