package app.natki.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.natki.mobile.core.Track
import app.natki.mobile.ui.theme.NatkiColors

@Composable
fun SearchScreen(
    state: NatkiUiState,
    currentTrackId: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = "Search",
            color = NatkiColors.Primary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
        )
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Songs, artists, or YouTube URL...", color = NatkiColors.TextMuted) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = NatkiColors.TextSecondary,
                )
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = {
                        onQueryChange("")
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear",
                            tint = NatkiColors.TextSecondary,
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NatkiColors.Surface,
                unfocusedContainerColor = NatkiColors.Surface,
                focusedBorderColor = NatkiColors.BorderStrong,
                unfocusedBorderColor = NatkiColors.Border,
                focusedTextColor = NatkiColors.TextPrimary,
                unfocusedTextColor = NatkiColors.TextPrimary,
                cursorColor = NatkiColors.Primary,
            ),
        )

        if (state.isSearching) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = NatkiColors.Primary, strokeWidth = 2.dp)
            }
        } else if (state.searchError != null) {
            Box(modifier = Modifier.padding(top = 16.dp)) {
                GlassCard {
                    Text(
                        text = state.searchError,
                        color = NatkiColors.ErrorText,
                        fontSize = 13.sp,
                    )
                }
            }
        } else if (state.searchResults.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (state.searchQuery.isBlank()) {
                        "Search millions of songs via natki-core"
                    } else {
                        "Press search to find matching songs"
                    },
                    color = NatkiColors.TextMuted,
                    fontSize = 13.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp),
                contentPadding = PaddingValues(bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(state.searchResults, key = { idx, t -> "${t.id}-$idx" }) { index, track ->
                    TrackRow(
                        track = track,
                        isActive = track.id == currentTrackId,
                        isLiked = track.id in state.likedIds,
                        onPlay = { onPlayQueue(state.searchResults, index) },
                        onToggleLike = { onToggleLike(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                    )
                }
            }
        }
    }
}
