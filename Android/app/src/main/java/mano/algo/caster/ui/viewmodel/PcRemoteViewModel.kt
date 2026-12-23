package mano.algo.caster.ui.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PcRemoteUiState(
    val presentationMode: Boolean = false,
    val dragLocked: Boolean = false,
    val confirmPowerAction: String? = null,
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

}
