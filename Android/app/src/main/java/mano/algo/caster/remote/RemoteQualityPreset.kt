package mano.algo.caster.remote

/**
 * Simple quality presets shared across remote desktop (RDP/VNC) and PC screen streaming.
 */
enum class RemoteQualityPreset(
    val label: String,
    val maxWidth: Int,
    val quality: Int,
    val targetFps: Int,
) {
    DATA_SAVER("Light", maxWidth = 640, quality = 40, targetFps = 8),
    BALANCED("Balanced", maxWidth = 854, quality = 55, targetFps = 12),
    CRISP("Sharp", maxWidth = 1280, quality = 75, targetFps = 18),
}
