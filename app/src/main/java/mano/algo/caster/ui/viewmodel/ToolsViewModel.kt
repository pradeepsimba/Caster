package mano.algo.caster.ui.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import mano.algo.caster.remote.LanHost

data class ToolsUiState(
    val streamUrl: String = "",
    val streamTitle: String = "",
    val hostQuery: String = "",
    val showProbeBox: Boolean = false,
    val probeHostInput: String = "",
    val probePortInput: String = "22",
    val qrText: String = "",
    val showAddScene: Boolean = false,
    val sceneName: String = "",
    val sceneWolMac: String = "",
    val sceneTvIp: String = "",
    val sceneWebhook: String = "",
    val pendingSaveHost: LanHost? = null,
)

/**
 * Lifecycle-scoped state holder for [mano.algo.caster.ui.ToolsScreen].
 */
class ToolsViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ToolsUiState())
    val ui: StateFlow<ToolsUiState> = _ui.asStateFlow()

    fun setStreamUrl(v: String) = _ui.update { it.copy(streamUrl = v) }
    fun setStreamTitle(v: String) = _ui.update { it.copy(streamTitle = v) }
    fun setHostQuery(v: String) = _ui.update { it.copy(hostQuery = v) }
    fun toggleProbeBox() = _ui.update { it.copy(showProbeBox = !it.showProbeBox) }
    fun setProbeHostInput(v: String) = _ui.update { it.copy(probeHostInput = v) }
    fun setProbePortInput(v: String) = _ui.update { it.copy(probePortInput = v) }
    fun setQrText(v: String) = _ui.update { it.copy(qrText = v) }
    fun toggleAddScene() = _ui.update { it.copy(showAddScene = !it.showAddScene) }
    fun setSceneName(v: String) = _ui.update { it.copy(sceneName = v) }
    fun setSceneWolMac(v: String) = _ui.update { it.copy(sceneWolMac = v) }
    fun setSceneTvIp(v: String) = _ui.update { it.copy(sceneTvIp = v) }
    fun setSceneWebhook(v: String) = _ui.update { it.copy(sceneWebhook = v) }
    fun resetSceneForm() = _ui.update {
        it.copy(showAddScene = false, sceneName = "", sceneWolMac = "", sceneTvIp = "", sceneWebhook = "")
    }
    fun setPendingSaveHost(host: LanHost?) = _ui.update { it.copy(pendingSaveHost = host) }
}
