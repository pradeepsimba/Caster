package mano.algo.caster.ui.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ConnectionsUiState(
    val searchQuery: String = "",
    val activeProtocolFilter: String? = null,
    val showAddDialog: Boolean = false,
    val confirmDeleteId: String? = null,
)

/**
 * Lifecycle-scoped state holder for [mano.algo.caster.ui.ConnectionsScreen].
 */
class ConnectionsViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ConnectionsUiState())
    val ui: StateFlow<ConnectionsUiState> = _ui.asStateFlow()

    fun setSearchQuery(query: String) = _ui.update { it.copy(searchQuery = query) }
    fun setProtocolFilter(protocol: String?) = _ui.update { it.copy(activeProtocolFilter = protocol) }
    fun setShowAddDialog(show: Boolean) = _ui.update { it.copy(showAddDialog = show) }
    fun askDelete(connectionId: String?) = _ui.update { it.copy(confirmDeleteId = connectionId) }
}
