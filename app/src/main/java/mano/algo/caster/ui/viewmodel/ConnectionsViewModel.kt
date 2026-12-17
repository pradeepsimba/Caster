package mano.algo.caster.ui.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.RemoteProtocol

data class ConnectionsUiState(
    val filterProto: RemoteProtocol? = null,
    val searchQuery: String = "",
    val editingProfile: ConnectionProfile? = null,
    val showEditor: Boolean = false,
    val defaultProtocol: RemoteProtocol = RemoteProtocol.SSH,
    val activeFileProfile: ConnectionProfile? = null,
)

/**
 * Lifecycle-scoped state holder for [mano.algo.caster.ui.ConnectionsScreen].
 */
class ConnectionsViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ConnectionsUiState())
    val ui: StateFlow<ConnectionsUiState> = _ui.asStateFlow()

    fun setFilterProto(proto: RemoteProtocol?) = _ui.update { it.copy(filterProto = proto) }
    fun setSearchQuery(q: String) = _ui.update { it.copy(searchQuery = q) }
    fun openNew(protocol: RemoteProtocol) = _ui.update {
        it.copy(defaultProtocol = protocol, editingProfile = null, showEditor = true)
    }
    fun openEdit(profile: ConnectionProfile) = _ui.update {
        it.copy(defaultProtocol = profile.protocol, editingProfile = profile, showEditor = true)
    }
    fun closeEditor() = _ui.update { it.copy(showEditor = false, editingProfile = null) }
    fun setActiveFileProfile(profile: ConnectionProfile?) = _ui.update { it.copy(activeFileProfile = profile) }
}
