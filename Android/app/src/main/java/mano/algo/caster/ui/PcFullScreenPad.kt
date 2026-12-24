package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import mano.algo.caster.remote.HidReports
import mano.algo.caster.remote.PcRemoteController
import mano.algo.caster.remote.PcReverseStream
import mano.algo.caster.remote.PcTools

/**
 * The touchpad over the whole screen, laid out like the remote desktop view: no system bars, the PC's picture edge to
 * edge and a small floating toolbar. The keyboard opens by itself when a text field gets the focus on the PC.
 */
@Composable
internal fun PcFullScreenPad(
    pcApp: Boolean,
    screenShown: Boolean,
    onClose: () -> Unit,
    pad: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Full screen is for seeing the PC, so show its picture, and put things back afterwards.
    DisposableEffect(Unit) {
        val turnedOn = pcApp && !PcReverseStream.screenActive.value
        if (turnedOn) PcReverseStream.setScreenActive(true, context)
        onDispose { if (turnedOn) PcReverseStream.setScreenActive(false, context) }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (window != null) {
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                window.setDimAmount(0f)
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, view).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        var keyboard by remember { mutableStateOf<PcKeyboardInputView?>(null) }
        var keyboardWanted by remember { mutableStateOf(false) }
        var barOpen by remember { mutableStateOf(true) }
        val textFocused by PcTools.textFocused.collectAsStateWithLifecycle()
        LaunchedEffect(textFocused) { keyboardWanted = textFocused }
        LaunchedEffect(keyboardWanted, keyboard) {
            val target = keyboard ?: return@LaunchedEffect
            val imm = target.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            if (keyboardWanted) {
                // The dialog's window needs a moment to take the focus before a keyboard can be asked for.
                delay(150)
                target.requestFocus()
                imm.showSoftInput(target, 0)
            } else {
                imm.hideSoftInputFromWindow(target.windowToken, 0)
            }
        }

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.fillMaxSize().imePadding()) {
                pad()
                AndroidView(
                    factory = { PcKeyboardInputView(it).also { created -> keyboard = created } },
                    modifier = Modifier.size(1.dp),
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).padding(8.dp),
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (barOpen) {
                            BarButton("Keyboard") { keyboardWanted = !keyboardWanted }
                            if (pcApp) {
                                BarButton(if (screenShown) "Hide screen" else "Screen") {
                                    PcReverseStream.setScreenActive(!screenShown, context)
                                }
                            }
                            BarButton("Left") { PcRemoteController.sendMouseClick(1) }
                            BarButton("Right") { PcRemoteController.sendMouseClick(2) }
                            BarButton("Esc") { PcRemoteController.sendKey(0, HidReports.KEY_ESC) }
                            BarButton("Exit", onClose)
                        }
                        BarButton(if (barOpen) "▲" else "▼ Controls") { barOpen = !barOpen }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Takes what the phone's keyboard types and sends it to the PC. */
private class PcKeyboardInputView(context: Context) : View(context) {
    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_NULL
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                text?.toString().orEmpty().split('\n').forEachIndexed { index, line ->
                    if (index > 0) PcRemoteController.sendKey(0, HidReports.KEY_ENTER)
                    if (line.isNotEmpty()) PcRemoteController.typeText(line)
                }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength.coerceAtLeast(1)) { PcRemoteController.sendKey(0, HidReports.KEY_BACKSPACE) }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) type(event)
                return true
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = type(event) || super.onKeyDown(keyCode, event)

    private fun type(event: KeyEvent): Boolean {
        val usage = when (event.keyCode) {
            KeyEvent.KEYCODE_DEL -> HidReports.KEY_BACKSPACE
            KeyEvent.KEYCODE_ENTER -> HidReports.KEY_ENTER
            KeyEvent.KEYCODE_TAB -> HidReports.KEY_TAB
            KeyEvent.KEYCODE_ESCAPE -> HidReports.KEY_ESC
            KeyEvent.KEYCODE_DPAD_UP -> HidReports.KEY_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> HidReports.KEY_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> HidReports.KEY_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> HidReports.KEY_RIGHT
            else -> {
                val character = event.unicodeChar
                if (character <= 0) return false
                PcRemoteController.typeText(String(Character.toChars(character)))
                return true
            }
        }
        PcRemoteController.sendKey(0, usage)
        return true
    }
}
