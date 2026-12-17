package mano.algo.caster.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class PcMediaItem(
    val kind: String,
    val name: String,
    val path: String,
    val sizeBytes: Long,
)

data class PcRemoteUiState(
    val presentationMode: Boolean = false,
    val dragLocked: Boolean = false,
    val confirmPowerAction: String? = null,
    val pcMediaLoading: Boolean = false,
    val pcMediaItems: List<PcMediaItem> = emptyList(),
    val pcMediaError: String? = null,
)

/**
 * Lifecycle-scoped state holder for [mano.algo.caster.ui.PcTouchpadScreen] and PC-to-Phone media browsing.
 */
class PcRemoteViewModel : ViewModel() {
    private val _ui = MutableStateFlow(PcRemoteUiState())
    val ui: StateFlow<PcRemoteUiState> = _ui.asStateFlow()

    fun togglePresentationMode() = _ui.update { it.copy(presentationMode = !it.presentationMode) }
    fun setDragLocked(locked: Boolean) = _ui.update { it.copy(dragLocked = locked) }
    fun askPowerAction(action: String?) = _ui.update { it.copy(confirmPowerAction = action) }

    fun loadPcMedia(pcHost: String, pcPort: Int, authKey: String) {
        if (pcHost.isBlank() || pcPort <= 0) return
        _ui.update { it.copy(pcMediaLoading = true, pcMediaError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = URL("http://$pcHost:$pcPort/pc-media/list")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 2500
                conn.readTimeout = 4000
                conn.setRequestProperty("X-Caster-Key", authKey)
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val arr = JSONObject(body).optJSONArray("items")
                val list = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            add(
                                PcMediaItem(
                                    kind = o.optString("kind", "v"),
                                    name = o.optString("name"),
                                    path = o.optString("path"),
                                    sizeBytes = o.optLong("size", 0L),
                                ),
                            )
                        }
                    }
                }
                _ui.update { it.copy(pcMediaLoading = false, pcMediaItems = list) }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(pcMediaLoading = false, pcMediaError = e.message ?: "Unable to reach PC media server")
                }
            }
        }
    }
}
