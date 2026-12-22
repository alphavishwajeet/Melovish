package com.melovish.player

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.images.ArtworkFactory
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

// =========================================================================
// 📌 ON-DEMAND HIGH-RES ALBUM ART FETCHER & MP3 EMBEDDING ENGINE
// =========================================================================

@Immutable
data class FetchedArtworkResult(
    val jpegBytes: ByteArray?,
    val sourceName: String = "",
    val errorMessage: String? = null
)

object AlbumArtFetcher {
    private const val USER_AGENT = "Melovish/1.0.3 (https://melovish.app)"

    fun isMp3Song(song: Song): Boolean {
        return song.path.lowercase(Locale.ENGLISH).endsWith(".mp3") ||
            song.audioFormat.equals("MP3", ignoreCase = true)
    }

    /**
     * Checks offline if an MP3 file has embedded artwork.
     */
    suspend fun hasEmbeddedArtwork(context: Context, song: Song): Boolean = withContext(Dispatchers.IO) {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, song.uri)
            val pic = mmr.embeddedPicture
            pic != null && pic.isNotEmpty()
        } catch (_: Exception) {
            false
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
    }

    /**
     * Strictly on-demand lookup: iTunes 600x600 first, then MusicBrainz Cover Art Archive fallback.
     * Only called when user explicitly taps "Fetch Album Art".
     */
    suspend fun fetchHighResArtwork(song: Song): FetchedArtworkResult = withContext(Dispatchers.IO) {
        val (cleanTitle, cleanArtist) = LyricsEngine.cleanTrackMetadata(song.title, song.artist)
        if (cleanTitle.isBlank()) {
            return@withContext FetchedArtworkResult(null, errorMessage = "Track title is empty.")
        }

        // Pass 1: iTunes Search API (fast, great for Bollywood, English, Punjabi, Old & Album songs)
        val queries = buildList {
            if (cleanArtist.isNotBlank()) add("$cleanTitle $cleanArtist")
            add(cleanTitle)
        }
        for (q in queries) {
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(q, "UTF-8")}&entity=song&limit=5&country=IN"
            val jsonStr = httpGetText(url) ?: continue
            val artUrl = parseItunesArtworkUrl(jsonStr)
            if (!artUrl.isNullOrBlank()) {
                val bytes = downloadAndNormalizeJpeg(artUrl)
                if (bytes != null) {
                    return@withContext FetchedArtworkResult(bytes, sourceName = "iTunes 600×600")
                }
            }
        }

        // Pass 2: MusicBrainz + Cover Art Archive fallback
        val mbQuery = if (cleanArtist.isNotBlank()) {
            "recording:\"$cleanTitle\" AND artist:\"$cleanArtist\""
        } else {
            "recording:\"$cleanTitle\""
        }
        val mbUrl = "https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(mbUrlSafe(mbQuery), "UTF-8")}&fmt=json&limit=3"
        val mbJson = httpGetText(mbUrl)
        if (!mbJson.isNullOrBlank()) {
            val releaseId = parseMusicBrainzReleaseId(mbJson)
            if (!releaseId.isNullOrBlank()) {
                val caaUrl = "https://coverartarchive.org/release/$releaseId/front-500"
                val bytes = downloadAndNormalizeJpeg(caaUrl)
                if (bytes != null) {
                    return@withContext FetchedArtworkResult(bytes, sourceName = "MusicBrainz Cover Art")
                }
            }
        }

        FetchedArtworkResult(null, errorMessage = "No matching cover found for \"$cleanTitle\".")
    }

    /**
     * Embeds JPEG artwork directly into the MP3 file using Jaudiotagger.
     * Uses a temp copy + ContentResolver write so it works cleanly with Android 11+ Scoped Storage.
     */
    suspend fun embedArtworkIntoMp3(
        context: Context,
        song: Song,
        jpegBytes: ByteArray
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val tempMp3 = File(context.cacheDir, "melovish_art_edit_${song.id}.mp3")
            val tempImg = File(context.cacheDir, "melovish_art_img_${song.id}.jpg")

            try {
                // 1. Copy original MP3 from MediaStore URI into cache
                context.contentResolver.openInputStream(song.uri)?.use { input ->
                    FileOutputStream(tempMp3).use { output -> input.copyTo(output) }
                } ?: error("Cannot read MP3 file")

                // 2. Write cover image to temp file and embed via Jaudiotagger
                FileOutputStream(tempImg).use { it.write(jpegBytes) }
                val audioFile = AudioFileIO.read(tempMp3)
                val tag = audioFile.tagOrCreateAndSetDefault
                tag.deleteArtworkField()
                val artwork = ArtworkFactory.createArtworkFromFile(tempImg)
                tag.setField(artwork)
                audioFile.commit()

                // 3. Write modified MP3 back to the original MediaStore URI
                context.contentResolver.openOutputStream(song.uri, "wt")?.use { out ->
                    tempMp3.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Write permission required for this MP3")
            } finally {
                try { if (tempMp3.exists()) tempMp3.delete() } catch (_: Exception) {}
                try { if (tempImg.exists()) tempImg.delete() } catch (_: Exception) {}
            }
            Unit
        }
    }

    private fun mbUrlSafe(q: String): String = q.replace("\n", " ").trim()

    private fun parseItunesArtworkUrl(jsonStr: String): String? {
        return try {
            val root = JSONObject(jsonStr)
            val results = root.optJSONArray("results") ?: return null
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val url100 = item.optString("artworkUrl100", "").trim()
                if (url100.isNotBlank()) {
                    return url100.replace("100x100bb", "600x600bb")
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseMusicBrainzReleaseId(jsonStr: String): String? {
        return try {
            val root = JSONObject(jsonStr)
            val recordings = root.optJSONArray("recordings") ?: return null
            for (i in 0 until recordings.length()) {
                val rec = recordings.optJSONObject(i) ?: continue
                val releases = rec.optJSONArray("releases") ?: continue
                if (releases.length() > 0) {
                    val id = releases.optJSONObject(0)?.optString("id", "")?.trim()
                    if (!id.isNullOrBlank()) return id
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGetText(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadAndNormalizeJpeg(urlString: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode !in 200..299) return null
            val rawBytes = conn.inputStream.use { it.readBytes() }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
            val scaled = if (bmp.width > 600 || bmp.height > 600) {
                Bitmap.createScaledBitmap(bmp, 600, 600, true).also {
                    if (it !== bmp) bmp.recycle()
                }
            } else bmp
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            scaled.recycle()
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

// =========================================================================
// 📌 MISSING-COVER FIXER SCREEN (MP3 ONLY, ON-DEMAND FETCH & EMBED)
// =========================================================================

@UnstableApi
@Composable
fun MissingCoverFixerScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    var isScanning by remember { mutableStateOf(true) }
    var missingMp3Songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var busySongId by remember { mutableStateOf<Long?>(null) }
    var pendingWriteSong by remember { mutableStateOf<Song?>(null) }
    var pendingWriteBytes by remember { mutableStateOf<ByteArray?>(null) }
    val fixedPreviewBitmaps = remember { mutableStateMapOf<Long, Bitmap>() }

    // Scoped Storage write confirmation launcher (ONLY triggered when user taps Fetch Album Art)
    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val song = pendingWriteSong
        val bytes = pendingWriteBytes
        pendingWriteSong = null
        pendingWriteBytes = null

        if (result.resultCode == Activity.RESULT_OK && song != null && bytes != null) {
            scope.launch {
                busySongId = song.id
                val embedRes = AlbumArtFetcher.embedArtworkIntoMp3(context, song, bytes)
                busySongId = null
                embedRes.onSuccess {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let {
                        fixedPreviewBitmaps[song.id] = it
                    }
                    missingMp3Songs = missingMp3Songs.filterNot { it.id == song.id }
                    manager.scanStorage()
                    Toast.makeText(context, "Cover embedded into ${song.title}!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Embed failed: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(context, "Permission cancelled — MP3 unchanged", Toast.LENGTH_SHORT).show()
        }
    }

    fun scanMissingMp3Covers() {
        scope.launch {
            isScanning = true
            val mp3s = manager.allSongs.filter { AlbumArtFetcher.isMp3Song(it) }
            val missing = ArrayList<Song>()
            for (s in mp3s) {
                if (!AlbumArtFetcher.hasEmbeddedArtwork(context, s)) {
                    missing.add(s)
                }
            }
            missingMp3Songs = missing
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        scanMissingMp3Covers()
    }

    fun handleFetchAndEmbed(song: Song) {
        if (busySongId != null) return
        manager.triggerHapticFeedback(true)
        busySongId = song.id
        scope.launch {
            val fetched = AlbumArtFetcher.fetchHighResArtwork(song)
            val bytes = fetched.jpegBytes
            if (bytes == null) {
                busySongId = null
                Toast.makeText(context, fetched.errorMessage ?: "No cover found", Toast.LENGTH_SHORT).show()
                return@launch
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Ask Android Scoped Storage write confirmation ONLY now that user tapped Fetch Album Art
                try {
                    pendingWriteSong = song
                    pendingWriteBytes = bytes
                    busySongId = null
                    val pi = MediaStore.createWriteRequest(context.contentResolver, listOf(song.uri))
                    writePermissionLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } catch (_: Exception) {
                    pendingWriteSong = null
                    pendingWriteBytes = null
                    busySongId = null
                    Toast.makeText(context, "Could not request MP3 write permission", Toast.LENGTH_SHORT).show()
                }
            } else {
                val embedRes = AlbumArtFetcher.embedArtworkIntoMp3(context, song, bytes)
                busySongId = null
                embedRes.onSuccess {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let {
                        fixedPreviewBitmaps[song.id] = it
                    }
                    missingMp3Songs = missingMp3Songs.filterNot { it.id == song.id }
                    manager.scanStorage()
                    Toast.makeText(context, "Cover embedded (${fetched.sourceName})!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Embed failed: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                GlassBackButton(isDark = isDark, onClick = onBack)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Missing-Cover Fixer", color = textColor, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = if (isScanning) "Scanning MP3 library..." else "${missingMp3Songs.size} MP3 track(s) missing cover art",
                        color = Color(0xFF64748B),
                        fontSize = 11.5.sp
                    )
                }
            }

            Button(
                onClick = {
                    manager.triggerHapticFeedback(false)
                    scanMissingMp3Covers()
                },
                enabled = !isScanning && busySongId == null,
                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                border = BorderStroke(1.1.dp, glassBorderBrush),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.pressScale()
            ) {
                Text("Rescan", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (isScanning) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = accent, strokeWidth = 3.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Checking MP3 files offline...", color = Color(0xFF64748B), fontSize = 13.sp)
                }
            }
        } else if (missingMp3Songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(bottom = 100.dp), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨", fontSize = 40.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("All MP3 Covers Look Great!", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Every MP3 track in your library already has embedded album art.",
                        color = Color(0xFF64748B),
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "art_fixer_info") {
                    Text(
                        text = "Tap Fetch on any MP3 to download crisp 600×600 cover art and embed it permanently into the file.",
                        color = Color(0xFF64748B),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                items(missingMp3Songs, key = { it.id }) { song ->
                    val isBusy = busySongId == song.id
                    val previewBmp = fixedPreviewBitmaps[song.id]?.takeIf { !it.isRecycled }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewBmp != null) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = song.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("🎵", fontSize = 20.sp)
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${if (song.artist.isNotBlank()) song.artist else "Unknown"} • MP3",
                                color = Color(0xFF64748B),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent)
                                .pressScale(enabled = busySongId == null)
                                .clickable(enabled = busySongId == null) { handleFetchAndEmbed(song) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("🌐 Fetch", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
