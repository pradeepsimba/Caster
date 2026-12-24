package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mano.algo.caster.remote.GamepadControl
import mano.algo.caster.remote.GamepadLayout
import mano.algo.caster.remote.GamepadOptions
import mano.algo.caster.remote.GamepadStyle
import mano.algo.caster.remote.Sensitivity
import mano.algo.caster.remote.SensorMode

// The menus of the controller screen: layouts, options (button names and the sensor) and the "add a control" list.

@Composable
internal fun BarButton(label: String, color: Color = Color.White, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = color, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** The list of layouts: pick one, edit, copy, delete, or make a new one for a game. */
@Composable
internal fun LayoutsPanel(
    active: String,
    layouts: List<GamepadLayout>,
    builtIn: String,
    onUse: (String) -> Unit,
    onEdit: (GamepadLayout) -> Unit,
    onCopy: (GamepadLayout) -> Unit,
    onDelete: (String) -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var newName by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PANEL,
        modifier = modifier.widthIn(max = 460.dp).fillMaxWidth(0.8f),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Game layouts", color = Color.White, fontWeight = FontWeight.SemiBold)
            LazyColumn(Modifier.heightIn(max = 150.dp)) {
                items(layouts, key = { it.name }) { l ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onUse(l.name) }, modifier = Modifier.weight(1f)) {
                            Text(
                                (if (l.name == active) "★ " else "☆ ") + l.name,
                                color = if (l.name == active) ACCENT else Color.White,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        TextButton(onClick = { onEdit(l) }) { Text(if (l.name == builtIn) "Customize" else "Edit", fontSize = 12.sp) }
                        TextButton(onClick = { onCopy(l) }) { Text("Copy", fontSize = 12.sp) }
                        if (l.name != builtIn) {
                            TextButton(onClick = {
                                if (confirm == l.name) {
                                    confirm = null
                                    onDelete(l.name)
                                } else {
                                    confirm = l.name
                                }
                            }) { Text(if (confirm == l.name) "Sure?" else "Delete", color = DANGER, fontSize = 12.sp) }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(GamepadLayout.MAX_NAME) },
                    singleLine = true,
                    label = { Text("New layout (the game's name)") },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    enabled = GamepadLayout.cleanName(newName) != null,
                    onClick = {
                        onCreate(newName)
                        newName = ""
                    },
                ) { Text("Create") }
            }
        }
    }
}

/** Button names (Xbox, PlayStation 5, Nintendo) and the motion sensor: what it does, how touchy it is, which way is which. */
@Composable
internal fun OptionsPanel(
    options: GamepadOptions,
    sensorMissing: Boolean,
    maxHeight: Dp,
    onChange: ((GamepadOptions) -> GamepadOptions) -> Unit,
    onRecenter: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PANEL,
        modifier = modifier.widthIn(max = 520.dp).fillMaxWidth(0.85f),
    ) {
        Column(
            Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Controller options", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onDone) { Text("Done", color = ACCENT) }
            }

            Section("Button names")
            Choices(GamepadStyle.entries, options.style, { it.title }) { picked -> onChange { it.copy(style = picked) } }
            Hint("Only the names change. Which key a button presses is chosen in the PC app (Gamepad page).")

            Section("Motion sensor")
            Choices(SensorMode.entries, options.sensor, { it.title }) { picked -> onChange { it.copy(sensor = picked) } }
            Hint(if (sensorMissing) "This phone has no rotation sensor." else options.sensor.hint)

            if (options.sensor != SensorMode.OFF) {
                Section("Sensitivity")
                Choices(Sensitivity.entries, options.sensitivity, { it.title }) { picked -> onChange { it.copy(sensitivity = picked) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Toggle("Flip left ↔ right", options.flipX, Modifier.weight(1f)) { on -> onChange { it.copy(flipX = on) } }
                    if (options.sensor != SensorMode.STEERING) {
                        Toggle("Flip up ↕ down", options.flipY, Modifier.weight(1f)) { on -> onChange { it.copy(flipY = on) } }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Hint("Hold the phone the way you play, then:", Modifier.weight(1f))
                    TextButton(onClick = onRecenter) { Text("Set as straight", color = ACCENT, fontSize = 13.sp) }
                }
            }
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, modifier = modifier)
}

/** A row of choices, one picked; plain boxes (no chip library) so it stays small. */
@Composable
private fun <T> Choices(values: List<T>, selected: T, title: (T) -> String, onPick: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        values.forEach { v ->
            val on = v == selected
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (on) ACCENT else Color.White.copy(alpha = 0.08f),
                modifier = Modifier.weight(1f).clickable { onPick(v) },
            ) {
                Text(
                    title(v),
                    color = if (on) Color.Black else Color.White,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (on) ACCENT else Color.White.copy(alpha = 0.08f),
        modifier = modifier.clickable { onChange(!on) },
    ) {
        Text(
            label,
            color = if (on) Color.Black else Color.White,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp).fillMaxWidth(),
        )
    }
}

/** "Add a control" while editing a layout; the names follow the chosen button style. */
@Composable
internal fun AddControlDialog(style: GamepadStyle, onPick: (GamepadControl) -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Add a control") },
        text = {
            LazyColumn(Modifier.heightIn(max = 260.dp)) {
                items(GamepadControl.entries.toList()) { control ->
                    Text(
                        style.title(control),
                        modifier = Modifier.fillMaxWidth().clickable { onPick(control) }.padding(vertical = 12.dp, horizontal = 4.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}
