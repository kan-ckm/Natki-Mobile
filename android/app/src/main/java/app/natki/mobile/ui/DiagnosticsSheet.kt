package app.natki.mobile.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.natki.mobile.diag.LogCategory
import app.natki.mobile.diag.LogLevel
import app.natki.mobile.diag.LogRingBuffer
import app.natki.mobile.diag.NatkiLog
import app.natki.mobile.ui.theme.NatkiColors

private enum class LogFilter(val label: String) {
    ALL("All"),
    ERRORS("Errors"),
    PLAYBACK("Playback"),
    CORE("Core"),
    UPDATE("Update"),
    CRASH("Crash"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val entries by NatkiLog.entries.collectAsState()
    val lastCrash by NatkiLog.lastCrash.collectAsState()
    var filter by remember { mutableStateOf(LogFilter.ALL) }
    var expandCrash by remember { mutableStateOf(false) }

    val filtered = remember(entries, filter) {
        when (filter) {
            LogFilter.ALL -> entries
            LogFilter.ERRORS -> LogRingBuffer.filter(entries, errorsOnly = true)
            LogFilter.PLAYBACK -> LogRingBuffer.filter(entries, category = LogCategory.PLAYBACK)
            LogFilter.CORE -> LogRingBuffer.filter(entries, category = LogCategory.CORE)
            LogFilter.UPDATE -> LogRingBuffer.filter(entries, category = LogCategory.UPDATE)
            LogFilter.CRASH -> LogRingBuffer.filter(entries, category = LogCategory.CRASH)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.scrollToItem(filtered.lastIndex)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NatkiColors.Canvas,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(NatkiColors.BorderStrong),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Diagnostics & Logs",
                        color = NatkiColors.Primary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${filtered.size} / ${entries.size} entries · secrets redacted",
                        color = NatkiColors.TextMuted,
                        fontSize = 11.sp,
                    )
                }
            }

            if (!lastCrash.isNullOrBlank()) {
                val shape = RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(NatkiColors.ErrorSurface)
                        .border(1.dp, NatkiColors.ErrorText.copy(alpha = 0.35f), shape)
                        .clickable { expandCrash = !expandCrash }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (expandCrash) "Last crash report (tap to collapse)" else "Crash captured from previous session (tap to view)",
                        color = NatkiColors.ErrorText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (expandCrash) {
                        Text(
                            text = lastCrash.orEmpty().take(3000),
                            color = NatkiColors.TextPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 14.sp,
                            maxLines = 18,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LogFilter.entries.forEach { entry ->
                    FilterChip(
                        selected = filter == entry,
                        onClick = { filter = entry },
                        label = { Text(entry.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NatkiColors.Primary,
                            selectedLabelColor = NatkiColors.OnPrimary,
                            containerColor = NatkiColors.Surface,
                            labelColor = NatkiColors.TextSecondary,
                        ),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NatkiColors.Surface)
                    .border(1.dp, NatkiColors.Border, RoundedCornerShape(12.dp))
                    .padding(10.dp),
            ) {
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No matching logs yet.",
                            color = NatkiColors.TextMuted,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            val levelColor = when {
                                item.category == LogCategory.CRASH || item.level == LogLevel.ERROR -> NatkiColors.ErrorText
                                item.level == LogLevel.WARN -> NatkiColors.Primary
                                else -> NatkiColors.TextSecondary
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "${item.timestamp} [${item.level.name}/${item.category.name}]",
                                    color = levelColor,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = item.message,
                                    color = NatkiColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 14.sp,
                                )
                                if (!item.details.isNullOrBlank()) {
                                    Text(
                                        text = item.details,
                                        color = NatkiColors.TextMuted,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 13.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val report = NatkiLog.buildExportText(includeLastCrash = true)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Natki Diagnostics", report))
                            onFeedback("Diagnostics copied to clipboard")
                        },
                        enabled = entries.isNotEmpty() || !lastCrash.isNullOrBlank(),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = NatkiColors.Primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy", color = NatkiColors.Primary)
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                val file = NatkiLog.writeExportFile(context)
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "Natki Mobile diagnostics")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share diagnostics"))
                            }.onFailure { err ->
                                onFeedback("Could not share logs: ${err.message}")
                            }
                        },
                        enabled = entries.isNotEmpty() || !lastCrash.isNullOrBlank(),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = NatkiColors.Primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Share", color = NatkiColors.Primary)
                    }
                }
                TextButton(
                    onClick = {
                        NatkiLog.clear(context)
                        onFeedback("Logs cleared")
                    },
                    enabled = entries.isNotEmpty() || !lastCrash.isNullOrBlank(),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = NatkiColors.TextSecondary)
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", color = NatkiColors.TextSecondary)
                }
            }
        }
    }
}
