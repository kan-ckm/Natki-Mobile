use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::{SystemTime, UNIX_EPOCH};

use futures_util::StreamExt;
use natki_core::library::{AppSettings, Library};
use natki_core::lyrics::models::LyricsQuery;
use natki_core::lyrics::service::LyricsService;
use natki_core::youtube::innertube::InnerTube;
use natki_core::youtube::models::{AlbumRef, ArtistRef, SongItem, YTItem};
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::{TcpListener, TcpStream};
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
    proxy_port: u16,
}

fn start_stream_proxy(rt: &Runtime, innertube: Arc<InnerTube>) -> Result<u16, NatkiError> {
    let listener = rt
        .block_on(TcpListener::bind("127.0.0.1:0"))
        .map_err(|e| NatkiError::Message {
            detail: format!("Could not bind local stream proxy: {e}"),
        })?;
    let port = listener.local_addr().map_err(|e| NatkiError::Message {
        detail: format!("Could not read local stream proxy port: {e}"),
    })?.port();

    rt.spawn(async move {
        loop {
            if let Ok((socket, _)) = listener.accept().await {
                let it = innertube.clone();
                tokio::spawn(async move {
                    let _ = handle_proxy_connection(socket, it).await;
                });
            }
        }
    });

    Ok(port)
}

async fn handle_proxy_connection(
    mut socket: TcpStream,
    innertube: Arc<InnerTube>,
) -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
    let mut buf = [0u8; 8192];
    let n = socket.read(&mut buf).await?;
    if n == 0 {
        return Ok(());
    }
    let request_str = String::from_utf8_lossy(&buf[..n]);
    let mut lines = request_str.lines();
    let first_line = lines.next().unwrap_or("");
    let mut parts = first_line.split_whitespace();
    let method = parts.next().unwrap_or("GET");
    let path = parts.next().unwrap_or("/");
    let is_head = method == "HEAD";

    let mut range_header: Option<String> = None;
    for line in lines {
        if line.is_empty() {
            break;
        }
        if let Some((k, v)) = line.split_once(':') {
            if k.trim().eq_ignore_ascii_case("range") {
                range_header = Some(v.trim().to_string());
            }
        }
    }

    let bare = path.split('?').next().unwrap_or(path);
    let Some(video_id) = bare.strip_prefix("/stream/").filter(|s| !s.is_empty()) else {
        let not_found = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
        socket.write_all(not_found.as_bytes()).await?;
        return Ok(());
    };

    let info = match innertube.cached_stream(video_id).await {
        Some(s) => s,
        None => match innertube.stream(video_id, true).await {
            Ok(s) => s,
            Err(err) => {
                let body = format!("stream unavailable: {err}");
                let head = format!(
                    "HTTP/1.1 502 Bad Gateway\r\nContent-Type: text/plain\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                    body.len()
                );
                socket.write_all(head.as_bytes()).await?;
                if !is_head {
                    socket.write_all(body.as_bytes()).await?;
                }
                return Ok(());
            }
        },
    };

    // Route through innertube.stream_http() so ExoPlayer uses the exact same IP family & headers
    let mut req = innertube.stream_http().get(&info.url);
    for (k, v) in &info.headers {
        req = req.header(k, v);
    }
    if let Some(ref r) = range_header {
        req = req.header("Range", r);
    }

    let upstream = req.send().await?;
    let status = upstream.status();
    let header_val = |name: &str| {
        upstream
            .headers()
            .get(name)
            .and_then(|v| v.to_str().ok())
            .map(str::to_string)
    };
    let content_type = header_val("content-type").unwrap_or_else(|| "audio/mp4".to_string());
    let content_length = header_val("content-length");
    let content_range = header_val("content-range");
    let mut head = format!(
        "HTTP/1.1 {} {}\r\nContent-Type: {}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n",
        status.as_u16(),
        status.canonical_reason().unwrap_or("OK"),
        content_type
    );
    if let Some(cl) = content_length {
        head.push_str(&format!("Content-Length: {cl}\r\n"));
    }
    if let Some(ref cr) = content_range {
        head.push_str(&format!("Content-Range: {cr}\r\n"));
    }
    head.push_str("\r\n");
    socket.write_all(head.as_bytes()).await?;

    if !is_head {
        let mut pos = response_start_offset(status.as_u16(), content_range.as_deref());
        let patch = info.patched_init.as_deref();
        let mut stream = upstream.bytes_stream();
        while let Some(chunk) = stream.next().await {
            let bytes = chunk?;
            let written = match (patch, pos) {
                (Some(p), Some(cur)) if cur < p.len() as u64 => {
                    let mut patched = bytes.to_vec();
                    apply_prefix_patch(&mut patched, cur, p);
                    socket.write_all(&patched).await
                }
                _ => socket.write_all(&bytes).await,
            };
            if written.is_err() {
                break;
            }
            if let Some(ref mut cur) = pos {
                *cur = cur.saturating_add(bytes.len() as u64);
            }
        }
    }

    Ok(())
}

fn response_start_offset(status: u16, content_range: Option<&str>) -> Option<u64> {
    match status {
        200 => Some(0),
        206 => {
            let rest = content_range?.trim().strip_prefix("bytes ")?;
            let (start, _) = rest.split_once('-')?;
            start.trim().parse::<u64>().ok()
        }
        _ => None,
    }
}

fn apply_prefix_patch(buf: &mut [u8], offset: u64, patch: &[u8]) {
    let Ok(start) = usize::try_from(offset) else {
        return;
    };
    if start >= patch.len() {
        return;
    }
    let overlap = buf.len().min(patch.len() - start);
    buf[..overlap].copy_from_slice(&patch[start..start + overlap]);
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
        let proxy_port = start_stream_proxy(&rt, innertube.clone())?;
        rt.block_on(innertube.set_proxy_port(proxy_port));
        let lyrics = LyricsService::new(innertube.clone());
        let library = Library::open(dir.join("Library.json"));
        Ok(Arc::new(Self {
            rt,
            innertube,
            library,
            lyrics,
            proxy_port,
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
        let (url, headers) = if info.is_hls {
            (
                info.url,
                info.headers
                    .into_iter()
                    .map(|(name, value)| HttpHeader { name, value })
                    .collect(),
            )
        } else {
            (
                format!("http://127.0.0.1:{}/stream/{}", self.proxy_port, video_id),
                Vec::new(),
            )
        };
        Ok(MobileStream {
            url,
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

    #[test]
    fn loopback_proxy_binds_and_returns_404_on_unknown_route() {
        use std::io::{Read, Write};
        let dir = temp_dir("proxy");
        let core = NatkiMobileCore::new(dir.to_string_lossy().into_owned()).unwrap();
        assert!(core.proxy_port > 0);
        let mut conn = std::net::TcpStream::connect(("127.0.0.1", core.proxy_port)).unwrap();
        conn.write_all(b"GET /unknown HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            .unwrap();
        let mut resp = String::new();
        conn.read_to_string(&mut resp).unwrap();
        assert!(resp.starts_with("HTTP/1.1 404"), "unexpected response: {resp}");
        let _ = std::fs::remove_dir_all(dir);
    }
}
