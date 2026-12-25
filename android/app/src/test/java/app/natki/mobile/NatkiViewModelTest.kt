package app.natki.mobile

import app.natki.mobile.core.HomeSection
import app.natki.mobile.core.LyricsData
import app.natki.mobile.core.NatkiCoreClient
import app.natki.mobile.core.ResolvedStream
import app.natki.mobile.core.Track
import app.natki.mobile.core.UserPlaylist
import app.natki.mobile.ui.NatkiViewModel
import app.natki.mobile.update.AppUpdater
import app.natki.mobile.update.AvailableUpdate
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NatkiViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun searchAndLikeSyncAcrossState() = runTest {
        val sample = Track(id = "abc", title = "Night Drive", artist = "Natki")
        val fake = FakeNatkiCoreClient(searchPool = listOf(sample))
        val vm = NatkiViewModel(fake)
        advanceUntilIdle()

        vm.submitSearch("Night")
        advanceUntilIdle()
        assertEquals(1, vm.state.value.searchResults.size)
        assertEquals("abc", vm.state.value.searchResults.first().id)

        vm.toggleLike(sample)
        advanceUntilIdle()
        assertTrue("abc" in vm.state.value.likedIds)
        assertEquals(1, vm.state.value.likedSongs.size)

        vm.toggleLike(sample)
        advanceUntilIdle()
        assertFalse("abc" in vm.state.value.likedIds)
        assertTrue(vm.state.value.likedSongs.isEmpty())
    }

    @Test
    fun playlistCreateAddAndDeleteUpdatesState() = runTest {
        val sample = Track(id = "t1", title = "Rain", artist = "Artist")
        val fake = FakeNatkiCoreClient()
        val vm = NatkiViewModel(fake)
        advanceUntilIdle()

        vm.createPlaylist("Focus")
        advanceUntilIdle()
        assertEquals(1, vm.state.value.playlists.size)
        val plId = vm.state.value.playlists.first().id

        vm.addTrackToPlaylist(plId, sample)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.playlists.first().songCount)

        vm.deletePlaylist(plId)
        advanceUntilIdle()
        assertTrue(vm.state.value.playlists.isEmpty())
    }

    @Test
    fun checkForUpdatesPublishesAvailableBetaRelease() = runTest {
        val expected = AvailableUpdate(
            tagName = "beta-0.2",
            title = "Natki Mobile beta-0.2",
            notes = "In-app auto-updater",
            apkName = "Natki-Mobile-beta-0.2-arm64-v8a.apk",
            apkUrl = "https://example.com/beta-0.2.apk",
            apkSizeBytes = 20_000_000L,
            sha256Url = "https://example.com/SHA256SUMS.txt",
        )
        val fakeUpdater = object : AppUpdater {
            override suspend fun checkForUpdate(
                currentVersion: String,
                includeBeta: Boolean,
            ): Result<AvailableUpdate?> = Result.success(expected)

            override suspend fun downloadAndVerify(
                update: AvailableUpdate,
                onProgress: (Float) -> Unit,
            ): Result<File> = Result.failure(UnsupportedOperationException("Not used in JVM unit test"))
        }

        val vm = NatkiViewModel(FakeNatkiCoreClient(), fakeUpdater, installedVersion = "beta-0.1")
        advanceUntilIdle()

        assertEquals("beta-0.2", vm.state.value.update.availableUpdate?.tagName)
        assertEquals("beta-0.1", vm.state.value.version)
    }

    private class FakeNatkiCoreClient(
        private val searchPool: List<Track> = emptyList(),
    ) : NatkiCoreClient {
        private val liked = linkedMapOf<String, Track>()
        private val recent = mutableListOf<Track>()
        private val storedPlaylists = linkedMapOf<String, UserPlaylist>()
        private var nextId = 1

        override suspend fun appVersion(): String = "beta-0.1"

        override suspend fun homeFeed(): Result<List<HomeSection>> = Result.success(emptyList())

        override suspend fun searchSongs(query: String): Result<List<Track>> =
            Result.success(searchPool.filter { it.title.contains(query, ignoreCase = true) })

        override suspend fun resolveStream(videoId: String, highQuality: Boolean): Result<ResolvedStream> =
            Result.failure(UnsupportedOperationException("Not needed in JVM unit test"))

        override suspend fun getLyrics(track: Track): Result<LyricsData?> = Result.success(null)

        override suspend fun toggleLike(track: Track): Boolean {
            return if (liked.containsKey(track.id)) {
                liked.remove(track.id)
                false
            } else {
                liked[track.id] = track
                true
            }
        }

        override suspend fun isLiked(songId: String): Boolean = liked.containsKey(songId)

        override suspend fun likedSongs(): List<Track> = liked.values.toList()

        override suspend fun recordPlay(track: Track) {
            recent.add(0, track)
        }

        override suspend fun recentSongs(limit: Int): List<Track> = recent.take(limit)

        override suspend fun playlists(): List<UserPlaylist> = storedPlaylists.values.toList()

        override suspend fun createPlaylist(name: String): UserPlaylist {
            val id = "pl-${nextId++}"
            val pl = UserPlaylist(id = id, name = name, songCount = 0, songs = emptyList())
            storedPlaylists[id] = pl
            return pl
        }

        override suspend fun addSongToPlaylist(playlistId: String, track: Track) {
            val existing = storedPlaylists[playlistId] ?: return
            val songs = existing.songs + track
            storedPlaylists[playlistId] = existing.copy(songCount = songs.size, songs = songs)
        }

        override suspend fun deletePlaylist(playlistId: String) {
            storedPlaylists.remove(playlistId)
        }
    }
}
