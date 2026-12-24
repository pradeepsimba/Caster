package mano.algo.caster.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.luminance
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

/** Syntax colours, in a light and a dark set so code stays readable on either app theme. */
private data class SyntaxColors(
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val key: Color,
)

private val DarkSyntax = SyntaxColors(
    keyword = Color(0xFF9D94FF),
    string = Color(0xFFFBBF24),
    comment = Color(0xFF7F8AA3),
    number = Color(0xFF34D399),
    key = Color(0xFF38BDF8),
)

private val LightSyntax = SyntaxColors(
    keyword = Color(0xFF4F3FE0),
    string = Color(0xFF9A4D00),
    comment = Color(0xFF5F687E),
    number = Color(0xFF047857),
    key = Color(0xFF0E7490),
)

private val CODE_SYMBOLS = listOf("TAB", "{", "}", "(", ")", "[", "]", "\"", "'", "=", ":", ";", "/", "#")

/**
 * Text/code editor for remote files (SFTP, FTP, WebDAV, SMB) in the app's theme: line numbers, syntax highlighting,
 * undo, find & replace, a symbol bar above the keyboard, and direct save back to the server.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val scheme = MaterialTheme.colorScheme
    val syntax = if (scheme.background.luminance() > 0.5f) LightSyntax else DarkSyntax

    var loading by remember(entry.path) { mutableStateOf(true) }
    var loadError by remember(entry.path) { mutableStateOf<String?>(null) }
    var savedText by remember(entry.path) { mutableStateOf("") }
    var value by remember(entry.path) { mutableStateOf(TextFieldValue("")) }
    var saving by remember { mutableStateOf(false) }
    var windowsLineEndings by remember(entry.path) { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val undoStack = remember(entry.path) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(entry.path) { mutableStateListOf<TextFieldValue>() }

    val isDirty = !loading && loadError == null && value.text != savedText
    val syntaxTransform = remember(entry.name, syntax) { CodeSyntaxTransformation(entry.name, syntax) }

    LaunchedEffect(entry.path) {
        loading = true
        loadError = null
        val res = readText?.invoke() ?: SshSession.readTextFile(entry.path)
        res
            .onSuccess { rawContent ->
                windowsLineEndings = "\r\n" in rawContent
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
        val sent = value.text // more may be typed while the server is writing
        val onDisk = if (windowsLineEndings) sent.replace("\n", "\r\n") else sent
        scope.launch {
            val res = writeText?.invoke(onDisk) ?: SshSession.writeTextFile(entry.path, onDisk)
            saving = false
            if (res.isSuccess) {
                savedText = sent
                Toast.makeText(context, "Saved ${entry.name}", Toast.LENGTH_SHORT).show()
                if (closeAfter && value.text == sent) onClose()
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
            .background(scheme.background),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = requestClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close editor", tint = scheme.onSurface)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = entry.name,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isDirty) {
                        Text("●", color = scheme.tertiary, fontSize = 12.sp)
                    }
                }
                Text(
                    text = entry.path,
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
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
                    Text("Undo")
                }
                IconButton(onClick = { showFindBar = !showFindBar }) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "Find",
                        tint = if (showFindBar) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Button(
                    enabled = isDirty && !saving,
                    onClick = { saveFile(closeAfter = false) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    if (saving) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        HorizontalDivider(color = scheme.outlineVariant)

        // Collapsible Find & Replace bar
        AnimatedVisibility(visible = showFindBar && !loading && loadError == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerLow)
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
                        placeholder = { Text("Find", fontSize = 12.sp) },
                        singleLine = true,
                        textStyle = TextStyle(color = scheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (matches.isEmpty()) "0/0" else "${(activeMatchIdx % matches.size) + 1}/${matches.size}",
                        color = scheme.onSurfaceVariant,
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
                    ) { Text("Prev", fontSize = 11.sp) }
                    TextButton(
                        enabled = matches.isNotEmpty(),
                        onClick = {
                            val idx = (activeMatchIdx + 1) % matches.size
                            activeMatchIdx = idx
                            val range = matches[idx]
                            value = value.copy(selection = TextRange(range.first, range.last + 1))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text("Next", fontSize = 11.sp) }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        placeholder = { Text("Replace", fontSize = 12.sp) },
                        singleLine = true,
                        textStyle = TextStyle(color = scheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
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
                    ) { Text("Replace", fontSize = 11.sp) }
                    TextButton(
                        enabled = matches.isNotEmpty(),
                        onClick = {
                            val nextText = value.text.replace(findQuery, replaceQuery, ignoreCase = true)
                            updateText(TextFieldValue(nextText, value.selection))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) { Text("All", fontSize = 11.sp) }
                }
                HorizontalDivider(color = scheme.outlineVariant)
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
                        CircularProgressIndicator(strokeWidth = 3.dp)
                        Text("Opening ${entry.name}…", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                loadError != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(loadError ?: "Error", color = scheme.error, style = MaterialTheme.typography.bodyMedium)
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
                                .background(scheme.surfaceContainerLow)
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.TopEnd,
                        ) {
                            Text(
                                text = gutterText,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(scheme.outlineVariant),
                        )
                        // Code text field
                        BasicTextField(
                            value = value,
                            onValueChange = { updateText(it) },
                            textStyle = TextStyle(
                                color = scheme.onSurface,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                            ),
                            cursorBrush = SolidColor(scheme.primary),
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

        // Quick code symbols, only while the keyboard is open
        if (!loading && loadError == null && WindowInsets.isImeVisible) {
            HorizontalDivider(color = scheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerLow)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CODE_SYMBOLS.forEach { sym ->
                    Surface(
                        onClick = { insertSnippet(sym) },
                        shape = MaterialTheme.shapes.extraSmall,
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = sym,
                            color = scheme.onSurface,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("Unsaved changes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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

/**
 * Lightweight regex-free syntax highlighter preserving 1:1 character offsets.
 */
private class CodeSyntaxTransformation(fileName: String, private val colors: SyntaxColors) : VisualTransformation {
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
                        addStyle(SpanStyle(color = colors.comment), i, end)
                        i = end
                    }
                    // Block comment /* */
                    c == '/' && i + 1 < n && raw[i + 1] == '*' -> {
                        val end = raw.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                        addStyle(SpanStyle(color = colors.comment), i, end)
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
                        addStyle(SpanStyle(color = if (isKey) colors.key else colors.string), i, end)
                        i = end
                    }
                    // Numbers
                    c.isDigit() && (i == 0 || !raw[i - 1].isLetterOrDigit()) -> {
                        var j = i + 1
                        while (j < n && (raw[j].isDigit() || raw[j] == '.' || raw[j] == 'x' || raw[j] in 'a'..'f' || raw[j] in 'A'..'F')) j++
                        addStyle(SpanStyle(color = colors.number), i, j)
                        i = j
                    }
                    // Identifiers / keywords
                    c.isLetter() || c == '_' -> {
                        var j = i + 1
                        while (j < n && (raw[j].isLetterOrDigit() || raw[j] == '_')) j++
                        val word = raw.substring(i, j)
                        if (word in keywords) {
                            addStyle(SpanStyle(color = colors.keyword, fontWeight = FontWeight.Medium), i, j)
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
