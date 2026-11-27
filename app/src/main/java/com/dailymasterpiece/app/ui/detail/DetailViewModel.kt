package com.dailymasterpiece.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.download.CardSaver
import com.dailymasterpiece.app.data.download.cardFileName
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.FavoritesRepository
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.data.repo.PoemSource
import com.dailymasterpiece.app.ui.theme.ThemeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class DetailUiState(
    val painting: Painting? = null,
    val poem: Poem? = null,
    /** Whether this painting sits on the reader's own wall. */
    val saved: Boolean = false,
    /** Guards a double tap while the row is being written. */
    val togglingSave: Boolean = false,
    val progress: Float? = null,
    val done: Boolean = false,
    /** True while the share card is being fetched and drawn. */
    val sharing: Boolean = false,
    /** Set once the JPEG exists; the screen launches the chooser and clears it. */
    val shareCard: File? = null,
    val shareFailed: Boolean = false,
    /** True while the same card is being written into the gallery. */
    val savingCard: Boolean = false,
    val cardSaved: Boolean = false,
    val saveCardFailed: Boolean = false
)

class DetailViewModel(
    private val paintings: PaintingSource,
    private val poems: PoemSource,
    private val share: ShareCardMaker,
    private val cardSaver: CardSaver,
    private val artwork: ArtworkRepository,
    private val favorites: FavoritesRepository
) : ViewModel() {
    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state

    fun load(id: Int) = viewModelScope.launch {
        try {
            val p = paintings.byId(id) ?: return@launch
            // The verse is paired by index, the same rule the daily pick uses.
            val poem = runCatching { poems.byIndex(id) }.getOrNull()
            val saved = runCatching { favorites.isSaved(id) }.getOrDefault(false)
            _state.value = DetailUiState(painting = p, poem = poem, saved = saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A corrupt/absent DB row must not crash the process; the screen
            // keeps its empty state instead of a hard close.
            android.util.Log.e("DetailViewModel", "load failed for $id", e)
        }
    }

    /**
     * Heart on the artwork. The repository returns the new state instead of the
     * UI flipping an optimistic boolean, so a failed write simply leaves the
     * heart where it was and the reader sees the truth.
     */
    fun toggleSaved() {
        val current = _state.value
        val painting = current.painting ?: return
        if (current.togglingSave) return
        _state.update { it.copy(togglingSave = true) }
        viewModelScope.launch {
            try {
                val saved = favorites.toggle(painting.id)
                _state.update { it.copy(saved = saved, togglingSave = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("DetailViewModel", "toggle favorite failed for ${painting.id}", e)
                _state.update { it.copy(togglingSave = false) }
            }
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

    /**
     * Same sheet as the share card, written into `Pictures/每日一画/` instead of
     * handed to another app — the card is what the reader wants to keep, and
     * the original artwork already has its own download.
     */
    fun save(palette: ThemeColors) {
        val current = _state.value
        val painting = current.painting ?: return
        if (current.savingCard) return
        _state.update { it.copy(savingCard = true, cardSaved = false, saveCardFailed = false) }
        viewModelScope.launch {
            try {
                val file = share.compose(painting, current.poem, palette)
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                val result = cardSaver.saveJpeg(bytes, cardFileName(painting.title))
                _state.update {
                    it.copy(
                        savingCard = false,
                        cardSaved = result.isSuccess,
                        saveCardFailed = result.isFailure
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("DetailViewModel", "saving card failed for ${painting.id}", e)
                _state.update { it.copy(savingCard = false, saveCardFailed = true) }
            }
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
