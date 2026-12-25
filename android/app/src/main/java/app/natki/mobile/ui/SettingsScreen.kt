package app.natki.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.natki.mobile.ui.theme.NatkiColors

@Composable
fun SettingsScreen(
    version: String,
    highQualityAudio: Boolean,
    onHighQualityChange: (Boolean) -> Unit,
) {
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
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Natki Mobile",
                        color = NatkiColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Version: $version",
                        color = NatkiColors.TextSecondary,
                        fontSize = 13.sp,
                    )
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
