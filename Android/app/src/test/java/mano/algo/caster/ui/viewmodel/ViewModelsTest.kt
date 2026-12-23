package mano.algo.caster.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewModelsTest {
    @Test
    fun pcRemoteViewModelUpdatesState() {
        val vm = PcRemoteViewModel()
        assertFalse(vm.ui.value.presentationMode)
        vm.togglePresentationMode()
        assertTrue(vm.ui.value.presentationMode)

        vm.setDragLocked(true)
        assertTrue(vm.ui.value.dragLocked)

        vm.askPowerAction("shutdown")
        assertEquals("shutdown", vm.ui.value.confirmPowerAction)
        vm.askPowerAction(null)
        assertNull(vm.ui.value.confirmPowerAction)
    }

    @Test
    fun connectionsViewModelUpdatesState() {
        val vm = ConnectionsViewModel()
        vm.setSearchQuery("nas")
        assertEquals("nas", vm.ui.value.searchQuery)

        vm.setProtocolFilter("SSH")
        assertEquals("SSH", vm.ui.value.activeProtocolFilter)
        vm.setProtocolFilter(null)
        assertNull(vm.ui.value.activeProtocolFilter)

        vm.setShowAddDialog(true)
        assertTrue(vm.ui.value.showAddDialog)

        vm.askDelete("conn-1")
        assertEquals("conn-1", vm.ui.value.confirmDeleteId)
    }

    @Test
    fun toolsViewModelUpdatesState() {
        val vm = ToolsViewModel()
        vm.selectTool("lan_scanner")
        assertEquals("lan_scanner", vm.ui.value.selectedTool)

        vm.setBusy(true)
        assertTrue(vm.ui.value.busy)

        vm.setStatus("Scanning...")
        assertEquals("Scanning...", vm.ui.value.statusMessage)
        vm.clearStatus()
        assertNull(vm.ui.value.statusMessage)

        vm.setLastQr("https://example.com", autoOpened = true)
        assertEquals("https://example.com", vm.ui.value.lastQrData)
        assertTrue(vm.ui.value.lastQrAutoOpened)
        vm.clearLastQr()
        assertNull(vm.ui.value.lastQrData)
        assertFalse(vm.ui.value.lastQrAutoOpened)
    }
}
