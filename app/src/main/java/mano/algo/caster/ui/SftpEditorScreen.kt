package mano.algo.caster.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import mano.algo.caster.remote.SftpEntry
import mano.algo.caster.remote.SshSession

// VS Code Dark+ palette
private val VsBg = Color(0xFF1E1E1E)
private val VsHeader = Color(0xFF252526)
private val VsToolbar = Color(0xFF2D2D30)
private val VsBorder = Color(0xFF3C3C3C)
private val VsGutter = Color(0xFF858585)
private val VsText = Color(0xFFD4D4D4)
private val VsStatusBlue = Color(0xFF007ACC)
private val VsKeyword = Color(0xFF569CD6)
private val VsString = Color(0xFFCE9178)
private val VsComment = Color(0xFF6A9955)
private val VsNumber = Color(0xFFB5CEA8)
private val VsKey = Color(0xFF9CDCFE)
private val VsDirtyDot = Color(0xFFE5C07B)

private val CODE_SYMBOLS = listOf("TAB", "{", "}", "(", ")", "[", "]", "\"", "'", "=", ":", ";", "/", "#")

/**
 * VS Code-inspired remote SFTP text/code editor with line numbers, syntax highlighting,
 * undo/redo, find & replace, symbol bar, and direct save back to the server.
 */
