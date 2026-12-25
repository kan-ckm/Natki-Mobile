package app.natki.mobile.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.natki.mobile.R
import app.natki.mobile.diag.NatkiLog
import app.natki.mobile.ui.theme.NatkiColors

@Composable
fun SettingsScreen(
    version: String,
    highQualityAudio: Boolean,
    update: UpdateUiState,
    onHighQualityChange: (Boolean) -> Unit,
    onIncludeBetaChange: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val logEntries by NatkiLog.entries.collectAsState()
    val lastCrash by NatkiLog.lastCrash.collectAsState()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = "Settings",
                color = NatkiColors.Primary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "High quality audio",
                            color = NatkiColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Request higher bitrate streams from natki-core",
                            color = NatkiColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Switch(
                        checked = highQualityAudio,
                        onCheckedChange = onHighQualityChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NatkiColors.OnPrimary,
                            checkedTrackColor = NatkiColors.Primary,
                            uncheckedThumbColor = NatkiColors.TextSecondary,
                            uncheckedTrackColor = NatkiColors.Surface,
                        ),
                    )
                }
            }
        }

        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Updates",
                        color = NatkiColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Installed: $version",
                        color = NatkiColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Include beta updates",
                                color = NatkiColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Receive pre-release beta-* builds from GitHub",
                                color = NatkiColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = update.includeBeta,
                            onCheckedChange = onIncludeBetaChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NatkiColors.OnPrimary,
                                checkedTrackColor = NatkiColors.Primary,
                                uncheckedThumbColor = NatkiColors.TextSecondary,
                                uncheckedTrackColor = NatkiColors.Surface,
                            ),
                        )
                    }
                    update.statusText?.let { status ->
                        Text(
                            text = status,
                            color = if (update.availableUpdate != null) NatkiColors.Primary else NatkiColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    update.error?.let { err ->
                        Text(
                            text = err,
                            color = NatkiColors.ErrorText,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    val available = update.availableUpdate
                    Button(
                        onClick = {
                            if (available != null) onOpenUpdateDialog() else onCheckForUpdates()
                        },
                        enabled = !update.isChecking && !update.isDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NatkiColors.Primary,
                            contentColor = NatkiColors.OnPrimary,
                        ),
                    ) {
                        if (update.isChecking) {
                            CircularProgressIndicator(
                                color = NatkiColors.OnPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Text(
                                text = if (available != null) "Update to ${available.tagName}" else "Check for updates",
                            )
                        }
                    }
                }
            }
        }

        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Diagnostics & Logs",
                        color = NatkiColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (!lastCrash.isNullOrBlank()) {
                            "Crash report captured from a previous session · ${logEntries.size} log entries"
                        } else {
                            "${logEntries.size} log entries recorded (tokens & cookies redacted)"
                        },
                        color = if (!lastCrash.isNullOrBlank()) NatkiColors.ErrorText else NatkiColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = onOpenDiagnostics,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NatkiColors.Surface,
                            contentColor = NatkiColors.Primary,
                        ),
                    ) {
                        Text("View logs")
                    }
                }
            }
        }

        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                                .border(1.dp, NatkiColors.Border, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.natki_logo),
                                contentDescription = "Natki logo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = "Natki Mobile",
                            color = NatkiColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = "Powered by natki-core v2.2.0 (InnerTube auto IPv6 ↔ IPv4 fallback & bot-check guards) + Media3 background playback.",
                        color = NatkiColors.TextMuted,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Coming in next betas",
                        color = NatkiColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "• Offline & Smart Downloads (LRU, Wi-Fi only)\n• Natki Link v2 pairing with Natki Desktop\n• Spotify / Apple Music / YouTube Music sync",
                        color = NatkiColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}
