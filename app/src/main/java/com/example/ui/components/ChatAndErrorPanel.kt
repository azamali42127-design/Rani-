package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.VoiceMessageEntity
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ErrorProblemReport(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val source: String,
    val stage: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val problemSummary: String = "",
    val whyItHappened: String = "",
    val easySolution: String = "",
    val isQuotaError: Boolean = false,
    val quotaResumeTimeText: String? = null,
    val quotaResumeAtEpochMs: Long? = null
)

sealed interface MessageSegment {
    data class TextBlock(val text: String) : MessageSegment
    data class CodeBlock(val language: String, val code: String) : MessageSegment
}

private val CODE_FENCE_REGEX = Regex("```([a-zA-Z0-9_+#.-]*)\\s*\\r?\\n([\\s\\S]*?)```")

/**
 * Splits a generated response into plain text segments and fenced code blocks
 * so code blocks can render with a one-click Copy Code button.
 */
fun parseMessageCodeSegments(raw: String): List<MessageSegment> {
    if (raw.isEmpty()) return emptyList()
    val segments = mutableListOf<MessageSegment>()
    var cursor = 0

    for (match in CODE_FENCE_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            val before = raw.substring(cursor, match.range.first).trim()
            if (before.isNotEmpty()) {
                segments.add(MessageSegment.TextBlock(before))
            }
        }
        val lang = match.groupValues[1].trim().ifEmpty { "code" }
        val code = match.groupValues[2].trimEnd('\r', '\n')
        segments.add(MessageSegment.CodeBlock(language = lang, code = code))
        cursor = match.range.last + 1
    }

    if (cursor < raw.length) {
        val tail = raw.substring(cursor)
        val unclosedIdx = tail.indexOf("```")
        if (unclosedIdx >= 0) {
            val before = tail.substring(0, unclosedIdx).trim()
            if (before.isNotEmpty()) {
                segments.add(MessageSegment.TextBlock(before))
            }
            val afterFence = tail.substring(unclosedIdx + 3)
            val firstNewline = afterFence.indexOf('\n')
            val lang = if (firstNewline >= 0) afterFence.substring(0, firstNewline).trim().ifEmpty { "code" } else "code"
            val code = if (firstNewline >= 0) afterFence.substring(firstNewline + 1).trimEnd('\r', '\n') else afterFence.trim()
            if (code.isNotEmpty()) {
                segments.add(MessageSegment.CodeBlock(language = lang, code = code))
            }
        } else {
            val trimmed = tail.trim()
            if (trimmed.isNotEmpty()) {
                segments.add(MessageSegment.TextBlock(trimmed))
            }
        }
    }

    return segments
}

fun buildFullErrorReportText(reports: List<ErrorProblemReport>): String {
    if (reports.isEmpty()) return "No errors recorded."
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return buildString {
        appendLine("Rani AI — Real-Time Error & Problem Report (${reports.size})")
        appendLine("=============================================")
        reports.forEachIndexed { idx, r ->
            appendLine("#${idx + 1} [${fmt.format(Date(r.timestampMs))}] ${r.title}")
            appendLine("Source: ${r.source} | Stage: ${r.stage}")
            if (r.problemSummary.isNotBlank()) appendLine("کیا مسئلہ ہے: ${r.problemSummary}")
            if (r.whyItHappened.isNotBlank()) appendLine("کیوں ہوا: ${r.whyItHappened}")
            if (r.easySolution.isNotBlank()) appendLine("حل کیا ہے: ${r.easySolution}")
            if (r.isQuotaError && !r.quotaResumeTimeText.isNullOrBlank()) {
                appendLine("کوٹا دوبارہ چالو ہونے کا وقت: ${r.quotaResumeTimeText}")
            }
            appendLine("Raw Error: ${r.detail}")
            appendLine()
        }
    }.trim()
}

