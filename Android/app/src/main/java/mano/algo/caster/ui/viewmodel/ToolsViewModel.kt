package mano.algo.caster.ui.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ToolsUiState(
    val selectedTool: String? = null,
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val lastQrData: String? = null,
    val lastQrAutoOpened: Boolean = false,
)

/**
 * Lifecycle-scoped state holder for [mano.algo.caster.ui.ToolsScreen].
 */
class ToolsViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ToolsUiState())
    val ui: StateFlow<ToolsUiState> = _ui.asStateFlow()

    fun selectTool(toolId: String?) = _ui.update { it.copy(selectedTool = toolId) }
    fun setBusy(busy: Boolean) = _ui.update { it.copy(busy = busy) }
    fun setStatus(message: String?) = _ui.update { it.copy(statusMessage = message) }
    fun clearStatus() = _ui.update { it.copy(statusMessage = null) }
    fun setLastQr(raw: String, autoOpened: Boolean) =
        _ui.update { it.copy(lastQrData = raw, lastQrAutoOpened = autoOpened) }
    fun clearLastQr() = _ui.update { it.copy(lastQrData = null, lastQrAutoOpened = false) }
}
