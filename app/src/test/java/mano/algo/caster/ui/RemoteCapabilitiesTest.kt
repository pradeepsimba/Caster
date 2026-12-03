package mano.algo.caster.ui

import mano.algo.caster.tv.TvInput
import mano.algo.caster.tv.TvRemote
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCapabilitiesTest {
    @Test
    fun fireTvOnlyExposesSupportedFeatures() {
        val caps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.10", TvRemote.Link.FireTv),
            volume = TvRemote.VolumeState.Off,
        )

        assertFalse(caps.power)
        assertFalse(caps.inputs)
        assertFalse(caps.inputKey)
        assertFalse(caps.apps)
        assertFalse(caps.voice)
        assertFalse(caps.channels)
        assertFalse(caps.guide)
        assertFalse(caps.numpad)
        assertFalse(caps.volumeButtons)

        assertTrue(caps.dpad)
        assertTrue(caps.back)
        assertTrue(caps.home)
        assertTrue(caps.playPause)
        assertTrue(caps.seekButtons)
        assertTrue(caps.keyboard)
        assertTrue(caps.trackpad)
    }

    @Test
    fun androidTvExposesVoiceAppsAndTvKeysWithoutFakeInputs() {
        val caps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.20", TvRemote.Link.AndroidTv),
            volume = TvRemote.VolumeState.Off,
            activeTvInput = TvInput("tv", "Live TV", TvInput.InputKind.LIVE_TV, connected = true),
            isNonMediaApp = true,
        )

        assertTrue(caps.power)
        assertTrue(caps.voice)
        assertTrue(caps.apps)
        assertTrue(caps.volumeButtons)
        assertTrue(caps.dpad)
        assertTrue(caps.playPause)
        assertTrue(caps.seekButtons)
        assertTrue(caps.keyboard)
        assertTrue(caps.channels)
        assertTrue(caps.guide)
        assertTrue(caps.numpad)
        assertTrue(caps.inputKey)

        assertFalse(caps.inputs)
    }

    @Test
    fun adbExposesControlAndTvKeysWithoutVoiceOrFakeInputs() {
        val caps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.21", TvRemote.Link.Adb),
            volume = TvRemote.VolumeState.Off,
        )

        assertTrue(caps.power)
        assertTrue(caps.apps)
        assertTrue(caps.volumeButtons)
        assertTrue(caps.channels)
        assertTrue(caps.guide)
        assertTrue(caps.numpad)
        assertTrue(caps.inputKey)
        assertFalse(caps.voice)
        assertFalse(caps.inputs)
    }

    @Test
    fun lgTvSupportsInputsBroadcastModeAndHidesVoice() {
        val caps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.30", TvRemote.Link.Lg),
            volume = TvRemote.VolumeState.Off,
            activeTvInput = TvInput("tv", "Live TV", TvInput.InputKind.LIVE_TV, connected = true),
        )

        assertTrue(caps.power)
        assertTrue(caps.inputs)
        assertTrue(caps.channels)
        assertTrue(caps.guide)
        assertTrue(caps.numpad)
        assertFalse(caps.dpad)
        assertFalse(caps.voice)
    }

    @Test
    fun lgTvHidesMediaAndTvButtonsInitiallyAndOnHomeOrHdmi() {
        val initialCaps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.30", TvRemote.Link.Lg),
            volume = TvRemote.VolumeState.Off,
            hasKnownForegroundApp = false,
        )
        assertFalse(initialCaps.playPause)
        assertFalse(initialCaps.seekButtons)
        assertFalse(initialCaps.channels)
        assertFalse(initialCaps.guide)
        assertFalse(initialCaps.numpad)
        assertTrue(initialCaps.dpad)
        assertTrue(initialCaps.apps)

        val homeCaps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.30", TvRemote.Link.Lg),
            volume = TvRemote.VolumeState.Off,
            isNonMediaApp = true,
            hasKnownForegroundApp = true,
        )
        assertFalse(homeCaps.playPause)
        assertFalse(homeCaps.seekButtons)
        assertFalse(homeCaps.channels)
        assertFalse(homeCaps.guide)
        assertFalse(homeCaps.numpad)

        val hdmiCaps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.30", TvRemote.Link.Lg),
            volume = TvRemote.VolumeState.Off,
            activeTvInput = TvInput("HDMI_1", "HDMI 1", TvInput.InputKind.HDMI, connected = true),
            hasKnownForegroundApp = true,
        )
        assertFalse(hdmiCaps.playPause)
        assertFalse(hdmiCaps.seekButtons)
        assertFalse(hdmiCaps.channels)
        assertFalse(hdmiCaps.guide)
        assertFalse(hdmiCaps.numpad)
        assertTrue(hdmiCaps.dpad)

        val mediaAppCaps = capabilitiesFor(
            target = RemoteTarget.Tv("192.168.1.30", TvRemote.Link.Lg),
            volume = TvRemote.VolumeState.Off,
            isNonMediaApp = false,
            hasKnownForegroundApp = true,
        )
        assertTrue(mediaAppCaps.playPause)
        assertTrue(mediaAppCaps.seekButtons)
        assertFalse(mediaAppCaps.channels)
        assertFalse(mediaAppCaps.guide)
        assertFalse(mediaAppCaps.numpad)
    }
}