@Composable
fun AssistantFormattedMessage(
    text: String,
    isError: Boolean = false,
    textFontSize: TextUnit = 16.sp,
    textLineHeight: TextUnit = 24.sp,
    onCopyCodeFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val segments = remember(text) { parseMessageCodeSegments(text) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (segments.isEmpty()) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = textFontSize,
                    lineHeight = textLineHeight,
                    fontWeight = FontWeight.Medium
                ),
                color = if (isError) LotusCoral else Color(0xFFF6F5FC)
            )
            return@Column
        }

        segments.forEachIndexed { index, segment ->
            when (segment) {
                is MessageSegment.TextBlock -> {
                    Text(
                        text = segment.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = textFontSize,
                            lineHeight = textLineHeight,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (isError) LotusCoral else Color(0xFFF6F5FC)
                    )
                }

                is MessageSegment.CodeBlock -> {
                    var copied by remember(segment.code) { mutableStateOf(false) }
                    LaunchedEffect(copied) {
                        if (copied) {
                            delay(1800L)
                            copied = false
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF090716),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generated_code_block_$index")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF15122D))
                                    .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = segment.language.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )

                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Rani Code (${segment.language})", segment.code))
                                        copied = true
                                        onCopyCodeFeedback("Code copied (${segment.language})")
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("copy_code_button_$index")
                                ) {
                                    Icon(
                                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy ${segment.language} code",
                                        tint = if (copied) EmeraldSuccess else ElectricCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (copied) "Copied!" else "Copy Code",
                                        color = if (copied) EmeraldSuccess else ElectricCyan,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            SelectionContainer {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = segment.code,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp
                                        ),
                                        color = Color(0xFFE5F6FF)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DedicatedChatView(
    messages: List<VoiceMessageEntity>,
    errorReports: List<ErrorProblemReport>,
    isThinking: Boolean,
    onSendMessage: (String) -> Unit,
    onOpenErrorReports: () -> Unit,
    onReplayVoice: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    val chronological = remember(messages) { messages.reversed() }
    val listState = rememberLazyListState()

    LaunchedEffect(chronological.size) {
        if (chronological.isNotEmpty()) {
            listState.animateScrollToItem(chronological.lastIndex)
        }
    }

    val sendAction = {
        val clean = draft.trim()
        if (clean.isNotEmpty()) {
            draft = ""
            onSendMessage(clean)
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF0E0C1E),
        border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.3f)),
        modifier = modifier
            .fillMaxSize()
            .testTag("dedicated_chat_panel")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF15122A))
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rani Chat",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF1F1A3F)
                    ) {
                        Text(
                            text = "${chronological.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (errorReports.isNotEmpty()) {
                    TextButton(
                        onClick = onOpenErrorReports,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chat_header_errors_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReportProblem,
                            contentDescription = "View ${errorReports.size} errors",
                            tint = LotusCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${errorReports.size}",
                            color = LotusCoral,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_dedicated_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close chat",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Live error strip inside chat
            val latestError = errorReports.firstOrNull()
            if (latestError != null) {
                Surface(
                    onClick = onOpenErrorReports,
                    color = CrimsonAlert.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, LotusCoral.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("chat_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Latest error",
                            tint = LotusCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${latestError.title} • ${latestError.source}",
                                style = MaterialTheme.typography.labelMedium,
                                color = LotusCoral,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = latestError.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFFD6D6),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Report",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Messages list
            if (chronological.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = ElectricCyan.copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Ask Rani anything or generate code",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFDAD7EE),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Code blocks include a one-click Copy Code button.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9C98B8)
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(chronological, key = { it.id }) { msg ->
                        ChatMessageBubble(
                            message = msg,
                            onReplayVoice = onReplayVoice,
                            onCopyFeedback = onCopyFeedback,
                            context = context
                        )
                    }
                    if (isThinking) {
                        item(key = "thinking_indicator") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = ElectricCyan,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Rani is responding…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ElectricCyan
                                )
                            }
                        }
                    }
                }
            }

            // Input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141129))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(
                            text = "Type a message or code request…",
                            color = Color(0xFF9C98B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = false,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendAction() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        cursorColor = ElectricCyan,
                        focusedContainerColor = Color(0xFF0A0818),
                        unfocusedContainerColor = Color(0xFF0A0818)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dedicated_chat_input")
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) ElectricCyan else Color(0xFF282346)
                ) {
                    IconButton(
                        onClick = sendAction,
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.testTag("dedicated_chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send message",
                            tint = if (draft.isNotBlank()) MidnightIndigo else Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: VoiceMessageEntity,
    onReplayVoice: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    context: Context
) {
    val isUser = message.isUser
    val isErr = !isUser && (
        message.actionBadge?.contains("fail", ignoreCase = true) == true ||
            message.actionBadge?.contains("error", ignoreCase = true) == true
        )
    val bitmap = remember(message.imagePath) {
        val path = message.imagePath
        if (path.isNullOrBlank()) null else runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = when {
                isUser -> Color(0xFF27345E)
                isErr -> Color(0xFF2C121D)
                else -> Color(0xFF17142E)
            },
            border = BorderStroke(
                1.dp,
                when {
                    isUser -> ElectricCyan.copy(alpha = 0.3f)
                    isErr -> LotusCoral.copy(alpha = 0.55f)
                    else -> Color.White.copy(alpha = 0.1f)
                }
            ),
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(if (isUser) 0.84f else 0.96f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isUser && !message.actionBadge.isNullOrBlank()) {
                    Text(
                        text = message.actionBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isErr) LotusCoral else ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = message.text.ifBlank { "Shared image" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 210.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                if (isUser) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                } else {
                    AssistantFormattedMessage(
                        text = message.text,
                        isError = isErr,
                        textFontSize = 15.sp,
                        textLineHeight = 22.sp,
                        onCopyCodeFeedback = onCopyFeedback
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Rani AI Reply", message.text))
                                onCopyFeedback("Response copied")
                            },
                            modifier = Modifier.testTag("chat_copy_response_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy response",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onReplayVoice(message.text) },
                            modifier = Modifier.testTag("chat_read_aloud_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Read aloud",
                                tint = ElectricCyan.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RealTimeErrorReportDialog(
    reports: List<ErrorProblemReport>,
    onCopyAll: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    liveDiagnostics: com.example.network.LiveModelDiagnostics? = null
) {
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF100E22),
            border = BorderStroke(1.dp, LotusCoral.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(min = 240.dp, max = 640.dp)
                .testTag("error_report_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.ReportProblem,
                            contentDescription = null,
                            tint = if (reports.isEmpty()) EmeraldSuccess else LotusCoral,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Real-Time Errors (${reports.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_error_report_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close error report",
                            tint = Color.White
                        )
                    }
                }

                if (liveDiagnostics != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF141830),
                        border = BorderStroke(
                            1.dp,
                            if (liveDiagnostics.lastCloseCode != null) LotusCoral.copy(alpha = 0.65f) else ElectricCyan.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_diagnostics_details_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Live Audio Model & API Details",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ElectricCyan
                            )
                            Text(
                                text = "Primary: ${liveDiagnostics.primaryModel} • Backup: ${liveDiagnostics.backupModel}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = "Active: ${liveDiagnostics.activeModel} • Last Working: ${liveDiagnostics.lastWorkingModel.ifBlank { "None verified yet" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFDAD7EE)
                            )
                            Text(
                                text = "Setup: ${liveDiagnostics.responseModality} only • Voice: ${liveDiagnostics.voiceName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB7B3D1)
                            )
                            Text(
                                text = "Key Source: ${liveDiagnostics.apiKeySource} (${liveDiagnostics.firebaseProject})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB7B3D1)
                            )
                            if (liveDiagnostics.lastCloseCode != null || liveDiagnostics.lastCloseReason.isNotBlank()) {
                                Text(
                                    text = "WS Close: code=${liveDiagnostics.lastCloseCode ?: "N/A"} — ${liveDiagnostics.lastCloseReason.ifBlank { "no reason" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LotusCoral
                                )
                            }
                            Text(
                                text = liveDiagnostics.discoveryStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9C98B8),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (reports.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No errors reported right now.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color(0xFFDAD7EE)
                            )
                            Text(
                                text = "Live API, server, and engine failures appear here immediately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9C98B8)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(reports, key = { it.id }) { report ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1D1120),
                                border = BorderStroke(1.dp, LotusCoral.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = report.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = LotusCoral,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = fmt.format(Date(report.timestampMs)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFCBB6BF),
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Text(
                                        text = "${report.source} • ${report.stage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (report.isQuotaError && !report.quotaResumeTimeText.isNullOrBlank()) {
                                        Text(
                                            text = "کوٹا دوبارہ چالو ہونے کا وقت: ${report.quotaResumeTimeText}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFFFD59E),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (report.problemSummary.isNotBlank()) {
                                        Text(
                                            text = "کیا مسئلہ ہے: ${report.problemSummary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFFFE5E8)
                                        )
                                    }
                                    if (report.whyItHappened.isNotBlank()) {
                                        Text(
                                            text = "کیوں ہوا: ${report.whyItHappened}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFFFE6BF)
                                        )
                                    }
                                    if (report.easySolution.isNotBlank()) {
                                        Text(
                                            text = "حل کیا ہے: ${report.easySolution}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ElectricCyan
                                        )
                                    }
                                    SelectionContainer {
                                        Text(
                                            text = report.detail,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                lineHeight = 18.sp
                                            ),
                                            color = Color(0xFFFFE5E8)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onClear,
                        enabled = reports.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("clear_error_reports_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear")
                    }
                    Button(
                        onClick = onCopyAll,
                        enabled = reports.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MidnightIndigo
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_all_error_reports_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Report", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
