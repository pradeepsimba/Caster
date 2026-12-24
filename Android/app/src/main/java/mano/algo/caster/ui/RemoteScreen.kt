package mano.algo.caster.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mano.algo.caster.cast.CastController
import mano.algo.caster.server.PairingManager
import mano.algo.caster.server.RemoteControl
import mano.algo.caster.server.RemoteState
import mano.algo.caster.server.ShareSettings
import mano.algo.caster.tv.InstalledTvApp
import mano.algo.caster.tv.TvInput
import mano.algo.caster.tv.TvKey
import mano.algo.caster.tv.TvRemote
import mano.algo.caster.tv.WakeOnLan
import mano.algo.caster.ui.theme.Indigo40
import mano.algo.caster.ui.theme.LiveGreen
import mano.algo.caster.ui.theme.WebDavCyan
import java.util.Locale

// ---- Custom Icons matching the reference remote aesthetic ----------------------------------------

val RemoteIcon: ImageVector by lazy {
    ImageVector.Builder("Remote", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M15,9H9c-0.55,0 -1,0.45 -1,1v12c0,0.55 0.45,1 1,1h6c0.55,0 1,-0.45 1,-1V10c0,-0.55 -0.45,-1 -1,-1z" +
                    "M12,15c-0.83,0 -1.5,-0.67 -1.5,-1.5S11.17,12 12,12s1.5,0.67 1.5,1.5S12.83,15 12,15z" +
                    "M7.05,6.05l1.41,1.41C9.37,6.56 10.62,6 12,6s2.63,0.56 3.54,1.46l1.41,-1.41C15.68,4.78 13.93,4 12,4S8.32,4.78 7.05,6.05z" +
                    "M12,0C8.96,0 6.21,1.23 4.22,3.22l1.41,1.41C7.26,3.01 9.51,2 12,2s4.74,1.01 6.36,2.64l1.41,-1.41C17.79,1.23 15.04,0 12,0z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

val SkipPreviousIcon: ImageVector by lazy {
    ImageVector.Builder("SkipPrevious", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M6,6H8V18H6V6ZM9.5,12L18,18V6L9.5,12Z"), fill = SolidColor(Color.Black))
    }.build()
}

val SkipNextIcon: ImageVector by lazy {
    ImageVector.Builder("SkipNext", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M6,18L14.5,12L6,6V18ZM16,6V18H18V6H16Z"), fill = SolidColor(Color.Black))
    }.build()
}

val PauseIcon: ImageVector by lazy {
    ImageVector.Builder("Pause", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M6,19h4V5H6v14zm8,-14v14h4V5h-4z"), fill = SolidColor(Color.Black))
    }.build()
}

private val PowerIcon: ImageVector by lazy {
    ImageVector.Builder("Power", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M13,3h-2v10h2V3zm4.83,2.17l-1.42,1.42C17.99,7.86 19,9.81 19,12c0,3.87 -3.13,7 -7,7s-7,-3.13 -7,-7c0,-2.19 1.01,-4.14 2.58,-5.42L6.17,5.17C4.23,6.82 3,9.26 3,12c0,4.97 4.03,9 9,9s9,-4.03 9,-9c0,-2.74 -1.23,-5.18 -3.17,-6.83z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val InputPlugIcon: ImageVector by lazy {
    ImageVector.Builder("InputPlug", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M16,7V3h-2v4h-4V3H8v4h-1c-1.1,0 -2,0.9 -2,2v5.5L8.5,18v3h7v-3L19,14.5V9c0,-1.1 -0.9,-2 -2,-2h-1z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val ChevronDownIcon: ImageVector by lazy {
    ImageVector.Builder("ChevronDown", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M7.41,8.59L12,13.17l4.59,-4.58L18,10l-6,6 -6,-6 1.41,-1.41z"), fill = SolidColor(Color.Black))
    }.build()
}

private val GuideListIcon: ImageVector by lazy {
    ImageVector.Builder("GuideList", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M4,8h4v2H4V8zm6,0h10v2H10V8zm-6,6h4v2H4v-2zm6,0h10v2H10v-2z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val PlayPauseIcon: ImageVector by lazy {
    ImageVector.Builder("PlayPause", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M4,18l8.5,-6L4,6v12zm9,-12v12h2V6h-2zm4,0v12h2V6h-2z"), fill = SolidColor(Color.Black))
    }.build()
}

private val RewindIcon: ImageVector by lazy {
    ImageVector.Builder("Rewind", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M11,18V6l-8.5,6 8.5,6zm0.5,-6l8.5,6V6l-8.5,6z"), fill = SolidColor(Color.Black))
    }.build()
}

private val FastForwardIcon: ImageVector by lazy {
    ImageVector.Builder("FastForward", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M4,18l8.5,-6L4,6v12zm9,-12v12l8.5,-6L13,6z"), fill = SolidColor(Color.Black))
    }.build()
}

private val VolumeOffIcon: ImageVector by lazy {
    ImageVector.Builder("VolumeOff", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v2.21l2.45,2.45c0.03,-0.2 0.05,-0.41 0.05,-0.63zm2.5,0c0,0.94 -0.2,1.82 -0.54,2.64l1.51,1.51C20.63,14.91 21,13.5 21,12c0,-4.28 -2.99,-7.86 -7,-8.77v2.06c2.89,0.86 5,3.54 5,6.71zM4.27,3L3,4.27 7.73,9H3v6h4l5,5v-6.73l4.25,4.25c-0.67,0.52 -1.42,0.93 -2.25,1.18v2.06c1.38,-0.31 2.63,-0.95 3.69,-1.81L19.73,21 21,19.73l-9,-9L4.27,3zM12,4L9.91,6.09 12,8.18V4z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val VolumeUpIcon: ImageVector by lazy {
    ImageVector.Builder("VolumeUp", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M3,9v6h4l5,5V4L7,9H3zm13.5,3c0,-1.77 -1.02,-3.29 -2.5,-4.03v8.05c1.48,-0.73 2.5,-2.25 2.5,-4.02zM14,3.23v2.06c2.89,0.86 5,3.54 5,6.71s-2.11,5.85 -5,6.71v2.06c4.01,-0.91 7,-4.49 7,-8.77s-2.99,-7.86 -7,-8.77z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val UndoBackIcon: ImageVector by lazy {
    ImageVector.Builder("UndoBack", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val HomeOutlineIcon: ImageVector by lazy {
    ImageVector.Builder("HomeOutline", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M12,5.69l5,4.5V18h-2v-6H9v6H7v-7.81l5,-4.5M12,3L2,12h3v8h6v-6h2v6h6v-8h3L12,3z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val AssistantLoopIcon: ImageVector by lazy {
    ImageVector.Builder("AssistantLoop", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M18.6,6.62c-1.44,0 -2.8,0.56 -3.77,1.53L12,10.66 10.48,12h0.01L7.8,14.39c-0.64,0.64 -1.49,0.99 -2.4,0.99 -1.87,0 -3.39,-1.51 -3.39,-3.38S3.53,8.62 5.4,8.62c0.91,0 1.76,0.35 2.44,1.03l1.13,1 1.51,-1.34L9.22,8.2C8.2,7.18 6.84,6.62 5.4,6.62 2.42,6.62 0,9.04 0,12s2.42,5.38 5.4,5.38c1.44,0 2.8,-0.56 3.77,-1.53l2.83,-2.5 0.01,-0.01L13.52,12h-0.01l2.69,-2.39c0.64,-0.64 1.49,-0.99 2.4,-0.99 1.87,0 3.39,1.51 3.39,3.38s-1.52,3.38 -3.39,3.38c-0.9,0 -1.76,-0.35 -2.44,-1.03l-1.14,-1.01 -1.51,1.34 1.27,1.12c1.02,1.01 2.37,1.57 3.82,1.57 2.98,0 5.4,-2.41 5.4,-5.38s-2.42,-5.37 -5.4,-5.37z",
            ),
            fill = Brush.linearGradient(
                listOf(Color(0xFF4F8DFF), Color(0xFFA855F7), Color(0xFFEC4899)),
            ),
        )
    }.build()
}

private val DpadIcon: ImageVector by lazy {
    ImageVector.Builder("Dpad", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M15,7.5V2H9v5.5l3,3 3,-3zM7.5,9H2v6h5.5l3,-3 -3,-3zM9,16.5V22h6v-5.5l-3,-3 -3,3zM16.5,9l-3,3 3,3H22V9h-5.5z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val TouchpadIcon: ImageVector by lazy {
    ImageVector.Builder("Touchpad", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M9,11.24V7.5C9,6.12 10.12,5 11.5,5S14,6.12 14,7.5v3.74c1.21,-0.81 2,-2.18 2,-3.74C16,5.01 13.99,3 11.5,3S7,5.01 7,7.5c0,1.56 0.79,2.93 2,3.74zm9.84,4.63l-4.54,-2.26c-0.17,-0.07 -0.35,-0.11 -0.54,-0.11H13v-6c0,-0.83 -0.67,-1.5 -1.5,-1.5S10,6.67 10,7.5v10.74l-3.43,-0.72c-0.08,-0.01 -0.15,-0.03 -0.24,-0.03 -0.31,0 -0.59,0.13 -0.79,0.33l-0.79,0.8 4.94,4.94c0.27,0.27 0.65,0.44 1.06,0.44h6.79c0.75,0 1.33,-0.55 1.44,-1.28l0.75,-5.27c0.01,-0.07 0.02,-0.14 0.02,-0.2 0,-0.62 -0.38,-1.16 -0.91,-1.38z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val LiveTvIcon: ImageVector by lazy {
    ImageVector.Builder("LiveTv", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M21,3H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h5v2h8v-2h5c1.1,0 1.99,-0.9 1.99,-2L23,5c0,-1.1 -0.9,-2 -2,-2zm0,14H3V5h18v12z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val SetTopBoxIcon: ImageVector by lazy {
    ImageVector.Builder("SetTopBox", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M20,8H4c-1.1,0 -2,0.9 -2,2v4c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2v-4c0,-1.1 -0.9,-2 -2,-2zm0,6H4v-4h16v4zM6,11h6v2H6v-2zm8,0h2v2h-2v-2zm3,0h1v2h-1v-2z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val HdmiPortIcon: ImageVector by lazy {
    ImageVector.Builder("HdmiPort", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M18,7H6C4.9,7 4,7.9 4,9v4l2,3h12l2,-3V9C20,7.9 19.1,7 18,7zM18,12.3l-1.2,1.7H7.2L6,12.3V9h12V12.3zM8,10.5h8v1.5H8V10.5z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val WebGlobeIcon: ImageVector by lazy {
    ImageVector.Builder("WebGlobe", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zm-1,17.93c-3.95,-0.49 -7,-3.85 -7,-7.93 0,-0.62 0.08,-1.21 0.21,-1.79L9,15v1c0,1.1 0.9,2 2,2v1.93zm6.9,-2.54c-0.26,-0.81 -1,-1.39 -1.9,-1.39h-1v-3c0,-0.55 -0.45,-1 -1,-1H8v-2h2c0.55,0 1,-0.45 1,-1V7h2c1.1,0 2,-0.9 2,-2v-0.41c2.93,1.19 5,4.06 5,7.41 0,2.08 -0.8,3.97 -2.1,5.39z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val StopSquareIcon: ImageVector by lazy {
    ImageVector.Builder("StopSquare", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = addPathNodes("M6,6h12v12H6z"), fill = SolidColor(Color.Black))
    }.build()
}

private val FullscreenIcon: ImageVector by lazy {
    ImageVector.Builder("Fullscreen", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M7,14H5v5h5v-2H7v-3zm-2,-4h2V7h3V5H5v5zm12,7h-3v2h5v-5h-2v3zM14,5v2h3v3h2V5h-5z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

private val PlaylistIcon: ImageVector by lazy {
    ImageVector.Builder("Playlist", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M3,10h11v2H3v-2zm0,-4h11v2H3V6zm0,8h7v2H3v-2zm13,-1v8l6,-4 -6,-4z"),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

// ---- Remote Semantic Accents (surface & content colors come from MaterialTheme.colorScheme) ------

private val RemotePowerRed = Color(0xFFE03A3A)

// ---- State & Capabilities ------------------------------------------------------------------------

private enum class LowerMode { DPAD, TOUCHPAD, NUMPAD }

private enum class UpperPage { TV, MEDIA, APPS, EXTRA }

internal sealed interface RemoteTarget {
    val id: String
    val label: String
    val subtitle: String

    data class Tv(val host: String, val link: TvRemote.Link) : RemoteTarget {
        override val id: String = "tv"
        override val label: String = when (link) {
            TvRemote.Link.FireTv -> "Fire TV"
            TvRemote.Link.AndroidTv -> "Android TV"
            TvRemote.Link.Samsung -> "Samsung TV"
            TvRemote.Link.Lg -> "LG TV"
            TvRemote.Link.Adb -> "Android TV"
        }
        override val subtitle: String = host
    }

    data class Cast(val state: CastController.State) : RemoteTarget {
        override val id: String = "cast"
        override val label: String = state.device ?: "Chromecast"
        override val subtitle: String
            get() {
                val kind = when (state.kind) {
                    "i" -> "Slide"
                    "a" -> "Track"
                    else -> "Video"
                }
                return if (state.totalCount > 1) "$kind ${state.currentIndex + 1} of ${state.totalCount}" else "Casting $kind"
            }
    }

    data class Web(val remote: RemoteState) : RemoteTarget {
        override val id: String = "web:${remote.deviceId}"
        override val label: String = remote.deviceLabel
        override val subtitle: String = when {
            remote.title.isBlank() -> "Browsing index page"
            remote.playing -> "Playing on screen"
            else -> "Paused on screen"
        }
    }
}

internal data class RemoteCapabilities(
    val power: Boolean = false,
    val dpad: Boolean = false,
    val back: Boolean = false,
    val home: Boolean = false,
    val playPause: Boolean = false,
    val seekButtons: Boolean = false,
    val prev: Boolean = false,
    val next: Boolean = false,
    val stop: Boolean = false,
    val seekBar: Boolean = false,
    val subtitles: Boolean = false,
    val volumeButtons: Boolean = false,
    val volumeSlider: Boolean = false,
    val volumeSetup: Boolean = false,
    val channels: Boolean = false,
    val guide: Boolean = false,
    val numpad: Boolean = false,
    val inputs: Boolean = false,
    val inputKey: Boolean = false,
    val trackpad: Boolean = false,
    val voice: Boolean = false,
    val keyboard: Boolean = false,
    val apps: Boolean = false,
)

private fun isNonMediaAppId(appId: String?): Boolean {
    val id = appId?.lowercase() ?: return false
    if (id in NON_MEDIA_APP_IDS) return true
    return "appstore" in id ||
        ("store" in id && "media" !in id) ||
        "settings" in id ||
        id.startsWith("com.webos.app.hdmi") ||
        id.startsWith("com.webos.app.av") ||
        id.startsWith("com.webos.app.external")
}

private val NON_MEDIA_APP_IDS = setOf(
    "com.webos.app.home",
    "com.webos.app.launcher",
    "com.palm.launcher",
    "com.webos.app.homeconnect",
    "com.webos.app.discovery", // LG Content Store / Apps
    "com.webos.app.appstore",
    "com.android.vending",
    "com.palm.app.settings",
    "com.webos.app.settings",
    "com.webos.app.notificationcenter",
    "com.webos.app.softwareupdate",
    "com.webos.app.firstuse",
    "com.webos.app.connectionwizard",
    "com.webos.app.accessibility",
    "com.webos.app.screensaver",
    "com.webos.app.camera",
    "com.webos.app.voice",
    "com.webos.app.inputcommon",
)

internal fun capabilitiesFor(
    target: RemoteTarget?,
    volume: TvRemote.VolumeState,
    activeTvInput: TvInput? = null,
    isNonMediaApp: Boolean = false,
    hasKnownForegroundApp: Boolean = true,
): RemoteCapabilities = when (target) {
    is RemoteTarget.Tv -> {
        val isFireTv = target.link == TvRemote.Link.FireTv
        val isLg = target.link == TvRemote.Link.Lg
        val hasTvInputs = isLg || target.link == TvRemote.Link.Samsung
        val volReady = !isFireTv || volume is TvRemote.VolumeState.Ready
        // When the TV is on a Set-top Box (DTH), Cable TV, or Live TV input, hide D-pad, touchpad,
        // and the Media tab (pause/seek) and focus on channel + numpad + guide controls.
        val isBroadcast = hasTvInputs && (activeTvInput?.kind == TvInput.InputKind.STB || activeTvInput?.kind == TvInput.InputKind.LIVE_TV)
        val isExternalInput = isLg && activeTvInput != null && !isBroadcast
        // On LG, hide media playback buttons while on Home/Launcher/Settings/HDMI or before the initial foreground app is reported.
        val hideMediaControls = isLg && !isBroadcast && (isNonMediaApp || isExternalInput || !hasKnownForegroundApp)
        val showTvKeys = if (hasTvInputs) isBroadcast else !isFireTv
        RemoteCapabilities(
            power = TvRemote.supportsKey(target.link, TvKey.POWER),
            dpad = !isBroadcast,
            back = true,
            home = true,
            playPause = !isBroadcast && !hideMediaControls,
            seekButtons = !isBroadcast && !hideMediaControls,
            volumeButtons = volReady,
            volumeSetup = !volReady && TvRemote.adbSupported,
            channels = showTvKeys,
            guide = showTvKeys,
            numpad = showTvKeys,
            inputs = hasTvInputs,
            inputKey = !isFireTv && !isLg,
            trackpad = !isBroadcast,
            voice = target.link == TvRemote.Link.AndroidTv,
            keyboard = !isBroadcast,
            apps = !isFireTv,
        )
    }
    is RemoteTarget.Web -> {
        val hasVideo = target.remote.title.isNotBlank()
        RemoteCapabilities(
            dpad = !hasVideo,
            back = hasVideo,
            playPause = hasVideo,
            seekButtons = hasVideo,
            seekBar = hasVideo && target.remote.durationSec > 0,
            subtitles = hasVideo,
            volumeButtons = hasVideo && target.remote.volume >= 0,
            volumeSlider = hasVideo && target.remote.volume >= 0,
        )
    }
    is RemoteTarget.Cast -> RemoteCapabilities(
        playPause = true,
        seekButtons = true,
        prev = true,
        next = true,
        stop = true,
        volumeButtons = true,
        volumeSlider = false,
    )
    null -> RemoteCapabilities()
}

private fun formatClock(sec: Int): String =
    if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec % 3600 / 60, sec % 60)
    else "%d:%02d".format(sec / 60, sec % 60)

/**
 * Unified adaptive remote UI for TV (Fire TV, Android TV, Samsung, LG, ADB), Chromecast, and Web Screens.
 * Features and pages are limited dynamically based on what the connected device supports.
 */
@Composable
fun RemoteScreen(
    state: TvRemote.State,
    savedHost: String,
    found: List<TvRemote.FoundDevice>,
    saved: List<TvRemote.SavedTv>,
    scanning: Boolean,
    shareUrl: String?,
    remotes: List<RemoteState> = emptyList(),
    onRemote: (String, String) -> Unit = { _, _ -> },
    onWake: (address: String, mac: String?) -> Unit,
    onForget: (String) -> Unit,
    onConnect: (String) -> Unit,
    onConnectAdb: (String) -> Unit,
    onSubmitPin: (String) -> Unit,
    onDisconnect: () -> Unit,
    onScan: () -> Unit,
    onOpenBrowser: () -> Unit,
    volume: TvRemote.VolumeState,
    onEnableVolume: () -> Unit,
    onKey: (code: Int, repeating: Boolean) -> Unit,
    onTyped: (old: String, new: String) -> Unit,
    onOpenCaster: (String) -> Unit,
    voiceError: String?,
    onVoiceStart: () -> Boolean,
    onVoiceEnd: () -> Unit,
    modeSwitcher: (@Composable () -> Unit)? = null,
    onOverlayOpenChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val castState by CastController.state.collectAsStateWithLifecycle()
    val tvInputs by TvRemote.inputs.collectAsStateWithLifecycle()
    val activeTvInputId by TvRemote.activeInputId.collectAsStateWithLifecycle()
    val foregroundAppId by TvRemote.foregroundAppId.collectAsStateWithLifecycle()
    val tvKeyboard by TvRemote.tvKeyboard.collectAsStateWithLifecycle()
    val installedApps by TvRemote.installedApps.collectAsStateWithLifecycle()
    val hasCustomAppOrder by TvRemote.hasCustomAppOrder.collectAsStateWithLifecycle()

    val now = System.currentTimeMillis()
    val liveRemotes = remotes
        .filter { now - it.reportedAt < RemoteControl.FRESH_MS * 2 }
        .sortedWith(compareBy({ it.deviceLabel.lowercase() }, { it.deviceId }))

    val targets = buildList {
        if (castState.device != null && !castState.connecting) add(RemoteTarget.Cast(castState))
        liveRemotes.forEach { add(RemoteTarget.Web(it)) }
        if (state is TvRemote.State.Connected) add(RemoteTarget.Tv(state.host, state.link))
    }

    var selectedTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var seenTargetIds by remember { mutableStateOf(emptySet<String>()) }

    // Keep the Inputs list stable and stay on the last-connected (or manually selected) remote
    val targetIds = targets.map { it.id }
    LaunchedEffect(targetIds) {
        val newlyConnected = targets.firstOrNull { it.id !in seenTargetIds }
        if (newlyConnected != null) {
            selectedTargetId = newlyConnected.id
        } else if (selectedTargetId == null || targets.none { it.id == selectedTargetId }) {
            selectedTargetId = targets.lastOrNull()?.id
        }
        seenTargetIds = targetIds.toSet()
    }

    val activeTarget = targets.firstOrNull { it.id == selectedTargetId } ?: targets.lastOrNull()
    val activeTvInput = if (activeTarget is RemoteTarget.Tv) tvInputs.firstOrNull { it.id == activeTvInputId } else null
    val isNonMediaApp = activeTarget is RemoteTarget.Tv && isNonMediaAppId(foregroundAppId)
    val caps = capabilitiesFor(
        target = activeTarget,
        volume = volume,
        activeTvInput = activeTvInput,
        isNonMediaApp = isNonMediaApp,
        hasKnownForegroundApp = foregroundAppId != null,
    )

    var lowerMode by rememberSaveable { mutableStateOf(LowerMode.DPAD) }
    var showDevicesPanel by rememberSaveable { mutableStateOf(false) }
    var remoteMinimized by rememberSaveable { mutableStateOf(false) }
    var showInputsSheet by rememberSaveable { mutableStateOf(false) }
    var showPlaylistSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(activeTarget?.id) {
        if (activeTarget != null) remoteMinimized = false
    }

    val forceDevices = activeTarget == null || state is TvRemote.State.Connecting || state is TvRemote.State.NeedsPin

    val effectiveLowerMode = when {
        !caps.dpad && caps.numpad -> LowerMode.NUMPAD
        lowerMode == LowerMode.TOUCHPAD && !caps.trackpad -> LowerMode.DPAD
        lowerMode == LowerMode.NUMPAD && !caps.numpad -> LowerMode.DPAD
        else -> lowerMode
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Base layer: always keeps the Remote page visible underneath
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            modeSwitcher?.invoke()
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                DevicesPanel(
                    state = state,
                    activeTarget = activeTarget,
                    savedHost = savedHost,
                    found = found,
                    saved = saved,
                    scanning = scanning,
                    onWake = onWake,
                    onForget = onForget,
                    onOpenRemote = {
                        showDevicesPanel = false
                        remoteMinimized = false
                    },
                    onConnect = { host ->
                        onConnect(host)
                        showDevicesPanel = false
                        remoteMinimized = false
                        lowerMode = LowerMode.DPAD
                    },
                    onConnectAdb = { host ->
                        onConnectAdb(host)
                        showDevicesPanel = false
                        remoteMinimized = false
                        lowerMode = LowerMode.DPAD
                    },
                    onSubmitPin = onSubmitPin,
                    onDisconnect = {
                        onDisconnect()
                        showDevicesPanel = false
                    },
                    onScan = onScan,
                )
            }
        }

        // Floating LG ThinQ-style remote overlay when connected
        val showFloating = activeTarget != null && !forceDevices && !showDevicesPanel && !remoteMinimized
        LaunchedEffect(showFloating) {
            onOverlayOpenChange(showFloating)
        }
        AnimatedVisibility(
            visible = showFloating,
            enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable { remoteMinimized = true },
                )
                UnifiedRemoteBody(
                    target = activeTarget,
                    caps = caps,
                    volume = volume,
                    lowerMode = effectiveLowerMode,
                    installedApps = installedApps,
                    hasCustomAppOrder = hasCustomAppOrder,
                    shareUrl = shareUrl,
                    voiceError = voiceError,
                    hasPower = caps.power,
                    hasInputs = caps.inputs,
                    multiTarget = targets.size > 1,
                    onPower = { onKey(TvKey.POWER, false) },
                    onOpenInputs = { showInputsSheet = true },
                    onOpenDevices = { showDevicesPanel = true },
                    onHideRemote = { remoteMinimized = true },
                    onEnableVolume = onEnableVolume,
                    onKey = onKey,
                    onTyped = onTyped,
                    onOpenCaster = onOpenCaster,
                    onOpenBrowser = onOpenBrowser,
                    onVoiceStart = onVoiceStart,
                    onVoiceEnd = onVoiceEnd,
                    onRemote = onRemote,
                    onChangeLowerMode = { lowerMode = it },
                    onOpenPlaylist = { showPlaylistSheet = true },
                    tvKeyboard = tvKeyboard,
                    modifier = Modifier.fillMaxSize(),
                )
                val sleepMins by mano.algo.caster.tv.TvRemote.sleepTimerMinutes.collectAsStateWithLifecycle()
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (sleepMins > 0) MaterialTheme.colorScheme.primaryContainer else Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 64.dp)
                        .clickable {
                            val opts = listOf(0, 15, 30, 60)
                            val idx = opts.indexOfFirst { it > sleepMins }
                            val next = if (sleepMins == 0) 15 else if (idx == -1) 0 else opts[idx]
                            mano.algo.caster.tv.TvRemote.scheduleSleepTimer(next)
                        },
                ) {
                    Text(
                        text = if (sleepMins > 0) "Sleep ${sleepMins}m" else "Sleep",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sleepMins > 0) MaterialTheme.colorScheme.onPrimaryContainer else Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Inputs bottom sheet overlay showing connected device & available ports
        AnimatedVisibility(
            visible = showInputsSheet,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(onClick = { showInputsSheet = false }),
            )
        }

        AnimatedVisibility(
            visible = showInputsSheet,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            InputsSheetOverlay(
                targets = targets,
                activeTarget = activeTarget,
                tvInputs = if (activeTarget is RemoteTarget.Tv && caps.inputs) tvInputs else emptyList(),
                activeTvInputId = activeTvInputId,
                onSelectTarget = { target ->
                    selectedTargetId = target.id
                    showDevicesPanel = false
                    lowerMode = LowerMode.DPAD
                    showInputsSheet = false
                },
                onSelectTvInput = { input ->
                    TvRemote.switchInput(input)
                    showInputsSheet = false
                },
                onManageDevices = {
                    showInputsSheet = false
                    showDevicesPanel = true
                },
            )
        }

        // Playlist bottom sheet overlay for choosing a video to play on Web or Chromecast
        AnimatedVisibility(
            visible = showPlaylistSheet,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(onClick = { showPlaylistSheet = false }),
            )
        }

        AnimatedVisibility(
            visible = showPlaylistSheet,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            PlaylistSheetOverlay(
                target = activeTarget,
                shareUrl = shareUrl,
                onRemote = onRemote,
                onDismiss = { showPlaylistSheet = false },
            )
        }
    }
}

// ---- Unified Remote Body (adapts pages, lower area, and bottom bar to device support) ----------

@Composable
private fun UnifiedRemoteBody(
    target: RemoteTarget?,
    caps: RemoteCapabilities,
    volume: TvRemote.VolumeState,
    lowerMode: LowerMode,
    installedApps: List<InstalledTvApp>,
    hasCustomAppOrder: Boolean = false,
    shareUrl: String?,
    voiceError: String?,
    onEnableVolume: () -> Unit,
    onKey: (Int, Boolean) -> Unit,
    onTyped: (String, String) -> Unit,
    onOpenCaster: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    onVoiceStart: () -> Boolean,
    onVoiceEnd: () -> Unit,
    onRemote: (String, String) -> Unit,
    onChangeLowerMode: (LowerMode) -> Unit,
    onOpenPlaylist: () -> Unit,
    hasPower: Boolean = false,
    hasInputs: Boolean = false,
    multiTarget: Boolean = false,
    onPower: () -> Unit = {},
    onOpenInputs: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    onHideRemote: () -> Unit = {},
    tvKeyboard: TvRemote.KeyboardInputState = TvRemote.KeyboardInputState(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val holdToTalk = (target as? RemoteTarget.Tv)?.link == TvRemote.Link.AndroidTv

    var typedForDictation by rememberSaveable { mutableStateOf("") }
    val dictation = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (result.resultCode == Activity.RESULT_OK && !said.isNullOrEmpty()) {
            val updated = if (typedForDictation.isEmpty()) said else "$typedForDictation $said"
            onTyped(typedForDictation, updated)
            typedForDictation = updated
        }
    }
    fun dictate() {
        try {
            dictation.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what to type on the TV"),
            )
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "This phone has no speech recognition.", Toast.LENGTH_LONG).show()
        }
    }

    val pages = remember(caps) {
        buildList {
            if (caps.playPause || caps.seekButtons) add(UpperPage.MEDIA)
            if (caps.channels || caps.guide || caps.numpad) add(UpperPage.TV)
            if (caps.apps) add(UpperPage.APPS)
            if (caps.keyboard) add(UpperPage.EXTRA)
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val tvHost = (target as? RemoteTarget.Tv)?.host.orEmpty()
    var tvTypedText by rememberSaveable(tvHost) { mutableStateOf("") }
    var lastHandledKbSeq by rememberSaveable(tvHost) { androidx.compose.runtime.mutableIntStateOf(-1) }
    var wasTvKbFocused by rememberSaveable(tvHost) { mutableStateOf(false) }

    LaunchedEffect(tvKeyboard.focused, tvKeyboard.seq) {
        if (tvKeyboard.focused && tvKeyboard.seq != lastHandledKbSeq) {
            lastHandledKbSeq = tvKeyboard.seq
            wasTvKbFocused = true
            tvTypedText = ""
        } else if (!tvKeyboard.focused && wasTvKbFocused) {
            wasTvKbFocused = false
            tvTypedText = ""
        }
    }

    LaunchedEffect(pagerState.currentPage, pages) {
        if (pages.getOrNull(pagerState.currentPage) != UpperPage.EXTRA) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    LaunchedEffect(tvKeyboard.focused, tvKeyboard.seq, pages) {
        if (target is RemoteTarget.Tv && tvKeyboard.focused) {
            val extraIdx = pages.indexOf(UpperPage.EXTRA)
            if (extraIdx >= 0 && pagerState.currentPage != extraIdx) {
                pagerState.animateScrollToPage(extraIdx)
            }
        }
    }

    val dragAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 390.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .graphicsLayer { translationY = dragAnim.value.coerceAtLeast(0f) },
        shape = RoundedCornerShape(32.dp),
        color = scheme.surfaceContainerHigh,
        shadowElevation = 20.dp,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Drag handle + header with smooth pull-down-to-hide gesture
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragAnim.value > 80f) {
                                onHideRemote()
                            } else {
                                scope.launch { dragAnim.animateTo(0f, androidx.compose.animation.core.spring()) }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragAnim.animateTo(0f, androidx.compose.animation.core.spring()) }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch { dragAnim.snapTo((dragAnim.value + dragAmount).coerceAtLeast(0f)) }
                        },
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(scheme.onSurfaceVariant.copy(alpha = 0.35f)),
        )

        // Floating Remote Header: [Power]   [Inputs / Device v]   [Devices/Settings]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (hasPower) {
                Surface(
                    onClick = onPower,
                    shape = CircleShape,
                    color = RemotePowerRed,
                    contentColor = Color.White,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(PowerIcon, contentDescription = "Power", modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                Spacer(Modifier.size(38.dp))
            }

            Surface(
                onClick = onOpenInputs,
                shape = RoundedCornerShape(50),
                color = scheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.4f)),
                modifier = Modifier.height(36.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusDot(color = LiveGreen, pulsing = true)
                    Text(
                        text = when {
                            target == null -> "Devices"
                            multiTarget || target !is RemoteTarget.Tv || !hasInputs -> target.label
                            else -> "Inputs"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(ChevronDownIcon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }

            Spacer(Modifier.size(38.dp))
        }
        }
        // 1. Upper Paged Controls Deck with Labeled Pill Switcher
        if (pages.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainer,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pages.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(scheme.surfaceContainerHigh)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            pages.forEachIndexed { index, upperPage ->
                                val active = pagerState.currentPage == index
                                val tabLabel = when (upperPage) {
                                    UpperPage.MEDIA -> "Media"
                                    UpperPage.TV -> "TV"
                                    UpperPage.APPS -> "Apps"
                                    UpperPage.EXTRA -> "More"
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(11.dp))
                                        .then(
                                            if (active) {
                                                Modifier.background(Brush.horizontalGradient(listOf(Indigo40, WebDavCyan)))
                                            } else Modifier,
                                        )
                                        .clickable { scope.launch { pagerState.animateScrollToPage(index) } }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        tabLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (active) Color.White else scheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(118.dp),
                    ) { index ->
                        when (pages[index]) {
                            UpperPage.TV -> TvUpperPage(
                                caps = caps,
                                volume = volume,
                                onEnableVolume = onEnableVolume,
                                onKey = onKey,
                                onToggleNumpad = {
                                    onChangeLowerMode(if (lowerMode == LowerMode.NUMPAD) LowerMode.DPAD else LowerMode.NUMPAD)
                                },
                            )
                            UpperPage.MEDIA -> MediaUpperPage(
                                target = target,
                                caps = caps,
                                volume = volume,
                                onEnableVolume = onEnableVolume,
                                onKey = onKey,
                                onRemote = onRemote,
                            )
                            UpperPage.APPS -> AppsUpperPage(
                                apps = installedApps,
                                hasCustomOrder = hasCustomAppOrder,
                                showVolume = !caps.playPause && !caps.seekButtons && !caps.channels && (caps.volumeButtons || caps.volumeSetup),
                                caps = caps,
                                volume = volume,
                                onEnableVolume = onEnableVolume,
                                onKey = onKey,
                                onLaunch = { app -> TvRemote.launchAppById(app.id, app.fallbackApp) },
                                onReorder = TvRemote::setAppsOrder,
                                onResetOrder = TvRemote::resetAppsOrder,
                            )
                            UpperPage.EXTRA -> ExtraUpperPage(
                                target = target,
                                caps = caps,
                                shareUrl = shareUrl,
                                tvKeyboard = tvKeyboard,
                                typed = tvTypedText,
                                onTypedChange = { new -> tvTypedText = new },
                                onTyped = onTyped,
                                onKey = onKey,
                                onOpenCaster = onOpenCaster,
                                onOpenBrowser = onOpenBrowser,
                                onRemote = onRemote,
                            )
                        }
                    }
                }
            }
        }

        if (holdToTalk && voiceError != null) {
            Text(voiceError, style = MaterialTheme.typography.bodySmall, color = RemotePowerRed)
        }

        // 2. Lower Control Area (LG ThinQ-style easy thumb reach in the lower zone)
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val lowerKey = when {
                target is RemoteTarget.Tv && lowerMode == LowerMode.NUMPAD && caps.numpad -> 1
                target is RemoteTarget.Tv && lowerMode == LowerMode.TOUCHPAD && caps.trackpad -> 2
                target is RemoteTarget.Tv -> 3
                else -> 4
            }
            AnimatedContent(
                targetState = lowerKey,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.96f, animationSpec = tween(200)))
                        .togetherWith(fadeOut(tween(140)))
                },
                label = "lowerControlTransition",
            ) { modeKey ->
                when (modeKey) {
                    1 -> NumpadLowerCard(
                        showDpadButton = caps.dpad,
                        onKey = onKey,
                        onBackToDpad = { onChangeLowerMode(LowerMode.DPAD) },
                    )
                    2 -> TouchpadLowerCard(
                        isLg = (target as? RemoteTarget.Tv)?.link == TvRemote.Link.Lg,
                        hasMute = caps.volumeButtons,
                        onKey = onKey,
                        onSwitchToDpad = { onChangeLowerMode(LowerMode.DPAD) },
                    )
                    3 -> DpadLowerArea(
                        hasMute = caps.volumeButtons,
                        hasTouchpad = caps.trackpad,
                        hasMenu = caps.voice,
                        hasInfo = !caps.voice && (target as? RemoteTarget.Tv)?.link !in setOf(TvRemote.Link.FireTv, TvRemote.Link.Lg),
                        hasInputKey = caps.inputKey,
                        onKey = onKey,
                        onEnableTouchpad = { onChangeLowerMode(LowerMode.TOUCHPAD) },
                    )
                    else -> CastOrWebLowerCard(
                        target = target,
                        caps = caps,
                        onRemote = onRemote,
                        onOpenPlaylist = onOpenPlaylist,
                    )
                }
            }
        }

        // 3. Bottom Bar: 3 wide pill buttons (Back | Home | Assistant for TV; Prev | Stop | Next/CC for Cast/Web)
        RemoteBottomBar(
            target = target,
            caps = caps,
            holdToTalk = holdToTalk,
            onKey = onKey,
            onVoiceStart = onVoiceStart,
            onVoiceEnd = onVoiceEnd,
            onDictate = ::dictate,
            onRemote = onRemote,
        )
    }
    }
    }
}

// ---- Upper Pages ---------------------------------------------------------------------------------

@Composable
private fun TvUpperPage(
    caps: RemoteCapabilities,
    volume: TvRemote.VolumeState,
    onEnableVolume: () -> Unit,
    onKey: (Int, Boolean) -> Unit,
    onToggleNumpad: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: VOL pill
        VolumePillOrSetup(
            caps = caps,
            volume = volume,
            onEnableVolume = onEnableVolume,
            onVolUp = { repeating -> onKey(TvKey.VOLUME_UP, repeating) },
            onVolDown = { repeating -> onKey(TvKey.VOLUME_DOWN, repeating) },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )

        // Middle: 123 (with 4 color dots) or INFO (when numpad is locked on in STB/Cable mode) + GUIDE
        Column(
            modifier = Modifier.weight(1.05f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = { if (caps.dpad) onToggleNumpad() else onKey(TvKey.INFO, false) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (caps.dpad) "123" else "INFO",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (caps.dpad) {
                        Spacer(Modifier.height(3.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(Color(0xFFE53935), Color(0xFFFDD835), Color(0xFF43A047), Color(0xFF1E88E5)).forEach { c ->
                                Box(modifier = Modifier.size(6.dp).background(c, CircleShape))
                            }
                        }
                    }
                }
            }

            Surface(
                onClick = { onKey(TvKey.GUIDE, false) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(GuideListIcon, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(20.dp))
                    Text("GUIDE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant)
                }
            }
        }

        // Right: CH pill
        VerticalRockerTile(
            label = "CH",
            topSymbol = "⌃",
            bottomSymbol = "⌄",
            onTop = { repeating -> onKey(TvKey.CHANNEL_UP, repeating) },
            onBottom = { repeating -> onKey(TvKey.CHANNEL_DOWN, repeating) },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun MediaUpperPage(
    target: RemoteTarget?,
    caps: RemoteCapabilities,
    volume: TvRemote.VolumeState,
    onEnableVolume: () -> Unit,
    onKey: (Int, Boolean) -> Unit,
    onRemote: (String, String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (caps.volumeButtons || caps.volumeSetup) {
            VolumePillOrSetup(
                caps = caps,
                volume = volume,
                onEnableVolume = onEnableVolume,
                onVolUp = { repeating ->
                    when (target) {
                        is RemoteTarget.Tv -> onKey(TvKey.VOLUME_UP, repeating)
                        is RemoteTarget.Cast -> CastController.adjustVolume(0.08)
                        is RemoteTarget.Web -> {
                            val next = ((target.remote.volume + 8).coerceIn(0, 100)) / 100f
                            onRemote(target.remote.deviceId, "volume:${"%.2f".format(Locale.US, next)}")
                        }
                        null -> Unit
                    }
                },
                onVolDown = { repeating ->
                    when (target) {
                        is RemoteTarget.Tv -> onKey(TvKey.VOLUME_DOWN, repeating)
                        is RemoteTarget.Cast -> CastController.adjustVolume(-0.08)
                        is RemoteTarget.Web -> {
                            val next = ((target.remote.volume - 8).coerceIn(0, 100)) / 100f
                            onRemote(target.remote.deviceId, "volume:${"%.2f".format(Locale.US, next)}")
                        }
                        null -> Unit
                    }
                },
                modifier = Modifier.width(92.dp).fillMaxHeight(),
            )
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top wide Play/Pause pill
            Surface(
                onClick = {
                    when (target) {
                        is RemoteTarget.Tv -> onKey(TvKey.PLAY_PAUSE, false)
                        is RemoteTarget.Cast -> CastController.togglePlayback()
                        is RemoteTarget.Web -> onRemote(target.remote.deviceId, "toggle")
                        null -> Unit
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val icon = when (target) {
                        is RemoteTarget.Cast -> if (target.state.playing) PauseIcon else Icons.Filled.PlayArrow
                        is RemoteTarget.Web -> if (target.remote.playing) PauseIcon else Icons.Filled.PlayArrow
                        else -> PlayPauseIcon
                    }
                    Icon(icon, contentDescription = "Play or pause", tint = scheme.onSurface, modifier = Modifier.size(28.dp))
                }
            }

            // Bottom wide Rewind | Fast-Forward pill
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                when (target) {
                                    is RemoteTarget.Tv -> onKey(TvKey.REWIND, false)
                                    is RemoteTarget.Cast -> CastController.seekBy(-10_000L)
                                    is RemoteTarget.Web -> onRemote(target.remote.deviceId, "seek:-10")
                                    null -> Unit
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(RewindIcon, contentDescription = "Rewind", tint = scheme.onSurface, modifier = Modifier.size(24.dp))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                when (target) {
                                    is RemoteTarget.Tv -> onKey(TvKey.FAST_FORWARD, false)
                                    is RemoteTarget.Cast -> CastController.seekBy(10_000L)
                                    is RemoteTarget.Web -> onRemote(target.remote.deviceId, "seek:10")
                                    null -> Unit
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(FastForwardIcon, contentDescription = "Fast forward", tint = scheme.onSurface, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppsUpperPage(
    apps: List<InstalledTvApp>,
    hasCustomOrder: Boolean,
    showVolume: Boolean,
    caps: RemoteCapabilities,
    volume: TvRemote.VolumeState,
    onEnableVolume: () -> Unit,
    onKey: (Int, Boolean) -> Unit,
    onLaunch: (InstalledTvApp) -> Unit,
    onReorder: (List<String>) -> Unit,
    onResetOrder: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var showAllDialog by rememberSaveable { mutableStateOf(false) }

    if (showAllDialog) {
        val currentApps by rememberUpdatedState(apps)
        val currentOnReorder by rememberUpdatedState(onReorder)
        val itemBounds = remember { mutableStateMapOf<String, Rect>() }
        var gridTopLeft by remember { mutableStateOf(Offset.Zero) }
        var draggedId by remember { mutableStateOf<String?>(null) }
        var pointerRoot by remember { mutableStateOf<Offset?>(null) }
        var touchOffsetInTile by remember { mutableStateOf(Offset.Zero) }
        val gridCols = 3

        AlertDialog(
            onDismissRequest = { showAllDialog = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Installed Apps")
                    if (apps.size > 1) {
                        Text(
                            "Tap to open · Hold & drag to reorder",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .onGloballyPositioned { coords -> gridTopLeft = coords.boundsInRoot().topLeft }
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { localOffset ->
                                    val startRoot = gridTopLeft + localOffset
                                    val hit = itemBounds.entries.firstOrNull { it.value.contains(startRoot) }
                                    if (hit != null) {
                                        draggedId = hit.key
                                        touchOffsetInTile = startRoot - hit.value.topLeft
                                        pointerRoot = startRoot
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    val activeId = draggedId ?: return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    val currentRoot = (pointerRoot ?: return@detectDragGesturesAfterLongPress) + dragAmount
                                    pointerRoot = currentRoot
                                    val targetId = itemBounds.entries
                                        .firstOrNull { it.key != activeId && it.value.contains(currentRoot) }
                                        ?.key
                                    if (targetId != null) {
                                        val ids = currentApps.map { it.id }.toMutableList()
                                        val from = ids.indexOf(activeId)
                                        val to = ids.indexOf(targetId)
                                        if (from >= 0 && to >= 0 && from != to) {
                                            val moved = ids.removeAt(from)
                                            ids.add(to, moved)
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentOnReorder(ids)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggedId = null
                                    pointerRoot = null
                                },
                                onDragCancel = {
                                    draggedId = null
                                    pointerRoot = null
                                },
                            )
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    apps.chunked(gridCols).forEach { rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowApps.forEach { app ->
                                val isDragged = draggedId == app.id
                                AppTileButton(
                                    app = app,
                                    onClick = {
                                        if (draggedId == null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onLaunch(app)
                                            showAllDialog = false
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .onGloballyPositioned { coords -> itemBounds[app.id] = coords.boundsInRoot() }
                                        .zIndex(if (isDragged) 1f else 0f)
                                        .graphicsLayer {
                                            val ptr = pointerRoot
                                            val bounds = itemBounds[app.id]
                                            if (isDragged && ptr != null && bounds != null) {
                                                val targetTopLeft = ptr - touchOffsetInTile
                                                translationX = targetTopLeft.x - bounds.topLeft.x
                                                translationY = targetTopLeft.y - bounds.topLeft.y
                                                scaleX = 1.06f
                                                scaleY = 1.06f
                                                shadowElevation = 12f
                                            }
                                        },
                                )
                            }
                            repeat(gridCols - rowApps.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            },
            dismissButton = if (hasCustomOrder) {
                {
                    TextButton(onClick = onResetOrder) {
                        Text("Reset A–Z")
                    }
                }
            } else {
                null
            },
            confirmButton = { TextButton(onClick = { showAllDialog = false }) { Text("Close") } },
        )
    }

    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showVolume) {
            VolumePillOrSetup(
                caps = caps,
                volume = volume,
                onEnableVolume = onEnableVolume,
                onVolUp = { repeating -> onKey(TvKey.VOLUME_UP, repeating) },
                onVolDown = { repeating -> onKey(TvKey.VOLUME_DOWN, repeating) },
                modifier = Modifier.width(92.dp).fillMaxHeight(),
            )
        }
        Surface(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
        ) {
            if (apps.isEmpty()) {
                Box(contentAlignment = Alignment.Center) {
                    Text("No apps reported by TV", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                val cols = if (showVolume) 3 else 4
                val maxTiles = cols * 2
                val shown = apps.take(maxTiles - 1)
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val firstRow = shown.take(cols)
                    val secondRow = shown.drop(cols)
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        firstRow.forEach { app ->
                            AppTileButton(
                                app = app,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onLaunch(app)
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        repeat(cols - firstRow.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        secondRow.forEach { app ->
                            AppTileButton(
                                app = app,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onLaunch(app)
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        Surface(
                            onClick = { showAllDialog = true },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(14.dp),
                            color = scheme.surfaceContainerHighest,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("•••", color = scheme.onSurface, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        val used = secondRow.size + 1
                        repeat((cols - used).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private val tvAppIconCache = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(64)

private val tvIconTrustAllSsl: javax.net.ssl.SSLSocketFactory by lazy {
    val tm = arrayOf<javax.net.ssl.TrustManager>(
        @Suppress("CustomX509TrustManager")
        object : javax.net.ssl.X509TrustManager {
            override fun checkClientTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
            override fun checkServerTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
        },
    )
    javax.net.ssl.SSLContext.getInstance("TLS").apply { init(null, tm, java.security.SecureRandom()) }.socketFactory
}

private suspend fun loadTvAppIcon(urlStr: String): androidx.compose.ui.graphics.ImageBitmap? {
    tvAppIconCache.get(urlStr)?.let { return it }
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val url = java.net.URL(urlStr)
            val conn = mano.algo.caster.tv.LanNetwork.open(url) as? java.net.HttpURLConnection ?: return@runCatching null
            if (conn is javax.net.ssl.HttpsURLConnection) {
                conn.sslSocketFactory = tvIconTrustAllSsl
                conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
            }
            conn.connectTimeout = 2500
            conn.readTimeout = 3000
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { stream ->
                    android.graphics.BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()?.also { bmp ->
            tvAppIconCache.put(urlStr, bmp)
        }
    }
}

@Composable
private fun AppTileButton(
    app: InstalledTvApp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val titleLower = app.title.lowercase()
    val idLower = app.id.lowercase()
    val lower = "$titleLower $idLower"
    val isBrowser = "browser" in titleLower || "internet" in titleLower || "web browser" in titleLower || "browser" in idLower
    val iconUrl = app.iconUrl
    val remoteIcon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = iconUrl?.let { tvAppIconCache.get(it) },
        key1 = iconUrl,
    ) {
        if (value == null && iconUrl != null) {
            value = loadTvAppIcon(iconUrl)
        }
    }
    val bg = when {
        remoteIcon != null -> scheme.surfaceContainerHighest
        "youtube" in lower -> Color(0xFFFFFFFF)
        "netflix" in lower -> Color(0xFF141414)
        "prime" in lower -> Color(0xFF00A8E1)
        "hotstar" in lower || "disney" in lower -> Color(0xFF0F79E0)
        "spotify" in lower -> Color(0xFF1DB954)
        "xstream" in lower -> Color(0xFFB71C1C)
        "plex" in lower -> Color(0xFF1F2326)
        "twitch" in lower -> Color(0xFF9146FF)
        "apple" in lower -> Color(0xFF1C1C1E)
        isBrowser -> Color(0xFF5C6BC0)
        else -> scheme.surfaceContainerHighest
    }

    Surface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = app.title },
        shape = RoundedCornerShape(14.dp),
        color = bg,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(6.dp)) {
            val bmp = remoteIcon
            if (bmp != null) {
                androidx.compose.foundation.Image(
                    bitmap = bmp,
                    contentDescription = app.title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            } else {
                TvAppIcon(app = app, lower = lower, titleLower = titleLower, isBrowser = isBrowser, fallbackTint = scheme.onSurface)
            }
        }
    }
}

@Composable
private fun TvAppIcon(
    app: InstalledTvApp,
    lower: String,
    titleLower: String = app.title.lowercase(),
    isBrowser: Boolean = false,
    fallbackTint: Color,
) {
    when {
        "youtube" in lower -> {
            Canvas(modifier = Modifier.size(32.dp)) {
                val w = size.width
                val h = size.height * 0.72f
                val top = (size.height - h) / 2f
                drawRoundRect(
                    color = Color(0xFFFF0000),
                    topLeft = Offset(0f, top),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
                )
                val tri = Path().apply {
                    moveTo(w * 0.40f, top + h * 0.26f)
                    lineTo(w * 0.68f, top + h * 0.50f)
                    lineTo(w * 0.40f, top + h * 0.74f)
                    close()
                }
                drawPath(tri, color = Color.White)
            }
        }
        "netflix" in lower -> {
            Canvas(modifier = Modifier.size(28.dp)) {
                val w = size.width
                val h = size.height
                val barW = w * 0.22f
                drawRect(color = Color(0xFFB20710), topLeft = Offset(w * 0.16f, h * 0.08f), size = Size(barW, h * 0.84f))
                drawRect(color = Color(0xFFB20710), topLeft = Offset(w * 0.62f, h * 0.08f), size = Size(barW, h * 0.84f))
                val diag = Path().apply {
                    moveTo(w * 0.16f, h * 0.08f)
                    lineTo(w * 0.38f, h * 0.08f)
                    lineTo(w * 0.84f, h * 0.92f)
                    lineTo(w * 0.62f, h * 0.92f)
                    close()
                }
                drawPath(diag, color = Color(0xFFE50914))
            }
        }
        "prime" in lower -> {
            Canvas(modifier = Modifier.size(30.dp)) {
                val w = size.width
                val h = size.height
                val tri = Path().apply {
                    moveTo(w * 0.34f, h * 0.18f)
                    lineTo(w * 0.74f, h * 0.44f)
                    lineTo(w * 0.34f, h * 0.66f)
                    close()
                }
                drawPath(tri, color = Color.White)
                val smile = Path().apply {
                    moveTo(w * 0.18f, h * 0.76f)
                    quadraticTo(w * 0.50f, h * 0.94f, w * 0.82f, h * 0.74f)
                }
                drawPath(
                    path = smile,
                    color = Color.White,
                    style = Stroke(width = w * 0.09f, cap = StrokeCap.Round),
                )
            }
        }
        "hotstar" in lower || "disney" in lower -> {
            Canvas(modifier = Modifier.size(30.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val arc = Path().apply {
                    moveTo(size.width * 0.14f, cy * 1.15f)
                    quadraticTo(cx, size.height * 0.12f, size.width * 0.86f, cy * 1.05f)
                }
                drawPath(
                    path = arc,
                    color = Color(0xFFFACC15),
                    style = Stroke(width = size.width * 0.09f, cap = StrokeCap.Round),
                )
                drawLine(
                    color = Color.White,
                    start = Offset(cx, size.height * 0.40f),
                    end = Offset(cx, size.height * 0.78f),
                    strokeWidth = size.width * 0.10f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White,
                    start = Offset(size.width * 0.31f, size.height * 0.59f),
                    end = Offset(size.width * 0.69f, size.height * 0.59f),
                    strokeWidth = size.width * 0.10f,
                    cap = StrokeCap.Round,
                )
            }
        }
        "spotify" in lower -> {
            Canvas(modifier = Modifier.size(28.dp)) {
                val w = size.width
                val h = size.height
                val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
                listOf(0.32f to 0.14f, 0.52f to 0.18f, 0.72f to 0.22f).forEach { (y, inset) ->
                    val wave = Path().apply {
                        moveTo(w * inset, h * y)
                        quadraticTo(w * 0.50f, h * (y - 0.12f), w * (1f - inset), h * (y + 0.04f))
                    }
                    drawPath(wave, color = Color.White, style = stroke)
                }
            }
        }
        "xstream" in lower -> {
            Canvas(modifier = Modifier.size(28.dp)) {
                val w = size.width
                val h = size.height
                val s = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawLine(Color.White, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.78f), strokeWidth = s.width, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.22f, h * 0.78f), strokeWidth = s.width, cap = StrokeCap.Round)
            }
        }
        "plex" in lower -> {
            Canvas(modifier = Modifier.size(28.dp)) {
                val w = size.width
                val h = size.height
                val chevron = Path().apply {
                    moveTo(w * 0.30f, h * 0.20f)
                    lineTo(w * 0.72f, h * 0.50f)
                    lineTo(w * 0.30f, h * 0.80f)
                    lineTo(w * 0.48f, h * 0.50f)
                    close()
                }
                drawPath(chevron, color = Color(0xFFE5A00D))
            }
        }
        "twitch" in lower -> {
            Canvas(modifier = Modifier.size(28.dp)) {
                val w = size.width
                val h = size.height
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.16f, h * 0.14f),
                    size = Size(w * 0.68f, h * 0.62f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                )
                drawRect(Color(0xFF9146FF), Offset(w * 0.40f, h * 0.30f), Size(w * 0.08f, h * 0.24f))
                drawRect(Color(0xFF9146FF), Offset(w * 0.58f, h * 0.30f), Size(w * 0.08f, h * 0.24f))
            }
        }
        isBrowser -> {
            Icon(
                imageVector = WebGlobeIcon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
        "setting" in titleLower -> {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                tint = fallbackTint,
                modifier = Modifier.size(26.dp),
            )
        }
        "live tv" in titleLower || titleLower == "tv" || "livetv" in lower -> {
            Icon(
                imageVector = LiveTvIcon,
                contentDescription = null,
                tint = fallbackTint,
                modifier = Modifier.size(26.dp),
            )
        }
        "video" in lower || "player" in lower || "vlc" in lower || "kodi" in lower ||
            "cinema" in lower || "stream" in lower || "apple" in lower -> {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = if ("apple" in lower) Color.White else fallbackTint,
                modifier = Modifier.size(28.dp),
            )
        }
        else -> {
            val initials = app.title
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifEmpty { "?" }
            Surface(
                shape = CircleShape,
                color = fallbackTint.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initials,
                        color = fallbackTint,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtraUpperPage(
    target: RemoteTarget?,
    caps: RemoteCapabilities,
    shareUrl: String?,
    tvKeyboard: TvRemote.KeyboardInputState = TvRemote.KeyboardInputState(),
    typed: String = "",
    onTypedChange: (String) -> Unit = {},
    onTyped: (String, String) -> Unit,
    onKey: (Int, Boolean) -> Unit,
    onOpenCaster: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    onRemote: (String, String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        when {
            target is RemoteTarget.Web -> {
                val remote = target.remote
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        remote.title.ifBlank { "Playing on screen" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (caps.seekBar) {
                        var dragging by remember(remote.deviceId) { mutableStateOf<Float?>(null) }
                        var sent by remember(remote.deviceId) { mutableStateOf<Float?>(null) }
                        LaunchedEffect(sent) { if (sent != null) { delay(2_500); sent = null } }
                        val shown = dragging ?: sent ?: remote.positionSec.toFloat()
                        Slider(
                            value = shown.coerceIn(0f, remote.durationSec.toFloat()),
                            onValueChange = { dragging = it },
                            onValueChangeFinished = {
                                dragging?.let { onRemote(remote.deviceId, "seekto:${it.toInt()}"); sent = it }
                                dragging = null
                            },
                            valueRange = 0f..remote.durationSec.toFloat(),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatClock(shown.toInt()), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatClock(remote.durationSec), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (caps.subtitles) {
                        OutlinedButton(
                            onClick = { onRemote(remote.deviceId, "subs") },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Subtitles (CC)")
                        }
                    }
                }
            }
            target is RemoteTarget.Tv -> {
                val fullRemote = target.link != TvRemote.Link.FireTv
                val keyboardController = LocalSoftwareKeyboardController.current
                val focusRequester = remember { FocusRequester() }
                var focusedForSeq by rememberSaveable(target.host) { androidx.compose.runtime.mutableIntStateOf(-1) }

                LaunchedEffect(tvKeyboard.focused, tvKeyboard.seq) {
                    if (tvKeyboard.focused && tvKeyboard.seq != focusedForSeq) {
                        focusedForSeq = tvKeyboard.seq
                        delay(150)
                        runCatching { focusRequester.requestFocus() }
                        keyboardController?.show()
                    }
                }

                val isPasswordField = tvKeyboard.focused && tvKeyboard.isPassword
                var passwordVisible by remember(tvKeyboard.seq, isPasswordField) { mutableStateOf(false) }

                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                ) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { new ->
                            val prev = typed
                            onTypedChange(new)
                            onTyped(prev, new)
                        },
                        placeholder = { Text("Type text for TV…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        visualTransformation = if (isPasswordField && !passwordVisible) {
                            PasswordVisualTransformation()
                        } else {
                            VisualTransformation.None
                        },
                        trailingIcon = if (isPasswordField) {
                            { PasswordVisibilityToggle(passwordVisible) { passwordVisible = !passwordVisible } }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = if (isPasswordField) KeyboardType.Password else KeyboardType.Text,
                            imeAction = ImeAction.Send,
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                onKey(TvKey.ENTER, false)
                                onTypedChange("")
                            },
                            onDone = {
                                onKey(TvKey.ENTER, false)
                                onTypedChange("")
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.Backspace && typed.isEmpty()) {
                                    onKey(TvKey.DELETE, false)
                                    true
                                } else {
                                    false
                                }
                            },
                    )
                    if (shareUrl != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (fullRemote) {
                                Button(
                                    onClick = { onOpenCaster(shareUrl) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Open Caster", maxLines = 1) }
                            } else {
                                Button(onClick = onOpenBrowser, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                                    Text("Browser", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onTyped("", shareUrl); onTypedChange("") },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                ) { Text("Type URL", maxLines = 1) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- Lower Control Areas -------------------------------------------------------------------------

@Composable
private fun DpadLowerArea(
    hasMute: Boolean,
    hasTouchpad: Boolean,
    hasMenu: Boolean,
    hasInfo: Boolean,
    hasInputKey: Boolean,
    onKey: (Int, Boolean) -> Unit,
    onEnableTouchpad: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var tvMuted by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().heightIn(max = 228.dp)) {
        val dpadSize = minOf(224.dp, (maxHeight - 4.dp).coerceAtLeast(168.dp))
        val centerSize = (dpadSize * 0.384f).coerceAtLeast(64.dp)
        val okSize = (dpadSize * 0.214f).coerceAtLeast(38.dp)
        if (hasMute) {
            CircleRemoteButton(
                label = if (tvMuted) "Unmute" else "Mute",
                size = 42.dp,
                containerColor = if (tvMuted) scheme.primary else scheme.surfaceContainerHigh,
                contentColor = if (tvMuted) scheme.onPrimary else scheme.onSurface,
                onClick = {
                    tvMuted = !tvMuted
                    onKey(TvKey.MUTE, false)
                },
                modifier = Modifier.align(if (hasInputKey) Alignment.TopStart else Alignment.BottomEnd),
            ) {
                Icon(if (tvMuted) VolumeOffIcon else VolumeUpIcon, contentDescription = if (tvMuted) "Unmute" else "Mute", modifier = Modifier.size(20.dp))
            }
        }

        // Top-right: Device settings / Menu (when Voice is in bottom bar) or Info (when Menu is in bottom bar)
        if (hasMenu) {
            CircleRemoteButton(
                label = "TV settings",
                size = 42.dp,
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
                onClick = { onKey(TvKey.MENU, false) },
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Icon(Icons.Filled.Settings, contentDescription = "TV settings", modifier = Modifier.size(20.dp))
            }
        } else if (hasInfo) {
            CircleRemoteButton(
                label = "Info",
                size = 42.dp,
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
                onClick = { onKey(TvKey.INFO, false) },
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Text("i", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }

        // Circular D-pad
        Box(
            modifier = Modifier
                .size(dpadSize)
                .align(Alignment.Center)
                .background(scheme.surfaceContainer, CircleShape)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            DpadDirectionHitArea("Up", TvKey.UP, onKey, Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) {
                Text("▲", fontSize = 14.sp, color = scheme.onSurface)
            }
            DpadDirectionHitArea("Down", TvKey.DOWN, onKey, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) {
                Text("▼", fontSize = 14.sp, color = scheme.onSurface)
            }
            DpadDirectionHitArea("Left", TvKey.LEFT, onKey, Modifier.align(Alignment.CenterStart).padding(start = 12.dp)) {
                Text("◀", fontSize = 14.sp, color = scheme.onSurface)
            }
            DpadDirectionHitArea("Right", TvKey.RIGHT, onKey, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) {
                Text("▶", fontSize = 14.sp, color = scheme.onSurface)
            }

            // Center ring + OK button
            Box(
                modifier = Modifier
                    .size(centerSize)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onKey(TvKey.OK, false)
                            },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                TvRemote.longPress(TvKey.OK)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(okSize)
                        .background(scheme.surface, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "OK",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                }
            }
        }

        // Bottom-left: Enable Touchpad button (only when supported)
        if (hasTouchpad) {
            CircleRemoteButton(
                label = "Enable touchpad",
                size = 42.dp,
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
                onClick = onEnableTouchpad,
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                Icon(TouchpadIcon, contentDescription = "Enable touchpad", modifier = Modifier.size(20.dp))
            }
        }

        // Bottom-right: Input / Source button (when supported)
        if (hasInputKey) {
            CircleRemoteButton(
                label = "Input source",
                size = 42.dp,
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
                onClick = { onKey(TvKey.TV_INPUT, false) },
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Icon(InputPlugIcon, contentDescription = "Input source", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun TouchpadLowerCard(
    isLg: Boolean,
    hasMute: Boolean,
    onKey: (Int, Boolean) -> Unit,
    onSwitchToDpad: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var sliderFrac by remember { mutableFloatStateOf(0.5f) }
    var tvMuted by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainer)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(12.dp),
    ) {
        // Main swipe + tap touchpad area
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = 36.dp)
                .pointerInput(isLg) {
                    var accX = 0f
                    var accY = 0f
                    detectDragGestures(
                        onDragEnd = { accX = 0f; accY = 0f },
                        onDragCancel = { accX = 0f; accY = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            accX += dragAmount.x
                            accY += dragAmount.y
                            if (isLg) {
                                val dx = accX.toInt()
                                val dy = accY.toInt()
                                if (dx != 0 || dy != 0) {
                                    accX -= dx
                                    accY -= dy
                                    TvRemote.pointerMove(dx, dy, false)
                                }
                            } else {
                                val threshold = 48f
                                if (accX > threshold) { accX = 0f; onKey(TvKey.RIGHT, false) }
                                else if (accX < -threshold) { accX = 0f; onKey(TvKey.LEFT, false) }
                                if (accY > threshold) { accY = 0f; onKey(TvKey.DOWN, false) }
                                else if (accY < -threshold) { accY = 0f; onKey(TvKey.UP, false) }
                            }
                        },
                    )
                }
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (isLg) TvRemote.pointerClick() else onKey(TvKey.OK, false)
                },
        ) {
            Text(
                "Swipe to move · Tap to select",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.align(Alignment.Center),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }

        if (hasMute) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tvMuted = !tvMuted
                    onKey(TvKey.MUTE, false)
                },
                modifier = Modifier.align(Alignment.TopStart).size(36.dp),
            ) {
                Icon(
                    if (tvMuted) VolumeOffIcon else VolumeUpIcon,
                    contentDescription = if (tvMuted) "Unmute" else "Mute",
                    tint = if (tvMuted) scheme.primary else scheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Bottom-left: Switch back to D-pad
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSwitchToDpad()
            },
            modifier = Modifier.align(Alignment.BottomStart).size(36.dp),
        ) {
            Icon(DpadIcon, contentDescription = "Switch to D-pad", tint = scheme.onSurface, modifier = Modifier.size(20.dp))
        }

        // Right-side vertical scroll/slider strip
        VerticalTouchSlider(
            fraction = sliderFrac,
            onStepUp = {
                sliderFrac = (sliderFrac - 0.15f).coerceIn(0.15f, 0.85f)
                onKey(TvKey.UP, false)
            },
            onStepDown = {
                sliderFrac = (sliderFrac + 0.15f).coerceIn(0.15f, 0.85f)
                onKey(TvKey.DOWN, false)
            },
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(0.84f),
        )
    }
}

@Composable
private fun CastOrWebLowerCard(
    target: RemoteTarget?,
    caps: RemoteCapabilities,
    onRemote: (String, String) -> Unit,
    onOpenPlaylist: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var lastNonZeroWebVol by remember(target?.id) { androidx.compose.runtime.mutableIntStateOf(100) }
    var optimisticWebMuted by remember(target?.id) { mutableStateOf<Boolean?>(null) }

    val webVol = (target as? RemoteTarget.Web)?.remote?.volume ?: -1
    LaunchedEffect(webVol) {
        if (webVol > 0) lastNonZeroWebVol = webVol
        optimisticWebMuted = null
    }
    val isMuted = when (target) {
        is RemoteTarget.Web -> optimisticWebMuted ?: (webVol == 0)
        is RemoteTarget.Cast -> target.state.muted
        else -> false
    }

    if (target is RemoteTarget.Web) {
        val remote = target.remote
        val hasVideo = remote.title.isNotBlank()
        if (hasVideo) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(scheme.surfaceContainer)
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    remote.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (caps.seekBar) {
                    var dragging by remember(remote.deviceId) { mutableStateOf<Float?>(null) }
                    var sent by remember(remote.deviceId) { mutableStateOf<Float?>(null) }
                    LaunchedEffect(sent) { if (sent != null) { delay(2_500); sent = null } }
                    val shown = dragging ?: sent ?: remote.positionSec.toFloat()
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            value = shown.coerceIn(0f, remote.durationSec.toFloat()),
                            onValueChange = { dragging = it },
                            onValueChangeFinished = {
                                dragging?.let { onRemote(remote.deviceId, "seekto:${it.toInt()}"); sent = it }
                                dragging = null
                            },
                            valueRange = 0f..remote.durationSec.toFloat(),
                            modifier = Modifier.height(28.dp),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatClock(shown.toInt()), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatClock(remote.durationSec), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (caps.volumeButtons) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isMuted) {
                                    val restore = lastNonZeroWebVol.coerceIn(10, 100)
                                    optimisticWebMuted = false
                                    onRemote(remote.deviceId, "volume:${"%.2f".format(Locale.US, restore / 100f)}")
                                } else {
                                    if (webVol > 0) lastNonZeroWebVol = webVol
                                    optimisticWebMuted = true
                                    onRemote(remote.deviceId, "volume:0")
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = if (isMuted) scheme.primary else scheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (isMuted) VolumeOffIcon else VolumeUpIcon,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = if (isMuted) scheme.onPrimary else scheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    if (isMuted) "Unmute" else "Mute",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isMuted) scheme.onPrimary else scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenPlaylist()
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(PlaylistIcon, contentDescription = "Playlist", tint = scheme.onSurface, modifier = Modifier.size(20.dp))
                            Text(
                                "Playlist",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRemote(remote.deviceId, "fs")
                        },
                        modifier = Modifier.width(56.dp).height(52.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(FullscreenIcon, contentDescription = "Fullscreen", tint = scheme.onSurface, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
            return
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Browse index & select a video",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )

            // D-pad (Up, Down, Left, Right, Click) + Playlist button for browsing the index page
            val dpadSize = 216.dp
            val okRingSize = 84.dp
            val okInnerSize = 48.dp
            Box(modifier = Modifier.fillMaxWidth().height(dpadSize + 8.dp)) {
                // Top-right: Playlist button
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenPlaylist()
                    },
                    modifier = Modifier.align(Alignment.TopEnd).size(42.dp),
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(PlaylistIcon, contentDescription = "Playlist", tint = scheme.onSurface, modifier = Modifier.size(20.dp))
                    }
                }

                // Circular D-Pad for index page navigation
                Box(
                    modifier = Modifier
                        .size(dpadSize)
                        .align(Alignment.Center)
                        .background(scheme.surfaceContainer, CircleShape)
                        .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemote(remote.deviceId, "nav:up")
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("▲", fontSize = 14.sp, color = scheme.onSurface) }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemote(remote.deviceId, "nav:down")
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("▼", fontSize = 14.sp, color = scheme.onSurface) }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 10.dp)
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemote(remote.deviceId, "nav:left")
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("◀", fontSize = 14.sp, color = scheme.onSurface) }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemote(remote.deviceId, "nav:right")
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("▶", fontSize = 14.sp, color = scheme.onSurface) }

                    // Center Click / OK button
                    Box(
                        modifier = Modifier
                            .size(okRingSize)
                            .clip(CircleShape)
                            .background(scheme.primaryContainer)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemote(remote.deviceId, "nav:ok")
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(okInnerSize)
                                .background(scheme.surface, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "OK",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
        return
    }

    // Chromecast lower card (with seekbar / track pad, Mute/Unmute, and Playlist)
    val castState = (target as? RemoteTarget.Cast)?.state
    val durSec = castState?.durationSec ?: 0
    var livePosSec by remember(castState?.title, castState?.positionSec) {
        androidx.compose.runtime.mutableFloatStateOf((castState?.positionSec ?: 0).toFloat())
    }
    LaunchedEffect(castState?.playing, castState?.positionSec, durSec) {
        if (castState?.playing == true && durSec > 0) {
            while (true) {
                delay(1_000)
                livePosSec = (livePosSec + 1f).coerceAtMost(durSec.toFloat())
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainer)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val title = castState?.title ?: target?.label ?: "No media"
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                target?.subtitle.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        if (castState?.kind != "i" && (durSec > 0 || castState?.title != null)) {
            var dragging by remember(castState?.title) { mutableStateOf<Float?>(null) }
            val maxDur = durSec.coerceAtLeast(1).toFloat()
            val shown = (dragging ?: livePosSec).coerceIn(0f, maxDur)
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = shown,
                    enabled = durSec > 0,
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { pos ->
                            livePosSec = pos
                            CastController.seekTo((pos * 1000L).toLong())
                        }
                        dragging = null
                    },
                    valueRange = 0f..maxDur,
                    modifier = Modifier.height(28.dp),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatClock(shown.toInt()), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatClock(durSec), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (caps.volumeButtons) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        CastController.toggleMute()
                    },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = if (isMuted) scheme.primary else scheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (isMuted) VolumeOffIcon else VolumeUpIcon,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = if (isMuted) scheme.onPrimary else scheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            if (isMuted) "Unmute" else "Mute",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isMuted) scheme.onPrimary else scheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenPlaylist()
                },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(18.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(PlaylistIcon, contentDescription = "Playlist", tint = scheme.onSurface, modifier = Modifier.size(20.dp))
                    Text("Playlist", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PlaylistSheetOverlay(
    target: RemoteTarget?,
    shareUrl: String?,
    onRemote: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val castPlaylist by CastController.playlist.collectAsStateWithLifecycle()
    val castIndex by CastController.currentIndex.collectAsStateWithLifecycle()
    val devices by PairingManager.devices.collectAsStateWithLifecycle()
    val sharedVideos by produceState<List<PickerVideo>?>(initialValue = null, target?.id, devices) {
        value = withContext(Dispatchers.IO) {
            queryVideos(context).filter {
                ShareSettings.isAllowed(it.id, it.bucketId) &&
                    (target !is RemoteTarget.Web || PairingManager.isVideoAllowedForDevice(target.remote.deviceId, it.id))
            }
        }
    }

    var editingCastQueue by rememberSaveable(target?.id) { mutableStateOf(false) }
    var selectedCastIds by remember(castPlaylist, editingCastQueue) {
        mutableStateOf(castPlaylist.map { it.id }.toSet())
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = false, onClick = {}),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 42.dp, height = 4.dp)
                    .background(scheme.outlineVariant, RoundedCornerShape(2.dp)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Playlist", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (target is RemoteTarget.Cast && shareUrl != null) {
                        TextButton(onClick = { editingCastQueue = !editingCastQueue }) {
                            Text(if (editingCastQueue) "View queue" else "Select videos", color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = onDismiss) { Text("Close", color = scheme.primary) }
                }
            }

            if (target is RemoteTarget.Cast && editingCastQueue) {
                val list = sharedVideos
                if (list == null) {
                    Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = scheme.primary)
                    }
                } else if (list.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                        Text("No shared videos found.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(list.size, key = { list[it].id }, contentType = { "playlist_row" }) { idx ->
                            val video = list[idx]
                            val checked = video.id in selectedCastIds
                            PlaylistRow(
                                title = video.name,
                                active = checked,
                                onClick = {
                                    selectedCastIds = if (checked) selectedCastIds - video.id else selectedCastIds + video.id
                                },
                            )
                        }
                    }
                }
            } else if (target is RemoteTarget.Cast && castPlaylist.isNotEmpty()) {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(castPlaylist.size, key = { idx -> "${castPlaylist[idx].id}_$idx" }, contentType = { "playlist_row" }) { idx ->
                        val item = castPlaylist[idx]
                        PlaylistRow(
                            title = item.name,
                            active = idx == castIndex,
                            onClick = {
                                CastController.playAt(idx, context)
                                onDismiss()
                            },
                        )
                    }
                }
            } else {
                val list = sharedVideos
                if (list == null) {
                    Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = scheme.primary)
                    }
                } else if (list.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                        Text("No shared videos found.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    val currentTitle = when (target) {
                        is RemoteTarget.Web -> target.remote.title
                        is RemoteTarget.Cast -> target.state.title.orEmpty()
                        else -> ""
                    }
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(list.size, key = { list[it].id }, contentType = { "playlist_row" }) { idx ->
                            val video = list[idx]
                            val active = currentTitle.isNotBlank() && video.name == currentTitle
                            PlaylistRow(
                                title = video.name,
                                active = active,
                                onClick = {
                                    when (target) {
                                        is RemoteTarget.Web -> onRemote(target.remote.deviceId, "play:${video.id}")
                                        is RemoteTarget.Cast -> if (shareUrl != null) {
                                            CastController.cast(context, video.id, video.name, shareUrl)
                                        }
                                        else -> Unit
                                    }
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }

            if (target is RemoteTarget.Cast && editingCastQueue && shareUrl != null) {
                val chosen = sharedVideos.orEmpty()
                    .filter { it.id in selectedCastIds }
                    .map { CastController.CastItem(it.id, it.name, "v") }
                Button(
                    onClick = {
                        CastController.castPlaylist(context, chosen, 0, shareUrl)
                        editingCastQueue = false
                        onDismiss()
                    },
                    enabled = chosen.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (chosen.isEmpty()) "Select videos to cast" else "Play ${chosen.size} selected", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    title: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (active) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceContainerHigh,
        border = if (active) BorderStroke(1.dp, scheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                if (active) Icons.Filled.PlayArrow else PlaylistIcon,
                contentDescription = null,
                tint = if (active) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VerticalTouchSlider(
    fraction: Float,
    onStepUp: () -> Unit,
    onStepDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var dragAcc by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = modifier
            .width(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceContainerHighest)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { dragAcc = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragAcc += dragAmount
                        if (dragAcc < -28f) {
                            dragAcc = 0f
                            onStepUp()
                        } else if (dragAcc > 28f) {
                            dragAcc = 0f
                            onStepDown()
                        }
                    },
                )
            }
            .padding(3.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(onClick = onStepUp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(scheme.primary, RoundedCornerShape(9.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(onClick = onStepDown),
            )
        }
    }
}

@Composable
private fun NumpadLowerCard(
    showDpadButton: Boolean = true,
    onKey: (Int, Boolean) -> Unit,
    onBackToDpad: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val digitKeys = mapOf(
        "0" to TvKey.DIGIT_0, "1" to TvKey.DIGIT_1, "2" to TvKey.DIGIT_2,
        "3" to TvKey.DIGIT_3, "4" to TvKey.DIGIT_4, "5" to TvKey.DIGIT_5,
        "6" to TvKey.DIGIT_6, "7" to TvKey.DIGIT_7, "8" to TvKey.DIGIT_8,
        "9" to TvKey.DIGIT_9,
    )
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(if (showDpadButton) "D-Pad" else "MENU", "0", "OK"),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainer)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 4 Color buttons matching the 4 dots on "123"
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(
                Color(0xFFE53935) to TvKey.PROG_RED,
                Color(0xFFFDD835) to TvKey.PROG_YELLOW,
                Color(0xFF43A047) to TvKey.PROG_GREEN,
                Color(0xFF1E88E5) to TvKey.PROG_BLUE,
            ).forEach { (color, key) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(color)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onKey(key, false)
                        },
                )
            }
        }

        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { label ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (label) {
                                    "D-Pad" -> onBackToDpad()
                                    "MENU" -> onKey(TvKey.MENU, false)
                                    "OK" -> onKey(TvKey.OK, false)
                                    else -> digitKeys[label]?.let { onKey(it, false) }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ---- Bottom Bar (3 wide pills) -------------------------------------------------------------------

@Composable
private fun RemoteBottomBar(
    target: RemoteTarget?,
    caps: RemoteCapabilities,
    holdToTalk: Boolean,
    onKey: (Int, Boolean) -> Unit,
    onVoiceStart: () -> Boolean,
    onVoiceEnd: () -> Unit,
    onDictate: () -> Unit,
    onRemote: (String, String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (target) {
            is RemoteTarget.Tv -> {
                if (caps.back) {
                    BottomPillButton(
                        label = "Back",
                        onClick = { onKey(TvKey.BACK, false) },
                        onLongPress = { TvRemote.longPress(TvKey.BACK) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(UndoBackIcon, contentDescription = "Back", modifier = Modifier.size(22.dp))
                    }
                }

                if (caps.home) {
                    BottomPillButton(
                        label = "Home",
                        onClick = { onKey(TvKey.HOME, false) },
                        onLongPress = { TvRemote.longPress(TvKey.HOME) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(HomeOutlineIcon, contentDescription = "Home", modifier = Modifier.size(24.dp))
                    }
                }

                if (caps.voice) {
                    VoiceBottomPill(
                        holdToTalk = holdToTalk,
                        onHoldStart = onVoiceStart,
                        onHoldEnd = onVoiceEnd,
                        onDictate = onDictate,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    BottomPillButton(
                        label = "Menu",
                        onClick = { onKey(TvKey.MENU, false) },
                        onLongPress = { TvRemote.longPress(TvKey.MENU) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Menu, contentDescription = "Menu", modifier = Modifier.size(22.dp))
                    }
                }
            }
            is RemoteTarget.Cast -> {
                val streaming = target.state.playing || target.state.title != null
                BottomPillButton(
                    label = "Previous",
                    onClick = { CastController.prev() },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(SkipPreviousIcon, contentDescription = "Previous", modifier = Modifier.size(24.dp))
                }
                BottomPillButton(
                    label = "Stop",
                    onClick = { CastController.stop() },
                    modifier = Modifier.weight(1f),
                    containerColor = if (streaming) RemotePowerRed.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Icon(
                        StopSquareIcon,
                        contentDescription = "Stop",
                        tint = if (streaming) RemotePowerRed else LocalContentColor.current,
                        modifier = Modifier.size(22.dp),
                    )
                }
                BottomPillButton(
                    label = "Next",
                    onClick = { CastController.next() },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(SkipNextIcon, contentDescription = "Next", modifier = Modifier.size(24.dp))
                }
            }
            is RemoteTarget.Web -> {
                if (caps.back) {
                    BottomPillButton(
                        label = "Back",
                        onClick = { onRemote(target.remote.deviceId, "nav:back") },
                        modifier = Modifier.fillMaxWidth(0.45f),
                    ) {
                        Icon(UndoBackIcon, contentDescription = "Back", modifier = Modifier.size(22.dp))
                    }
                }
            }
            null -> Spacer(Modifier.height(48.dp))
        }
    }
}

// ---- Inputs Bottom Sheet Overlay -----------------------------------------------------------------

@Composable
private fun InputsSheetOverlay(
    targets: List<RemoteTarget>,
    activeTarget: RemoteTarget?,
    tvInputs: List<TvInput>,
    activeTvInputId: String?,
    onSelectTarget: (RemoteTarget) -> Unit,
    onSelectTvInput: (TvInput) -> Unit,
    onManageDevices: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = false, onClick = {}),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 42.dp, height = 4.dp)
                    .background(scheme.outlineVariant, RoundedCornerShape(2.dp)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (tvInputs.isNotEmpty()) "Inputs" else "Devices",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = onManageDevices) {
                    Text("Manage devices", color = scheme.primary)
                }
            }

            // Connected devices row (Chromecast, Web, TV)
            if (targets.size > 1 || (targets.isNotEmpty() && tvInputs.isEmpty())) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (tvInputs.isNotEmpty()) {
                        Text("Connected devices", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        targets.forEach { target ->
                            val selected = target.id == activeTarget?.id
                            val icon = when (target) {
                                is RemoteTarget.Cast -> CastIcon
                                is RemoteTarget.Web -> WebGlobeIcon
                                is RemoteTarget.Tv -> LiveTvIcon
                            }
                            InputCircleItem(
                                label = target.label,
                                icon = icon,
                                selected = selected,
                                connected = true,
                                onClick = { onSelectTarget(target) },
                            )
                        }
                    }
                }
            }

            // TV Ports / Inputs row
            if (tvInputs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (targets.size > 1) {
                        Text("${activeTarget?.label ?: "TV"} ports", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        tvInputs.forEach { input ->
                            val isSelected = input.id == activeTvInputId
                            val icon = when (input.kind) {
                                TvInput.InputKind.LIVE_TV -> LiveTvIcon
                                TvInput.InputKind.STB -> SetTopBoxIcon
                                TvInput.InputKind.HDMI, TvInput.InputKind.AV, TvInput.InputKind.OTHER -> HdmiPortIcon
                            }
                            InputCircleItem(
                                label = input.label,
                                icon = icon,
                                selected = isSelected,
                                connected = input.connected || isSelected,
                                onClick = { onSelectTvInput(input) },
                            )
                        }
                    }
                }
            }

            if (targets.isEmpty()) {
                Text(
                    "No devices connected yet. Tap \"Manage devices\" to connect a TV, Chromecast, or Web screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun InputCircleItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    connected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(74.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.size(64.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        when {
                            selected -> scheme.primary
                            connected -> scheme.surfaceContainerHighest
                            else -> scheme.surfaceContainer
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = when {
                        selected -> scheme.onPrimary
                        connected -> scheme.onSurface
                        else -> scheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.size(28.dp),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.TopStart)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Active", tint = scheme.primary, modifier = Modifier.size(14.dp))
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (connected || selected) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

// ---- Reusable Remote Building Blocks -------------------------------------------------------------

@Composable
private fun VolumePillOrSetup(
    caps: RemoteCapabilities,
    volume: TvRemote.VolumeState,
    onEnableVolume: () -> Unit,
    onVolUp: (repeating: Boolean) -> Unit,
    onVolDown: (repeating: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (caps.volumeButtons) {
        VerticalRockerTile(
            label = "VOL",
            topSymbol = "+",
            bottomSymbol = "−",
            onTop = onVolUp,
            onBottom = onVolDown,
            modifier = modifier,
        )
    } else if (caps.volumeSetup) {
        val scheme = MaterialTheme.colorScheme
        Surface(
            onClick = onEnableVolume,
            modifier = modifier,
            shape = RoundedCornerShape(22.dp),
            color = scheme.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                Text(
                    when (volume) {
                        is TvRemote.VolumeState.Waiting -> "Allow\non TV"
                        is TvRemote.VolumeState.Failed -> "Retry\nVol"
                        else -> "Enable\nVol"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun VerticalRockerTile(
    label: String,
    topSymbol: String,
    bottomSymbol: String,
    onTop: (repeating: Boolean) -> Unit,
    onBottom: (repeating: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RockerHalfHitArea(
                label = "$label up",
                symbol = topSymbol,
                onStep = onTop,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RockerHalfHitArea(
                label = "$label down",
                symbol = bottomSymbol,
                onStep = onBottom,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Composable
private fun RockerHalfHitArea(
    label: String,
    symbol: String,
    onStep: (repeating: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnStep by rememberUpdatedState(onStep)
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .background(if (pressed) scheme.surfaceContainerHighest else Color.Transparent)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick(label) { onStep(false); true }
            }
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnStep(false)
                        val held = scope.launch {
                            delay(350)
                            while (true) {
                                currentOnStep(true)
                                delay(150)
                            }
                        }
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressed = false
                            withContext(NonCancellable) { held.cancelAndJoin() }
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CircleRemoteButton(
    label: String,
    size: Dp,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(80), label = "circlePress")
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(containerColor, CircleShape)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick(label) { onClick(); true }
            }
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try { tryAwaitRelease() } finally { pressed = false }
                    },
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnClick()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

@Composable
private fun BottomPillButton(
    label: String,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable () -> Unit,
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(80), label = "pillPress")
    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(24.dp))
            .background(if (pressed) scheme.surfaceContainerHighest else containerColor)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick(label) { onClick(); true }
                if (onLongPress != null) onLongClick("$label, held") { onLongPress(); true }
            }
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try { tryAwaitRelease() } finally { pressed = false }
                    },
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnClick()
                    },
                    onLongPress = onLongPress?.let { _ ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnLongPress?.invoke()
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
            content()
        }
    }
}

@Composable
private fun VoiceBottomPill(
    holdToTalk: Boolean,
    onHoldStart: () -> Boolean,
    onHoldEnd: () -> Unit,
    onDictate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var down by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (down) 0.94f else 1f, tween(90), label = "voicePill")
    val label = if (holdToTalk) "Voice, hold and speak" else "Voice, tap and speak"
    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(24.dp))
            .background(if (listening) RemotePowerRed else scheme.surfaceContainerHigh)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick(label) { if (!holdToTalk) onDictate(); true }
            }
            .pointerInput(holdToTalk) {
                detectTapGestures(
                    onPress = {
                        down = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val started = holdToTalk && onHoldStart()
                        listening = started
                        try { tryAwaitRelease() } finally {
                            down = false
                            listening = false
                            if (started) onHoldEnd()
                        }
                    },
                    onTap = { if (!holdToTalk) onDictate() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AssistantLoopIcon, contentDescription = label, tint = Color.Unspecified, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun DpadDirectionHitArea(
    label: String,
    keyCode: Int,
    onKey: (Int, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .size(62.dp)
            .clip(CircleShape)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick(label) { onKey(keyCode, false); true }
            }
            .pointerInput(keyCode) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onKey(keyCode, false)
                        val held = scope.launch {
                            delay(350)
                            if (!TvRemote.holdStart(keyCode)) {
                                while (true) {
                                    onKey(keyCode, true)
                                    delay(130)
                                }
                            }
                        }
                        try {
                            tryAwaitRelease()
                        } finally {
                            withContext(NonCancellable) {
                                held.cancelAndJoin()
                                TvRemote.holdEnd(keyCode)
                            }
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ---- Devices / Connection Panel ------------------------------------------------------------------

@Composable
private fun DevicesPanel(
    state: TvRemote.State,
    activeTarget: RemoteTarget?,
    savedHost: String,
    found: List<TvRemote.FoundDevice>,
    saved: List<TvRemote.SavedTv>,
    scanning: Boolean,
    onWake: (address: String, mac: String?) -> Unit,
    onForget: (String) -> Unit,
    onOpenRemote: () -> Unit,
    onConnect: (String) -> Unit,
    onConnectAdb: (String) -> Unit,
    onSubmitPin: (String) -> Unit,
    onDisconnect: () -> Unit,
    onScan: () -> Unit,
) {
    val connecting = state is TvRemote.State.Connecting
    val needsPin = state as? TvRemote.State.NeedsPin
    val androidTvCode = needsPin?.androidTv == true
    val pinLength = if (androidTvCode) 6 else 4
    var pin by rememberSaveable(needsPin != null) { mutableStateOf("") }

    var showManualDialog by rememberSaveable { mutableStateOf(false) }
    var manualHost by rememberSaveable { mutableStateOf(savedHost) }

    var macFor by rememberSaveable { mutableStateOf<String?>(null) }
    macFor?.let { address ->
        var mac by rememberSaveable(address) { mutableStateOf(saved.firstOrNull { it.address == address }?.mac.orEmpty()) }
        val valid = WakeOnLan.normalize(mac) != null
        AlertDialog(
            onDismissRequest = { macFor = null },
            title = { Text("Turn on $address", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Type the TV's MAC address once (in the TV's network settings, like aa:bb:cc:dd:ee:ff). " +
                            "The TV must allow being turned on from the network (Wake-on-LAN).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = mac,
                        onValueChange = { mac = it.take(17) },
                        label = { Text("MAC address") },
                        singleLine = true,
                        isError = mac.isNotEmpty() && !valid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { onWake(address, mac); macFor = null }, enabled = valid) { Text("Turn on") } },
            dismissButton = { TextButton(onClick = { macFor = null }) { Text("Cancel") } },
        )
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("Connect TV by IP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "If your TV was not automatically detected on Wi-Fi, enter its IP address from the TV's network settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = manualHost,
                        onValueChange = { manualHost = it.trim() },
                        label = { Text("TV IP address") },
                        placeholder = { Text("192.168.1.50") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (TvRemote.adbSupported) {
                        TextButton(
                            onClick = {
                                onConnectAdb(manualHost)
                                showManualDialog = false
                            },
                            enabled = manualHost.isNotBlank(),
                        ) { Text("Connect via ADB (developer mode)") }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onConnect(manualHost); showManualDialog = false }, enabled = manualHost.isNotBlank()) {
                    Text("Connect")
                }
            },
            dismissButton = { TextButton(onClick = { showManualDialog = false }) { Text("Cancel") } },
        )
    }

    val scheme = MaterialTheme.colorScheme
    if (connecting || needsPin != null) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerLow,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (connecting) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.size(72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = 3.dp,
                            color = scheme.primary,
                            trackColor = scheme.primaryContainer.copy(alpha = 0.4f),
                        )
                        Surface(
                            modifier = Modifier.size(52.dp),
                            shape = CircleShape,
                            color = scheme.primaryContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    RemoteIcon,
                                    contentDescription = null,
                                    tint = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            if (state.viaAdb || state.needsAllow) "Waiting for TV approval" else "Connecting to TV…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when {
                                state.viaAdb -> "Look at the TV and choose Allow (tick \"Always allow\")."
                                state.needsAllow -> "Look at the TV and choose Allow when it asks to connect."
                                else -> "Establishing connection on Wi-Fi…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    OutlinedButton(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Cancel")
                    }
                }
            } else if (needsPin != null) {
                val pinFocus = LocalFocusManager.current
                val pinKeyboard = LocalSoftwareKeyboardController.current
                StatusPill("Waiting for code", scheme.primary, pulsing = true)
                Text(
                    if (androidTvCode) "Look at the TV: it shows a 6-character code. Type it here."
                    else "Look at the TV: it shows a 4-digit code. Type it here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { typed ->
                        pin = if (androidTvCode) {
                            typed.filter { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' }.take(pinLength).uppercase()
                        } else {
                            typed.filter { it in '0'..'9' }.take(pinLength)
                        }
                    },
                    label = { Text("Code from the TV", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    isError = needsPin.error != null,
                    supportingText = needsPin.error?.let { message -> { Text(message, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (androidTvCode) KeyboardType.Ascii else KeyboardType.NumberPassword,
                        capitalization = if (androidTvCode) KeyboardCapitalization.Characters else KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        pinFocus.clearFocus(force = true)
                        pinKeyboard?.hide()
                        onSubmitPin(pin)
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            pinFocus.clearFocus(force = true)
                            pinKeyboard?.hide()
                            onSubmitPin(pin)
                        },
                        enabled = pin.length == pinLength,
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Pair") }
                    OutlinedButton(
                        onClick = {
                            pinFocus.clearFocus(force = true)
                            pinKeyboard?.hide()
                            onDisconnect()
                        },
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Cancel") }
                }
            }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Highlighted connected device card (tap to re-open floating remote)
            if (activeTarget != null) {
                Surface(
                    onClick = onOpenRemote,
                    shape = RoundedCornerShape(20.dp),
                    color = LiveGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.5.dp, LiveGreen.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatusDot(color = LiveGreen, pulsing = true)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                activeTarget.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Connected · Tap to open remote",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiveGreen,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (state is TvRemote.State.Connected) {
                            TextButton(onClick = onDisconnect) {
                                Text("Disconnect", color = RemotePowerRed, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { showManualDialog = true }) {
                    Text("Add TV by IP", color = scheme.onSurfaceVariant)
                }
                IconButton(
                    onClick = { if (!scanning) onScan() },
                    enabled = !scanning,
                ) {
                    if (scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Scan Wi-Fi for TVs", tint = scheme.primary)
                    }
                }
            }

            found.forEach { device ->
                TvDeviceCard(
                    name = device.kind ?: "Smart TV",
                    subtitle = "On Wi-Fi · Tap to connect",
                    primary = false,
                    onClick = { onConnect(device.address) },
                )
            }

            if (scanning) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = scheme.primary)
                    Text("Searching for TVs on Wi-Fi…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            (state as? TvRemote.State.Failed)?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = scheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(modifier = Modifier.size(8.dp).background(scheme.onSurfaceVariant.copy(alpha = 0.6f), CircleShape))
                        Text(it.message, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(64.dp))
        }
    }
}

@Composable
private fun TvDeviceCard(
    name: String,
    subtitle: String,
    primary: Boolean,
    onClick: () -> Unit,
    onForget: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (primary) scheme.surfaceContainerHigh else scheme.surfaceContainer,
        border = BorderStroke(1.dp, if (primary) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(38.dp).background(scheme.surface, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(RemoteIcon, contentDescription = null, tint = if (primary) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onForget != null) {
                IconButton(onClick = onForget, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Forget saved TV", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}