@Composable
fun SftpEditorScreen(
    entry: SftpEntry,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    readText: (suspend () -> Result<String>)? = null,
    writeText: (suspend (String) -> Result<Unit>)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember(entry.path) { mutableStateOf(true) }
    var loadError by remember(entry.path) { mutableStateOf<String?>(null) }
    var savedText by remember(entry.path) { mutableStateOf("") }
    var value by remember(entry.path) { mutableStateOf(TextFieldValue("")) }
    var saving by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val undoStack = remember(entry.path) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(entry.path) { mutableStateListOf<TextFieldValue>() }

    val isDirty = !loading && loadError == null && value.text != savedText
    val language = remember(entry.name) { detectLanguage(entry.name) }
    val syntaxTransform = remember(entry.name) { CodeSyntaxTransformation(entry.name) }

    LaunchedEffect(entry.path) {
        loading = true
        loadError = null
        val res = readText?.invoke() ?: SshSession.readTextFile(entry.path)
        res
            .onSuccess { rawContent ->
                val content = rawContent.replace("\r\n", "\n")
                savedText = content
                value = TextFieldValue(content)
                undoStack.clear()
                redoStack.clear()
                loading = false
            }
            .onFailure { err ->
                loadError = err.message ?: "Failed to open file"
                loading = false
            }
    }

    val requestClose = {
        if (isDirty) showUnsavedDialog = true else onClose()
    }

    BackHandler(onBack = requestClose)

    fun updateText(next: TextFieldValue, recordUndo: Boolean = true) {
        if (recordUndo && next.text != value.text) {
            if (undoStack.size >= 80) undoStack.removeAt(0)
            undoStack.add(value)
            redoStack.clear()
        }
        value = next
    }

    fun insertSnippet(snippet: String) {
        val text = value.text
        val sel = value.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, text.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, text.length)
        val inserted = if (snippet == "TAB") "  " else snippet
        val updated = text.substring(0, start) + inserted + text.substring(end)
        val newCursor = start + inserted.length
        updateText(TextFieldValue(updated, TextRange(newCursor)))
    }

    fun saveFile(closeAfter: Boolean = false) {
        if (saving) return
        saving = true
        scope.launch {
            val res = writeText?.invoke(value.text) ?: SshSession.writeTextFile(entry.path, value.text)
            saving = false
            if (res.isSuccess) {
                savedText = value.text
                Toast.makeText(context, "Saved ${entry.name}", Toast.LENGTH_SHORT).show()
                if (closeAfter) onClose()
            } else {
                Toast.makeText(
                    context,
                    "Save failed: ${res.exceptionOrNull()?.message}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val matches = remember(value.text, findQuery) {
        if (findQuery.isEmpty()) emptyList()
        else buildList {
            var idx = value.text.indexOf(findQuery, ignoreCase = true)
            while (idx >= 0) {
                add(idx until (idx + findQuery.length))
                idx = value.text.indexOf(findQuery, startIndex = idx + maxOf(1, findQuery.length), ignoreCase = true)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .background(VsBg),
    ) {
        // Top VS Code-style tab/header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VsHeader)
                .padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = requestClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close editor", tint = VsText)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = entry.name,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isDirty) {
                        Text("●", color = VsDirtyDot, fontSize = 12.sp)
                    }
                }
                Text(
                    text = entry.path,
                    color = VsGutter,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!loading && loadError == null) {
                TextButton(
                    enabled = undoStack.isNotEmpty(),
                    onClick = {
                        val prev = undoStack.removeAt(undoStack.lastIndex)
                        redoStack.add(value)
                        value = prev
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text("Undo", color = if (undoStack.isNotEmpty()) VsText else VsGutter, fontSize = 12.sp)
                }
                IconButton(onClick = { showFindBar = !showFindBar }) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "Find",
                        tint = if (showFindBar) VsStatusBlue else VsText,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Button(
                    enabled = isDirty && !saving,
                    onClick = { saveFile(closeAfter = false) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VsStatusBlue,
                        contentColor = Color.White,
                        disabledContainerColor = VsToolbar,
                        disabledContentColor = VsGutter,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    if (saving) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White, modifier = Modifier.size(14.dp))
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        HorizontalDivider(color = VsBorder)

        // Collapsible Find & Replace bar
        AnimatedVisibility(visible = showFindBar && !loading && loadError == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(VsHeader)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            activeMatchIdx = 0
                        },
                        placeholder = { Text("Find", color = VsGutter, fontSize = 12.sp) },
                        singleLine = true,
                        textStyle = TextStyle(color = VsText, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VsStatusBlue,
                            unfocusedBorderColor = VsBorder,
                            cursorColor = VsText,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (matches.isEmpty()) "0/0" else "${(activeMatchIdx % matches.size) + 1}/${matches.size}",
                        color = VsGutter,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    )
                    TextButton(
                        enabled = matches.isNotEmpty(),
                        onClick = {
                            val idx = ((activeMatchIdx - 1) + matches.size) % matches.size
                            activeMatchIdx = idx
                            val range = matches[idx]
                            value = value.copy(selection = TextRange(range.first, range.last + 1))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text("Prev", color = VsText, fontSize = 11.sp) }
                    TextButton(
                        enabled = matches.isNotEmpty(),
                        onClick = {
                            val idx = (activeMatchIdx + 1) % matches.size
                            activeMatchIdx = idx
                            val range = matches[idx]
                            value = value.copy(selection = TextRange(range.first, range.last + 1))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text("Next", color = VsText, fontSize = 11.sp) }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        placeholder = { Text("Replace", color = VsGutter, fontSize = 12.sp) },
                        singleLine = true,
                        textStyle = TextStyle(color = VsText, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VsStatusBlue,
                            unfocusedBorderColor = VsBorder,
                            cursorColor = VsText,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = matches.isNotEmpty(),
                        onClick = {
                            val idx = activeMatchIdx % matches.size
                            val range = matches[idx]
                            val nextText = value.text.replaceRange(range, replaceQuery)
                            updateText(TextFieldValue(nextText, TextRange(range.first + replaceQuery.length)))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) { Text("Replace", color = VsText, fontSize = 11.sp) }
                    TextButton(
                        enabled = matches.isNotEmpty(),
                        onClick = {
                            val nextText = value.text.replace(findQuery, replaceQuery, ignoreCase = true)
                            updateText(TextFieldValue(nextText, value.selection))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) { Text("All", color = VsText, fontSize = 11.sp) }
                }
                HorizontalDivider(color = VsBorder)
            }
        }

        // Main editor area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = VsStatusBlue, strokeWidth = 3.dp)
                        Text("Opening ${entry.name}…", color = VsGutter, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
                loadError != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(loadError ?: "Error", color = Color(0xFFE06C75), style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = onClose) { Text("Back") }
                    }
                }
                else -> {
                    val vScroll = rememberScrollState()
                    val hScroll = rememberScrollState()
                    val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }
                    val gutterText = remember(lineCount) {
                        (1..lineCount).joinToString("\n")
                    }
                    val gutterWidth = remember(lineCount) {
                        (lineCount.toString().length.coerceAtLeast(2) * 9 + 16).dp
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(vScroll),
                    ) {
                        // Line numbers gutter
                        Box(
                            modifier = Modifier
                                .width(gutterWidth)
                                .fillMaxHeight()
                                .background(VsBg)
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.TopEnd,
                        ) {
                            Text(
                                text = gutterText,
                                color = VsGutter,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(VsBorder),
                        )
                        // Code text field
                        BasicTextField(
                            value = value,
                            onValueChange = { updateText(it) },
                            textStyle = TextStyle(
                                color = VsText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                            ),
                            cursorBrush = SolidColor(Color(0xFFAEAFAD)),
                            visualTransformation = syntaxTransform,
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(hScroll)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        // Quick code symbol bar
        if (!loading && loadError == null) {
            HorizontalDivider(color = VsBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(VsToolbar)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CODE_SYMBOLS.forEach { sym ->
                    Surface(
                        onClick = { insertSnippet(sym) },
                        shape = RoundedCornerShape(7.dp),
                        color = VsHeader,
                        border = BorderStroke(1.dp, VsBorder),
                    ) {
                        Text(
                            text = sym,
                            color = VsText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        // VS Code bottom status bar
        val (cursorLine, cursorCol) = remember(value.text, value.selection) {
            cursorLineCol(value.text, value.selection.start)
        }
        val totalLines = remember(value.text) { value.text.count { it == '\n' } + 1 }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VsStatusBlue)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Ln $cursorLine, Col $cursorCol  ·  $totalLines lines",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
            )
            Text(
                text = "UTF-8  ·  $language",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
            )
        }
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("Unsaved changes") },
            text = { Text("Save changes to \"${entry.name}\" before closing?") },
            confirmButton = {
                Button(onClick = {
                    showUnsavedDialog = false
                    saveFile(closeAfter = true)
                }) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showUnsavedDialog = false }) { Text("Cancel") }
                    TextButton(onClick = {
                        showUnsavedDialog = false
                        onClose()
                    }) { Text("Discard") }
                }
            },
        )
    }
}

private fun cursorLineCol(text: String, offset: Int): Pair<Int, Int> {
    val safe = offset.coerceIn(0, text.length)
    var line = 1
    var lastNl = -1
    for (i in 0 until safe) {
        if (text[i] == '\n') {
            line++
            lastNl = i
        }
    }
    return line to (safe - lastNl)
}

private fun detectLanguage(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
    "py" -> "Python"
    "kt", "kts" -> "Kotlin"
    "java" -> "Java"
    "js", "mjs", "cjs" -> "JavaScript"
    "ts", "tsx" -> "TypeScript"
    "json" -> "JSON"
    "yml", "yaml" -> "YAML"
    "sh", "bash", "zsh" -> "Shell"
    "md" -> "Markdown"
    "xml", "html", "htm" -> "HTML/XML"
    "css", "scss" -> "CSS"
    "sql" -> "SQL"
    "toml", "ini", "conf", "cfg", "env", "properties" -> "Config"
    "c", "h", "cpp", "hpp" -> "C/C++"
    "rs" -> "Rust"
    "go" -> "Go"
    else -> "Plain Text"
}

/**
 * Lightweight regex-free VS Code Dark+ syntax highlighter preserving 1:1 character offsets.
 */
private class CodeSyntaxTransformation(fileName: String) : VisualTransformation {
    private val ext = fileName.substringAfterLast('.', "").lowercase()
    private val isJson = ext == "json"
    private val keywords = setOf(
        "fun", "val", "var", "if", "else", "for", "while", "when", "return", "class", "object", "interface",
        "import", "package", "def", "from", "as", "try", "except", "finally", "with", "async", "await",
        "function", "const", "let", "export", "default", "true", "false", "null", "None", "True", "False",
        "public", "private", "protected", "static", "void", "int", "string", "bool", "struct", "impl", "fn",
        "fi", "then", "elif", "esac", "case", "do", "done", "echo", "export", "local",
    )

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.length > 120_000) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val highlighted = buildAnnotatedString {
            append(raw)
            var i = 0
            val n = raw.length
            while (i < n) {
                val c = raw[i]
                when {
                    // Line comment // or #
                    (c == '/' && i + 1 < n && raw[i + 1] == '/') || c == '#' -> {
                        val end = raw.indexOf('\n', i).let { if (it < 0) n else it }
                        addStyle(SpanStyle(color = VsComment), i, end)
                        i = end
                    }
                    // Block comment /* */
                    c == '/' && i + 1 < n && raw[i + 1] == '*' -> {
                        val end = raw.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                        addStyle(SpanStyle(color = VsComment), i, end)
                        i = end
                    }
                    // String literal "..." or '...'
                    c == '"' || c == '\'' -> {
                        val quote = c
                        var j = i + 1
                        while (j < n) {
                            if (raw[j] == '\\') {
                                j += 2
                                continue
                            }
                            if (raw[j] == quote || raw[j] == '\n') {
                                if (raw[j] == quote) j++
                                break
                            }
                            j++
                        }
                        val end = j.coerceAtMost(n)
                        var k = end
                        while (k < n && raw[k].isWhitespace()) k++
                        val isKey = isJson && quote == '"' && k < n && raw[k] == ':'
                        addStyle(SpanStyle(color = if (isKey) VsKey else VsString), i, end)
                        i = end
                    }
                    // Numbers
                    c.isDigit() && (i == 0 || !raw[i - 1].isLetterOrDigit()) -> {
                        var j = i + 1
                        while (j < n && (raw[j].isDigit() || raw[j] == '.' || raw[j] == 'x' || raw[j] in 'a'..'f' || raw[j] in 'A'..'F')) j++
                        addStyle(SpanStyle(color = VsNumber), i, j)
                        i = j
                    }
                    // Identifiers / keywords
                    c.isLetter() || c == '_' -> {
                        var j = i + 1
                        while (j < n && (raw[j].isLetterOrDigit() || raw[j] == '_')) j++
                        val word = raw.substring(i, j)
                        if (word in keywords) {
                            addStyle(SpanStyle(color = VsKeyword, fontWeight = FontWeight.Medium), i, j)
                        }
                        i = j
                    }
                    else -> i++
                }
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
