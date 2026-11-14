package com.dailymasterpiece.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.data.repo.PoemSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class DetailUiState(
    val painting: Painting? = null,
    val poem: Poem? = null,
    val progress: Float? = null,
    val done: Boolean = false
)

class DetailViewModel(
    private val paintings: PaintingSource,
    private val poems: PoemSource,
    private val artwork: ArtworkRepository
) : ViewModel() {
    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state

    fun load(id: Int) = viewModelScope.launch {
        try {
            val p = paintings.byId(id) ?: return@launch
            _state.value = DetailUiState(painting = p, poem = poems.byIndex(p.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A corrupt/absent DB row must not crash the process; the screen
            // keeps its empty state instead of a hard close.
            android.util.Log.e("DetailViewModel", "load failed for $id", e)
        }
    }

    fun download(id: Int) = viewModelScope.launch {
        _state.value = _state.value.copy(progress = 0f)
        artwork.download(id) { pct -> _state.value = _state.value.copy(progress = pct) }
            .onSuccess { _state.value = _state.value.copy(progress = null, done = true) }
            .onFailure { e ->
                if (e is CancellationException) throw e
                _state.value = _state.value.copy(progress = null, done = false)
            }
    }
}
