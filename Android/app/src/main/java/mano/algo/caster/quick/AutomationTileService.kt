package mano.algo.caster.quick

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import mano.algo.caster.server.AutomationStore

/**
 * Quick Settings tile that runs the top saved [AutomationStore] scene (e.g., "Movie Night") in 1 tap.
 */
class AutomationTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        AutomationStore.ensureLoaded(this)
        val first = AutomationStore.scenes.value.firstOrNull()
        qsTile?.apply {
            state = if (first != null) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            label = first?.name ?: "Run Scene"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        AutomationStore.ensureLoaded(this)
        val first = AutomationStore.scenes.value.firstOrNull() ?: return
        scope.launch {
            val summary = AutomationStore.run(this@AutomationTileService, first)
            Toast.makeText(this@AutomationTileService, "${first.name}: $summary", Toast.LENGTH_SHORT).show()
        }
    }
}
