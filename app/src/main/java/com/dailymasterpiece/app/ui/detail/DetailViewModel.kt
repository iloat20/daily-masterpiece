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
import com.dailymasterpiece.app.runCatchingCancellable
import com.dailymasterpiece.app.ui.theme.ThemeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
data class DetailUiState( val painting: Painting? = null, val poem: Poem? = null, val saved: Boolean = false, val togglingSave: Boolean = false, val progress: Float? = null, val done: Boolean = false,
    val sharing: Boolean = false, val shareCard: File? = null, val shareFailed: Boolean = false, val shareNoTarget: Boolean = false, val shareLaunchFailed: Boolean = false, val savingCard: Boolean = false, val cardSaved: Boolean = false, val saveCardFailed: Boolean = false,
    val downloadFailed: Boolean = false, val loaded: Boolean = false )
class DetailViewModel( private val paintings: PaintingSource, private val poems: PoemSource, private val share: ShareCardMaker, private val cardSaver: CardSaver, private val artwork: ArtworkRepository,
    private val favorites: FavoritesRepository
) : ViewModel() {
    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state
    fun load(id: Int) = viewModelScope.launch {
        // 换了一件作品就整块清空：否则切日时会先闪一下上一张画。
        if (_state.value.painting?.id != id) _state.value = DetailUiState()
        try {
            val p = paintings.byId(id)
            if (p == null) {
                _state.value = DetailUiState(loaded = true)
                return@launch }
            val poem = runCatchingCancellable { poems.byIndex(id) }.getOrNull()
            val saved = runCatchingCancellable { favorites.isSaved(id) }.getOrDefault(false)
            _state.value = DetailUiState(painting = p, poem = poem, saved = saved, loaded = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("DetailViewModel", "load failed for $id", e)
            _state.value = _state.value.copy(loaded = true) } }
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
                _state.update { it.copy(togglingSave = false) } } } }
    fun share(palette: ThemeColors) {
        val current = _state.value
        val painting = current.painting ?: return
        if (current.sharing) return
        _state.update { it.copy(sharing = true, shareFailed = false, shareNoTarget = false, shareLaunchFailed = false) }
        viewModelScope.launch {
            try {
                val file = share.compose(painting, current.poem, palette)
                _state.update { it.copy(sharing = false, shareCard = file) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("DetailViewModel", "share card failed for $painting.id", e)
                _state.update { it.copy(sharing = false, shareFailed = true) } } } }
    fun onShareLaunched() {
        _state.update { it.copy(shareCard = null) } }
    /** 分享 chooser 拉起失败：先复位待分享卡片（不卡在「制卡中」），再按失败类型留下可见提示。 */
    fun onShareLaunchFailed(noTarget: Boolean) {
        onShareLaunched()
        _state.update { it.copy(shareNoTarget = noTarget, shareLaunchFailed = !noTarget) } }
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
                    it.copy( savingCard = false, cardSaved = result.isSuccess, saveCardFailed = result.isFailure
                    ) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("DetailViewModel", "saving card failed for ${painting.id}", e)
                _state.update { it.copy(savingCard = false, saveCardFailed = true) } } } }
    fun download(id: Int) = viewModelScope.launch {
        _state.value = _state.value.copy(progress = 0f, downloadFailed = false)
        artwork.download(id) { pct -> _state.value = _state.value.copy(progress = pct) }
            .onSuccess { _state.value = _state.value.copy(progress = null, done = true, downloadFailed = false) }
            .onFailure { e ->
                if (e is CancellationException) throw e
                _state.value = _state.value.copy(progress = null, done = false, downloadFailed = true) } } }
