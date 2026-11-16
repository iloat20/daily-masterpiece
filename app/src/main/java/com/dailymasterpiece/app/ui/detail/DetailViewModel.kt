package com.dailymasterpiece.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.data.repo.PoemSource
import com.dailymasterpiece.app.ui.theme.ThemeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class DetailUiState(
    val painting: Painting? = null,
    val poem: Poem? = null,
    val progress: Float? = null,
    val done: Boolean = false,
    /** True while the share card is being fetched and drawn. */
    val sharing: Boolean = false,
    /** Set once the JPEG exists; the screen launches the chooser and clears it. */
    val shareCard: File? = null,
    val shareFailed: Boolean = false
)

class DetailViewModel(
    private val paintings: PaintingSource,
    private val poems: PoemSource,
    private val share: ShareCardMaker,
    private val artwork: ArtworkRepository
) : ViewModel() {
    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state

    fun load(id: Int) = viewModelScope.launch {
        try {
            val p = paintings.byId(id) ?: return@launch
            // The verse is paired by index, the same rule the daily pick uses.
            val poem = runCatching { poems.byIndex(id) }.getOrNull()
            _state.value = DetailUiState(painting = p, poem = poem)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A corrupt/absent DB row must not crash the process; the screen
            // keeps its empty state instead of a hard close.
            android.util.Log.e("DetailViewModel", "load failed for $id", e)
        }
    }

    /**
     * The palette is passed in rather than read here: the card must be drawn in
     * the theme the reader is standing in, and the theme is UI state.
     */
    fun share(palette: ThemeColors) {
        val current = _state.value
        val painting = current.painting ?: return
        if (current.sharing) return
        _state.update { it.copy(sharing = true, shareFailed = false) }
        viewModelScope.launch {
            try {
                val file = share.compose(painting, current.poem, palette)
                _state.update { it.copy(sharing = false, shareCard = file) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("DetailViewModel", "share card failed for $painting.id", e)
                _state.update { it.copy(sharing = false, shareFailed = true) }
            }
        }
    }

    /** The chooser has been handed the file; do not launch it twice. */
    fun onShareLaunched() {
        _state.update { it.copy(shareCard = null) }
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
