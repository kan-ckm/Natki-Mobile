use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::{SystemTime, UNIX_EPOCH};

use natki_core::library::{AppSettings, Library};
use natki_core::lyrics::models::LyricsQuery;
use natki_core::lyrics::service::LyricsService;
use natki_core::youtube::innertube::InnerTube;
use natki_core::youtube::models::{ArtistRef, AlbumRef, SongItem, YTItem};
use tokio::runtime::Runtime;
use uuid::Uuid;

uniffi::setup_scaffolding!();

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum NatkiError {
    // Avoid field name `message`, which collides with `kotlin.Throwable.message` in UniFFI Kotlin output
    #[error("{detail}")]
    Message { detail: String },
}

impl From<String> for NatkiError {
    fn from(detail: String) -> Self {
        Self::Message { detail }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct MobileSong {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_secs: Option<i64>,
    pub thumbnail: String,
    pub explicit: bool,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct MobileSection {
    pub id: String,
    pub title: String,
    pub songs: Vec<MobileSong>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct HttpHeader {
    pub name: String,
    pub value: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct MobileStream {
    pub url: String,
    pub codec: String,
    pub format_label: String,
    pub is_hls: bool,
    pub approx_duration_secs: Option<f64>,
    pub headers: Vec<HttpHeader>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct MobileLyricLine {
    pub time_ms: i64,
    pub text: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct MobileLyrics {
    pub provider_name: String,
    pub is_synced: bool,
    pub lines: Vec<MobileLyricLine>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct MobilePlaylist {
    pub id: String,
    pub name: String,
    pub song_count: u32,
    pub songs: Vec<MobileSong>,
}

fn song_to_mobile(song: &SongItem) -> MobileSong {
    MobileSong {
        id: song.id.clone(),
        title: song.title.clone(),
        artist: song.artist_names(),
        album: song
            .album
            .as_ref()
            .map(|a| a.name.clone())
            .unwrap_or_default(),
        duration_secs: song.duration,
        thumbnail: song.thumbnail.clone(),
        explicit: song.explicit,
    }
}

fn mobile_to_song(song: &MobileSong) -> SongItem {
    let artists = if song.artist.trim().is_empty() {
        Vec::new()
    } else {
        vec![ArtistRef {
            name: song.artist.clone(),
            id: None,
        }]
    };
    let album = if song.album.trim().is_empty() {
        None
    } else {
        Some(AlbumRef {
            name: song.album.clone(),
            id: String::new(),
        })
    };
    SongItem {
        id: song.id.clone(),
        title: song.title.clone(),
        artists,
        album,
        duration: song.duration_secs,
        thumbnail: song.thumbnail.clone(),
        explicit: song.explicit,
        music_video_type: None,
        source: None,
    }
}

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_millis() as i64
}

#[derive(uniffi::Object)]
pub struct NatkiMobileCore {
    rt: Runtime,
    innertube: Arc<InnerTube>,
    library: Arc<Library>,
    lyrics: Arc<LyricsService>,
}

#[uniffi::export]
impl NatkiMobileCore {
    #[uniffi::constructor]
    pub fn new(data_dir: String) -> Result<Arc<Self>, NatkiError> {
        let dir = PathBuf::from(&data_dir);
        std::fs::create_dir_all(&dir).map_err(|e| NatkiError::Message {
            detail: format!("Could not create data dir: {e}"),
        })?;
        let rt = tokio::runtime::Builder::new_multi_thread()
            .enable_all()
            .build()
            .map_err(|e| NatkiError::Message {
                detail: format!("Could not start async runtime: {e}"),
            })?;
        let innertube = InnerTube::new();
        let lyrics = LyricsService::new(innertube.clone());
        let library = Library::open(dir.join("Library.json"));
        Ok(Arc::new(Self {
            rt,
            innertube,
            library,
            lyrics,
        }))
    }

    pub fn app_version(&self) -> String {
        "beta-0.1".to_string()
    }

    pub fn home_feed(&self) -> Result<Vec<MobileSection>, NatkiError> {
        let page = self.rt.block_on(self.innertube.home(None))?;
        let mut sections = Vec::new();
        for section in page.sections {
            let section_id = section.id();
            let songs: Vec<MobileSong> = section
                .items
                .into_iter()
                .filter_map(|item| match item {
                    YTItem::Song(song) => Some(song_to_mobile(&song)),
                    _ => None,
                })
                .collect();
            if !songs.is_empty() {
                sections.push(MobileSection {
                    id: section_id,
                    title: section.title,
                    songs,
                });
            }
        }
        Ok(sections)
    }

    pub fn search_songs(&self, query: String) -> Result<Vec<MobileSong>, NatkiError> {
        let trimmed = query.trim();
        if trimmed.is_empty() {
            return Ok(Vec::new());
        }
        let result = self.rt.block_on(self.innertube.search(trimmed, "songs"))?;
        let songs = result
            .items
            .into_iter()
            .filter_map(|item| match item {
                YTItem::Song(song) => Some(song_to_mobile(&song)),
                _ => None,
            })
            .collect();
        Ok(songs)
    }

    pub fn resolve_stream(
        &self,
        video_id: String,
        high_quality: bool,
    ) -> Result<MobileStream, NatkiError> {
        let info = self
            .rt
            .block_on(self.innertube.stream(&video_id, high_quality))?;
        let headers = info
            .headers
            .into_iter()
            .map(|(name, value)| HttpHeader { name, value })
            .collect();
        Ok(MobileStream {
            url: info.url,
            codec: info.codec,
            format_label: info.format_label,
            is_hls: info.is_hls,
            approx_duration_secs: info.approx_duration,
            headers,
        })
    }

    pub fn get_lyrics(&self, song: MobileSong) -> Result<Option<MobileLyrics>, NatkiError> {
        let core_song = mobile_to_song(&song);
        let query = LyricsQuery::from_song(&core_song, core_song.duration, None);
        let providers = AppSettings::default().ordered_enabled_providers();
        let outcome = self
            .rt
            .block_on(self.lyrics.lyrics(query, &providers, false));
        Ok(outcome.best.map(|lyrics| {
            let lines = lyrics
                .lines
                .into_iter()
                .map(|line| MobileLyricLine {
                    time_ms: (line.time.max(0.0) * 1000.0).round() as i64,
                    text: line.text,
                })
                .collect();
            MobileLyrics {
                provider_name: lyrics.provider_name,
                is_synced: lyrics.is_synced,
                lines,
            }
        }))
    }

    pub fn toggle_like(&self, song: MobileSong) -> bool {
        self.rt
            .block_on(self.library.toggle_like(mobile_to_song(&song)))
    }

    pub fn is_liked(&self, song_id: String) -> bool {
        self.rt.block_on(self.library.is_liked(&song_id))
    }

    pub fn liked_songs(&self) -> Vec<MobileSong> {
        let mut liked = self.rt.block_on(self.library.all_liked());
        liked.sort_by_key(|(_, at)| std::cmp::Reverse(*at));
        liked
            .into_iter()
            .map(|(song, _)| song_to_mobile(&song))
            .collect()
    }

    pub fn record_play(&self, song: MobileSong) {
        self.rt
            .block_on(self.library.record_play(mobile_to_song(&song), now_ms()));
    }

    pub fn recent_songs(&self, limit: u32) -> Vec<MobileSong> {
        let listening = self.rt.block_on(self.library.listening());
        let mut plays = listening.plays;
        plays.sort_by_key(|(_, at)| std::cmp::Reverse(*at));
        let mut seen = HashSet::new();
        let mut out = Vec::new();
        for (song, _) in plays {
            if seen.insert(song.id.clone()) {
                out.push(song_to_mobile(&song));
                if out.len() >= limit as usize {
                    break;
                }
            }
        }
        out
    }

    pub fn playlists(&self) -> Vec<MobilePlaylist> {
        self.rt
            .block_on(self.library.own_playlists())
            .into_iter()
            .map(|(playlist, songs)| {
                let mobile_songs: Vec<MobileSong> = songs.iter().map(song_to_mobile).collect();
                MobilePlaylist {
                    id: playlist.id,
                    name: playlist.name,
                    song_count: mobile_songs.len() as u32,
                    songs: mobile_songs,
                }
            })
            .collect()
    }

    pub fn create_playlist(&self, name: String) -> MobilePlaylist {
        let trimmed = name.trim();
        let safe_name = if trimmed.is_empty() {
            "New playlist".to_string()
        } else {
            trimmed.to_string()
        };
        let id = Uuid::new_v4().to_string();
        let created = self
            .rt
            .block_on(self.library.create_playlist(id, safe_name, None, None));
        MobilePlaylist {
            id: created.id,
            name: created.name,
            song_count: 0,
            songs: Vec::new(),
        }
    }

    pub fn add_song_to_playlist(&self, playlist_id: String, song: MobileSong) {
        self.rt.block_on(
            self.library
                .add_all_to_playlist(vec![mobile_to_song(&song)], &playlist_id),
        );
    }

    pub fn delete_playlist(&self, playlist_id: String) {
        self.rt
            .block_on(self.library.delete_playlist(&playlist_id));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_dir(name: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("natki-ffi-test-{name}-{}", Uuid::new_v4()));
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    fn sample_song(id: &str, title: &str) -> MobileSong {
        MobileSong {
            id: id.to_string(),
            title: title.to_string(),
            artist: "Natki Artist".to_string(),
            album: "Demo Album".to_string(),
            duration_secs: Some(180),
            thumbnail: "https://example.com/cover.jpg".to_string(),
            explicit: false,
        }
    }

    #[test]
    fn library_operations_and_persistence_roundtrip() {
        let dir = temp_dir("library");
        let path = dir.to_string_lossy().into_owned();
        let song_a = sample_song("vidA", "Song A");
        let song_b = sample_song("vidB", "Song B");

        {
            let core = NatkiMobileCore::new(path.clone()).unwrap();
            assert_eq!(core.app_version(), "beta-0.1");
            assert!(!core.is_liked(song_a.id.clone()));

            assert!(core.toggle_like(song_a.clone()));
            assert!(core.is_liked(song_a.id.clone()));
            assert_eq!(core.liked_songs().len(), 1);
            assert_eq!(core.liked_songs()[0].id, "vidA");

            core.record_play(song_a.clone());
            std::thread::sleep(std::time::Duration::from_millis(2));
            core.record_play(song_b.clone());
            std::thread::sleep(std::time::Duration::from_millis(2));
            core.record_play(song_a.clone());
            let recent = core.recent_songs(10);
            assert_eq!(recent.len(), 2);
            assert_eq!(recent[0].id, "vidA");
            assert_eq!(recent[1].id, "vidB");

            let pl = core.create_playlist("  Focus  ".to_string());
            assert_eq!(pl.name, "Focus");
            core.add_song_to_playlist(pl.id.clone(), song_a.clone());
            core.add_song_to_playlist(pl.id.clone(), song_b.clone());
            let playlists = core.playlists();
            assert_eq!(playlists.len(), 1);
            assert_eq!(playlists[0].song_count, 2);
        }

        // Re-open the same data_dir to confirm Library.json persisted cleanly
        let reopened = NatkiMobileCore::new(path).unwrap();
        assert!(reopened.is_liked("vidA".to_string()));
        assert_eq!(reopened.playlists().len(), 1);
        let pl_id = reopened.playlists()[0].id.clone();
        reopened.delete_playlist(pl_id);
        assert!(reopened.playlists().is_empty());

        let _ = std::fs::remove_dir_all(dir);
    }

    #[test]
    fn empty_search_returns_immediately() {
        let dir = temp_dir("search");
        let core = NatkiMobileCore::new(dir.to_string_lossy().into_owned()).unwrap();
        let res = core.search_songs("   ".to_string()).unwrap();
        assert!(res.is_empty());
        let _ = std::fs::remove_dir_all(dir);
    }
}
