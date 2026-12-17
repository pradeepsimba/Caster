package mano.algo.caster.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mano.algo.caster.remote.ConnectionProfile
import mano.algo.caster.remote.TelnetSession
import mano.algo.caster.ui.theme.TelnetEmerald

/**
 * Full-screen Telnet / Raw TCP console session using [TelnetSession] and [TerminalBuffer].
 */
@Composable
fun TelnetScreen(
    state: TelnetSession.State,
    onDisconnect: () -> Unit,
    onReconnect: (ConnectionProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDisconnect)
    val snapshot by TelnetSession.terminal.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
            .imePadding(),
    ) {
        Surface(color = Color(0xFF141822)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDisconnect) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Disconnect", tint = Color.White)
                }
                val title = when (state) {
                    is TelnetSession.State.Connected -> "${state.profile.displayTitle()} (Telnet)"
                    is TelnetSession.State.Connecting -> "Connecting ${state.profile.host}:${state.profile.port}…"
                    is TelnetSession.State.Error -> "Telnet Error"
                    TelnetSession.State.Idle -> "Telnet"
                }
                Text(
                    title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp)) {
            when (state) {
                is TelnetSession.State.Connecting -> {
                    CircularProgressIndicator(color = TelnetEmerald, modifier = Modifier.align(Alignment.Center))
                }
                is TelnetSession.State.Error -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(state.message, color = Color(0xFFFCA5A5))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onReconnect(state.profile) }) { Text("Retry") }
                            TextButton(onClick = onDisconnect) { Text("Close", color = Color.White) }
                        }
                    }
                }
                is TelnetSession.State.Connected -> {
                    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(snapshot.lines.size) {
                        if (snapshot.lines.isNotEmpty()) {
                            listState.scrollToItem(snapshot.lines.lastIndex)
                        }
                    }
                    androidx.compose.foundation.lazy.LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(
                            count = snapshot.lines.size,
                            contentType = { "telnet_line" },
                        ) { idx ->
                            val lineText = remember(snapshot.lines[idx]) {
                                snapshot.lines[idx].asString().trimEnd()
                            }
                            Text(
                                text = lineText,
                                color = Color(0xFFE5E7EB),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
                TelnetSession.State.Idle -> Unit
            }
        }

        Surface(color = Color(0xFF141822)) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "Ctrl+C" to "\u0003",
                        "Ctrl+D" to "\u0004",
                        "Esc" to "\u001B",
                        "Tab" to "\t",
                        "Up" to "\u001B[A",
                        "Down" to "\u001B[B",
                        "Enter" to "\r\n",
                    ).forEach { (label, seq) ->
                        Surface(
                            onClick = { TelnetSession.send(seq) },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF232836),
                            contentColor = Color.White,
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                        cursorBrush = SolidColor(TelnetEmerald),
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xFF232836), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    Button(onClick = {
                        TelnetSession.send(input + "\r\n")
                        input = ""
                    }) { Text("Send") }
                }
            }
        }
    }
}
