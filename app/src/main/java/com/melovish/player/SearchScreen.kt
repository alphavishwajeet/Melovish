package com.melovish.player

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

private val SearchBarShape = RoundedCornerShape(18.dp)
private val SearchCardShape20 = RoundedCornerShape(20.dp)
private val SearchCardShape18 = RoundedCornerShape(18.dp)
private val SearchRowShape16 = RoundedCornerShape(16.dp)
private val SearchPillShape14 = RoundedCornerShape(14.dp)
private val SearchChipShape12 = RoundedCornerShape(12.dp)
private val SearchThumbShape10 = RoundedCornerShape(10.dp)
private val SearchBadgeShape9 = RoundedCornerShape(9.dp)
private val QuickJumpScrimBrush = Brush.verticalGradient(
    listOf(Color.Transparent, Color(0x99000000), Color(0xE0000000))
)

// =========================================================================
// 📌 SMART COLLECTIONS & SEARCH MODELS
// =========================================================================

enum class SmartCollectionType(
    val title: String,
    val subtitle: String,
    val emoji: String,
    val tintHex: Long
) {
    MOST_PLAYED("Most Played", "Your top tracks", "🔥", 0xFFF97316L),
    FORGOTTEN_GEMS("Forgotten Gems", "Unplayed tracks", "💎", 0xFF06B6D4L),
    RECENTLY_ADDED("Recently Added", "Newest arrivals", "✨", 0xFF8B5CF6L),
    FAVOURITES("Favourites", "Hearted tracks", "❤️", 0xFFFF2A55L)
}

enum class SearchResultSortOrder(val label: String) {
    BEST_MATCH("Best Match"),
    MOST_PLAYED("Most Played"),
    A_TO_Z("A to Z"),
    DURATION("Duration"),
    FILE_SIZE("File Size")
}

fun computeSmartCollectionSongs(type: SmartCollectionType, songs: List<Song>): ImmutableList<Song> {
    return when (type) {
        SmartCollectionType.MOST_PLAYED -> songs
            .filter { it.playCount > 0 }
            .sortedWith(compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) })
        SmartCollectionType.FORGOTTEN_GEMS -> songs
            .filter { it.playCount == 0 }
            .sortedBy { it.title.lowercase(Locale.getDefault()) }
        SmartCollectionType.RECENTLY_ADDED -> songs
            .sortedByDescending { it.id }
            .take(120)
        SmartCollectionType.FAVOURITES -> songs
            .filter { it.isFavorite }
            .sortedBy { it.title.lowercase(Locale.getDefault()) }
    }.toImmutableList()
}

@Immutable
data class FolderSearchHit(
    val name: String,
    val songCount: Int,
    val totalSize: Long
)

@Immutable
data class AlbumSearchHit(
    val name: String,
    val songCount: Int,
    val sampleSongId: Long
)

@Immutable
data class UnifiedSearchResults(
    val songs: ImmutableList<Song> = persistentListOf(),
    val artists: ImmutableList<ArtistItem> = persistentListOf(),
    val folders: ImmutableList<FolderSearchHit> = persistentListOf(),
    val playlists: ImmutableList<Playlist> = persistentListOf(),
    val albums: ImmutableList<AlbumSearchHit> = persistentListOf(),
    val totalDurationMs: Long = 0L,
    val totalSizeBytes: Long = 0L,
    val hasFuzzyMatches: Boolean = false,
    val didYouMean: String? = null,
    val queryTokens: ImmutableList<String> = persistentListOf()
)

@Immutable
private data class DiscoveryHubSnapshot(
    val mostPlayedCount: Int = 0,
    val forgottenCount: Int = 0,
    val recentlyAddedCount: Int = 0,
    val favouritesCount: Int = 0,
    val topArtists: ImmutableList<ArtistItem> = persistentListOf(),
    val topFolders: ImmutableList<FolderSearchHit> = persistentListOf()
)

// =========================================================================
// 📌 HINGLISH PHONETIC + DAMERAU-LEVENSHTEIN FUZZY SEARCH ENGINE
// =========================================================================

internal object MelovishSearchEngine {
    private data class WordEntry(
        val original: String,
        val lower: String,
        val phonetic: String
    )

    private data class IndexedSong(
        val song: Song,
        val titleLower: String,
        val artistLower: String,
        val albumLower: String,
        val folderLower: String,
        val titlePhoneticJoined: String,
        val artistPhoneticJoined: String,
        val titleWords: List<WordEntry>,
        val metaWords: List<WordEntry>
    )

    private data class IndexedFolder(
        val hit: FolderSearchHit,
        val lower: String,
        val words: List<WordEntry>
    )

    private data class IndexedAlbum(
        val hit: AlbumSearchHit,
        val lower: String,
        val words: List<WordEntry>
    )

    private data class CachedSearchIndex(
        val libraryVersion: Int,
        val songCount: Int,
        val songs: List<IndexedSong>,
        val folders: List<IndexedFolder>,
        val albums: List<IndexedAlbum>
    )

    private class DlScratch {
        var row0 = IntArray(64)
        var row1 = IntArray(64)
        var row2 = IntArray(64)

        fun ensureSize(size: Int) {
            if (row0.size < size) {
                val cap = maxOf(size, row0.size * 2)
                row0 = IntArray(cap)
                row1 = IntArray(cap)
                row2 = IntArray(cap)
            }
        }
    }

    private val dlScratchLocal = ThreadLocal.withInitial { DlScratch() }

    @Volatile
    private var cachedSnapshot: CachedSearchIndex? = null

    private fun extractWords(text: String): List<WordEntry> {
        if (text.isBlank()) return emptyList()
        val list = ArrayList<WordEntry>(6)
        var start = -1
        for (i in text.indices) {
            val ch = text[i]
            if (ch.isLetterOrDigit()) {
                if (start == -1) start = i
            } else if (start != -1) {
                val orig = text.substring(start, i)
                val low = orig.lowercase(Locale.ENGLISH)
                list.add(WordEntry(orig, low, phoneticNormalize(low)))
                start = -1
            }
        }
        if (start != -1) {
            val orig = text.substring(start)
            val low = orig.lowercase(Locale.ENGLISH)
            list.add(WordEntry(orig, low, phoneticNormalize(low)))
        }
        return list
    }

    /**
     * Normalizes common Hinglish / Indian phonetic & double-vowel spellings:
     * "kamaal" == "kamal", "ashiki" == "aashiqui", "mohabat" == "mohabbat",
     * "jindagi" == "zindagi", "fir" == "phir", "sreya" == "shreya".
     */
    fun phoneticNormalize(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        val low = raw.lowercase(Locale.ENGLISH)
        var i = 0
        val n = low.length
        while (i < n) {
            val c = low[i]
            if (!c.isLetterOrDigit()) {
                i++
                continue
            }
            val next = if (i + 1 < n) low[i + 1] else '\u0000'
            val next2 = if (i + 2 < n) low[i + 2] else '\u0000'

            when {
                c == 'c' && next == 'h' && next2 == 'h' -> { sb.append('c'); i += 3 }
                c == 'c' && next == 'h' -> { sb.append('c'); i += 2 }
                c == 'p' && next == 'h' -> { sb.append('f'); i += 2 }
                c == 's' && next == 'h' -> { sb.append('s'); i += 2 }
                c == 'k' && next == 'h' -> { sb.append('k'); i += 2 }
                c == 'g' && next == 'h' -> { sb.append('g'); i += 2 }
                c == 'b' && next == 'h' -> { sb.append('b'); i += 2 }
                c == 'd' && next == 'h' -> { sb.append('d'); i += 2 }
                c == 't' && next == 'h' -> { sb.append('t'); i += 2 }
                c == 'j' && next == 'h' -> { sb.append('j'); i += 2 }
                c == 'c' && next == 'k' -> { sb.append('k'); i += 2 }
                c == 'q' && next == 'u' -> { sb.append('k'); i += 2 }
                c == 'e' && next == 'e' -> { sb.append('i'); i += 2 }
                c == 'o' && next == 'o' -> { sb.append('u'); i += 2 }
                c == 'a' && next == 'i' -> { sb.append('e'); i += 2 }
                c == 'a' && next == 'u' -> { sb.append('o'); i += 2 }
                c == 'o' && next == 'u' -> { sb.append('o'); i += 2 }
                c == 'q' -> { sb.append('k'); i++ }
                c == 'z' -> { sb.append('j'); i++ }
                c == 'w' -> { sb.append('v'); i++ }
                c == 'y' -> { sb.append('i'); i++ }
                c == 'x' -> { sb.append("ks"); i++ }
                else -> { sb.append(c); i++ }
            }
        }
        val collapsed = StringBuilder(sb.length)
        var prev = '\u0000'
        for (idx in 0 until sb.length) {
            val ch = sb[idx]
            if (ch != prev) {
                collapsed.append(ch)
                prev = ch
            }
        }
        return collapsed.toString()
    }

    /**
     * Zero-allocation Bounded Optimal String Alignment (Damerau-Levenshtein) distance.
     */
    fun damerauLevenshteinBounded(a: String, b: String, maxDist: Int): Int {
        val m = a.length
        val n = b.length
        if (abs(m - n) > maxDist) return maxDist + 1
        if (m == 0) return n
        if (n == 0) return m
        if (a == b) return 0

        val scratch = dlScratchLocal.get() ?: DlScratch()
        scratch.ensureSize(n + 1)
        var prevPrev = scratch.row0
        var prev = scratch.row1
        var curr = scratch.row2

        for (j in 0..n) {
            prev[j] = j
        }

        for (i in 1..m) {
            curr[0] = i
            var minInRow = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cb = b[j - 1]
                val cost = if (ca == cb) 0 else 1
                var best = min(
                    min(prev[j] + 1, curr[j - 1] + 1),
                    prev[j - 1] + cost
                )
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                    val trans = prevPrev[j - 2] + 1
                    if (trans < best) best = trans
                }
                curr[j] = best
                if (best < minInRow) minInRow = best
            }
            if (minInRow > maxDist) return maxDist + 1
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    fun maxAllowedEdits(len: Int): Int = when {
        len <= 2 -> 0
        len <= 6 -> 1
        else -> 2
    }

    private fun getOrBuildSnapshot(songs: List<Song>, libraryVersion: Int): CachedSearchIndex {
        val existing = cachedSnapshot
        if (existing != null &&
            existing.libraryVersion == libraryVersion &&
            existing.songCount == songs.size &&
            existing.songs.size == songs.size
        ) {
            return existing
        }

        val builtSongs = ArrayList<IndexedSong>(songs.size)
        val folderAcc = HashMap<String, Pair<Int, Long>>(32)
        val albumAcc = HashMap<String, Pair<Int, Long>>(64)

        for (song in songs) {
            val tLow = song.title.lowercase(Locale.ENGLISH)
            val aLow = song.artist.lowercase(Locale.ENGLISH)
            val alLow = song.album.lowercase(Locale.ENGLISH)
            val fLow = song.folderName.lowercase(Locale.ENGLISH)
            val tWords = extractWords(song.title)
            val validAlbum = song.album.isNotBlank() &&
                !song.album.equals("Unknown", ignoreCase = true) &&
                !song.album.equals("<unknown>", ignoreCase = true)

            val mWords = ArrayList<WordEntry>(8).apply {
                addAll(extractWords(song.artist))
                if (validAlbum) addAll(extractWords(song.album))
                addAll(extractWords(song.folderName))
            }

            builtSongs.add(
                IndexedSong(
                    song = song,
                    titleLower = tLow,
                    artistLower = aLow,
                    albumLower = alLow,
                    folderLower = fLow,
                    titlePhoneticJoined = phoneticNormalize(tLow),
                    artistPhoneticJoined = phoneticNormalize(aLow),
                    titleWords = tWords,
                    metaWords = mWords
                )
            )

            val prevF = folderAcc[song.folderName]
            folderAcc[song.folderName] = if (prevF == null) {
                1 to song.size
            } else {
                (prevF.first + 1) to (prevF.second + song.size)
            }

            if (validAlbum) {
                val prevA = albumAcc[song.album]
                albumAcc[song.album] = if (prevA == null) {
                    1 to song.id
                } else {
                    (prevA.first + 1) to prevA.second
                }
            }
        }

        val builtFolders = ArrayList<IndexedFolder>(folderAcc.size)
        folderAcc.forEach { (name, pair) ->
            builtFolders.add(
                IndexedFolder(
                    hit = FolderSearchHit(name, pair.first, pair.second),
                    lower = name.lowercase(Locale.ENGLISH),
                    words = extractWords(name)
                )
            )
        }

        val builtAlbums = ArrayList<IndexedAlbum>(albumAcc.size)
        albumAcc.forEach { (name, pair) ->
            builtAlbums.add(
                IndexedAlbum(
                    hit = AlbumSearchHit(name, pair.first, pair.second),
                    lower = name.lowercase(Locale.ENGLISH),
                    words = extractWords(name)
                )
            )
        }

        val snapshot = CachedSearchIndex(
            libraryVersion = libraryVersion,
            songCount = songs.size,
            songs = builtSongs,
            folders = builtFolders,
            albums = builtAlbums
        )
        cachedSnapshot = snapshot
        return snapshot
    }

    private data class TokenMatch(
        val score: Int,
        val isFuzzy: Boolean,
        val matchedOriginalWord: String?
    )

    private fun scoreWordAgainstQuery(
        word: WordEntry,
        qt: String,
        qp: String,
        isTitleField: Boolean
    ): TokenMatch? {
        val boost = if (isTitleField) 18 else 0
        if (word.lower == qt) return TokenMatch(95 + boost, false, word.original)
        if (word.lower.startsWith(qt)) return TokenMatch(80 + boost, false, word.original)
        if (qt.length >= 3 && word.lower.contains(qt)) return TokenMatch(68 + boost, false, word.original)

        if (qp.length >= 2) {
            if (word.phonetic == qp) {
                return TokenMatch(66 + boost, word.lower != qt, word.original)
            }
            if (qp.length >= 3 && word.phonetic.startsWith(qp)) {
                return TokenMatch(54 + boost, !word.lower.startsWith(qt), word.original)
            }
        }

        if (qt.length >= 3) {
            val maxEd = maxAllowedEdits(qt.length)
            val rawDist = damerauLevenshteinBounded(qt, word.lower, maxEd)
            if (rawDist <= maxEd) {
                val s = (52 + boost - (rawDist * 14)).coerceAtLeast(18)
                return TokenMatch(s, true, word.original)
            }
            if (word.lower.length > qt.length + 1) {
                val prefLen = (qt.length + 1).coerceAtMost(word.lower.length)
                val prefDist = damerauLevenshteinBounded(qt, word.lower.substring(0, prefLen), 1)
                if (prefDist <= 1) {
                    return TokenMatch(38 + boost, true, word.original)
                }
            }
            if (qp.length >= 4) {
                val pMax = if (qp.length >= 7) 2 else 1
                val pDist = damerauLevenshteinBounded(qp, word.phonetic, pMax)
                if (pDist <= pMax) {
                    val s = (44 + boost - (pDist * 14)).coerceAtLeast(16)
                    return TokenMatch(s, true, word.original)
                }
            }
        }
        return null
    }

    private fun matchTokenOnSong(item: IndexedSong, qt: String, qp: String): TokenMatch? {
        var best: TokenMatch? = null

        for (w in item.titleWords) {
            val m = scoreWordAgainstQuery(w, qt, qp, isTitleField = true)
            if (m != null && (best == null || m.score > best.score)) {
                best = m
                if (best.score >= 110) return best
            }
        }
        for (w in item.metaWords) {
            val m = scoreWordAgainstQuery(w, qt, qp, isTitleField = false)
            if (m != null && (best == null || m.score > best.score)) {
                best = m
            }
        }

        if (best != null) return best

        if (qt.length >= 3) {
            if (item.titleLower.contains(qt)) return TokenMatch(60, false, null)
            if (item.artistLower.contains(qt)) return TokenMatch(46, false, null)
            if (item.albumLower.contains(qt) || item.folderLower.contains(qt)) return TokenMatch(34, false, null)
        }
        if (qp.length >= 3) {
            if (item.titlePhoneticJoined.contains(qp)) return TokenMatch(40, true, null)
            if (item.artistPhoneticJoined.contains(qp)) return TokenMatch(32, true, null)
        }
        return null
    }

    private fun scorePreIndexedLabel(
        low: String,
        words: List<WordEntry>,
        qLower: String,
        tokens: List<Pair<String, String>>
    ): Pair<Int, Boolean>? {
        if (low == qLower) return 220 to false
        if (low.startsWith(qLower)) return 180 to false
        if (low.contains(qLower)) return 140 to false

        var total = 0
        var anyFuzzy = false
        for ((qt, qp) in tokens) {
            var bestWordScore = -1
            var wordFuzzy = false
            for (w in words) {
                val m = scoreWordAgainstQuery(w, qt, qp, isTitleField = true)
                if (m != null && m.score > bestWordScore) {
                    bestWordScore = m.score
                    wordFuzzy = m.isFuzzy
                }
            }
            if (bestWordScore < 0) return null
            total += bestWordScore
            if (wordFuzzy) anyFuzzy = true
        }
        return total to anyFuzzy
    }

    private fun scoreLabelMatch(name: String, qLower: String, tokens: List<Pair<String, String>>): Pair<Int, Boolean>? {
        val low = name.lowercase(Locale.ENGLISH)
        if (low == qLower) return 220 to false
        if (low.startsWith(qLower)) return 180 to false
        if (low.contains(qLower)) return 140 to false
        return scorePreIndexedLabel(low, extractWords(name), qLower, tokens)
    }

    fun search(
        query: String,
        songs: List<Song>,
        artists: List<ArtistItem>,
        playlists: List<Playlist>,
        libraryVersion: Int,
        sortOrder: SearchResultSortOrder
    ): UnifiedSearchResults {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return UnifiedSearchResults()

        val qLower = trimmed.lowercase(Locale.ENGLISH)
        val rawTokens = extractWords(trimmed).map { it.lower }.distinct()
        val tokenPairs = rawTokens.map { it to phoneticNormalize(it) }
        val tokenList = rawTokens.toImmutableList()
        if (tokenPairs.isEmpty()) return UnifiedSearchResults()

        val snapshot = getOrBuildSnapshot(songs, libraryVersion)

        data class ScoredSong(
            val song: Song,
            val score: Int,
            val isFuzzy: Boolean,
            val correctedTokens: List<String>
        )

        val fullMatches = ArrayList<ScoredSong>(64)
        val partialMatches = ArrayList<ScoredSong>(32)
        val minPartialTokens = (tokenPairs.size - 1).coerceAtLeast(1)

        for (item in snapshot.songs) {
            var totalScore = 0
            var matchedCount = 0
            var usedFuzzy = false
            val corrections = ArrayList<String>(tokenPairs.size)

            if (item.titleLower.startsWith(qLower)) {
                totalScore += 180
            } else if (item.titleLower.contains(qLower)) {
                totalScore += 120
            } else if (item.artistLower.contains(qLower)) {
                totalScore += 70
            }

            for ((qt, qp) in tokenPairs) {
                val m = matchTokenOnSong(item, qt, qp)
                if (m != null) {
                    matchedCount++
                    totalScore += m.score
                    if (m.isFuzzy) usedFuzzy = true
                    corrections.add(m.matchedOriginalWord ?: qt)
                } else {
                    corrections.add(qt)
                }
            }

            if (matchedCount == tokenPairs.size) {
                fullMatches.add(ScoredSong(item.song, totalScore, usedFuzzy, corrections))
            } else if (tokenPairs.size >= 2 && matchedCount >= minPartialTokens) {
                partialMatches.add(ScoredSong(item.song, totalScore - 40, true, corrections))
            }
        }

        val chosenSongs = if (fullMatches.isNotEmpty()) fullMatches else partialMatches
        val anyFuzzySongs = chosenSongs.any { it.isFuzzy }
        val topSongHit = chosenSongs.maxByOrNull { it.score }

        val orderedSongs = when (sortOrder) {
            SearchResultSortOrder.BEST_MATCH -> chosenSongs.sortedWith(
                compareByDescending<ScoredSong> { it.score }.thenBy { it.song.title.lowercase(Locale.getDefault()) }
            )
            SearchResultSortOrder.MOST_PLAYED -> chosenSongs.sortedWith(
                compareByDescending<ScoredSong> { it.song.playCount }.thenByDescending { it.score }
            )
            SearchResultSortOrder.A_TO_Z -> chosenSongs.sortedBy { it.song.title.lowercase(Locale.getDefault()) }
            SearchResultSortOrder.DURATION -> chosenSongs.sortedByDescending { it.song.duration }
            SearchResultSortOrder.FILE_SIZE -> chosenSongs.sortedByDescending { it.song.size }
        }.map { it.song }.toImmutableList()

        // Categorized Artists
        val matchedArtists = artists.mapNotNull { artist ->
            val hit = scoreLabelMatch(artist.name, qLower, tokenPairs)
            if (hit != null) Triple(artist, hit.first, hit.second) else null
        }.sortedWith(
            compareByDescending<Triple<ArtistItem, Int, Boolean>> { it.second }
                .thenByDescending { it.first.songs.size }
        )

        // Categorized Folders (O(F) over pre-indexed snapshot, zero library re-grouping)
        val matchedFolders = snapshot.folders.mapNotNull { f ->
            val hit = scorePreIndexedLabel(f.lower, f.words, qLower, tokenPairs)
            if (hit != null) f.hit to hit.first else null
        }.sortedByDescending { it.second }.map { it.first }.toImmutableList()

        // Categorized Playlists
        val matchedPlaylists = playlists.mapNotNull { pl ->
            val hit = scoreLabelMatch(pl.name, qLower, tokenPairs)
            if (hit != null) pl to hit.first else null
        }.sortedByDescending { it.second }.map { it.first }.toImmutableList()

        // Categorized Albums (O(A) over pre-indexed snapshot, zero library re-grouping)
        val matchedAlbums = snapshot.albums.mapNotNull { a ->
            val hit = scorePreIndexedLabel(a.lower, a.words, qLower, tokenPairs)
            if (hit != null) a.hit to hit.first else null
        }.sortedByDescending { it.second }.map { it.first }.toImmutableList()

        val didYouMean: String? = run {
            val topArtistFuzzy = matchedArtists.firstOrNull()?.takeIf { it.third }
            val candidate = when {
                topArtistFuzzy != null && (topSongHit == null || topArtistFuzzy.second >= topSongHit.score) -> {
                    topArtistFuzzy.first.name
                }
                topSongHit != null && topSongHit.isFuzzy -> {
                    topSongHit.correctedTokens.joinToString(" ").trim()
                }
                else -> null
            }
            if (candidate != null && !candidate.equals(trimmed, ignoreCase = true)) candidate else null
        }

        var totalDur = 0L
        var totalBytes = 0L
        for (s in orderedSongs) {
            totalDur += s.duration.coerceAtLeast(0L)
            totalBytes += s.size.coerceAtLeast(0L)
        }

        return UnifiedSearchResults(
            songs = orderedSongs,
            artists = matchedArtists.map { it.first }.toImmutableList(),
            folders = matchedFolders,
            playlists = matchedPlaylists,
            albums = matchedAlbums,
            totalDurationMs = totalDur,
            totalSizeBytes = totalBytes,
            hasFuzzyMatches = anyFuzzySongs || matchedArtists.any { it.third },
            didYouMean = didYouMean,
            queryTokens = tokenList
        )
    }

    /**
     * Highlights both direct substring matches and Hinglish/fuzzy matched words
     * in a single AnnotatedString pass (zero extra Text composables).
     */
    fun buildHighlightedText(
        text: String,
        queryTokens: List<String>,
        accentColor: Color
    ): AnnotatedString {
        if (text.isEmpty() || queryTokens.isEmpty()) return AnnotatedString(text)

        val lowerText = text.lowercase(Locale.ENGLISH)
        val ranges = ArrayList<IntRange>(4)

        for (qt in queryTokens) {
            if (qt.isEmpty()) continue
            var idx = lowerText.indexOf(qt)
            while (idx >= 0) {
                ranges.add(idx until (idx + qt.length))
                idx = lowerText.indexOf(qt, idx + qt.length)
            }
        }

        val tokenPairs = queryTokens.map { it to phoneticNormalize(it) }
        var wordStart = -1
        for (i in 0..text.length) {
            val isWordChar = i < text.length && text[i].isLetterOrDigit()
            if (isWordChar) {
                if (wordStart == -1) wordStart = i
            } else if (wordStart != -1) {
                val wordEnd = i
                val alreadyCovered = ranges.any { it.first <= wordStart && it.last >= wordEnd - 1 }
                if (!alreadyCovered) {
                    val wordLow = lowerText.substring(wordStart, wordEnd)
                    val wordPhon = phoneticNormalize(wordLow)
                    var matched = false
                    for ((qt, qp) in tokenPairs) {
                        if (qp.length >= 2 && (wordPhon == qp || (qp.length >= 3 && wordPhon.startsWith(qp)))) {
                            matched = true
                            break
                        }
                        if (qt.length >= 3) {
                            val maxEd = maxAllowedEdits(qt.length)
                            if (damerauLevenshteinBounded(qt, wordLow, maxEd) <= maxEd) {
                                matched = true
                                break
                            }
                            if (qp.length >= 4 && damerauLevenshteinBounded(qp, wordPhon, 1) <= 1) {
                                matched = true
                                break
                            }
                        }
                    }
                    if (matched) ranges.add(wordStart until wordEnd)
                }
                wordStart = -1
            }
        }

        if (ranges.isEmpty()) return AnnotatedString(text)

        ranges.sortBy { it.first }
        val builder = AnnotatedString.Builder(text)
        val highlightStyle = SpanStyle(color = accentColor, fontWeight = FontWeight.ExtraBold)
        var curStart = ranges[0].first
        var curEnd = ranges[0].last + 1
        for (k in 1 until ranges.size) {
            val r = ranges[k]
            if (r.first <= curEnd) {
                if (r.last + 1 > curEnd) curEnd = r.last + 1
            } else {
                builder.addStyle(highlightStyle, curStart, curEnd)
                curStart = r.first
                curEnd = r.last + 1
            }
        }
        builder.addStyle(highlightStyle, curStart, curEnd)
        return builder.toAnnotatedString()
    }
}

internal fun formatSearchDurationSummary(totalMs: Long): String {
    val totalSec = (totalMs / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hrs > 0L -> "${hrs}h ${mins}m"
        mins > 0L -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

@Composable
internal fun rememberExistingSearchArtistFile(path: String?): File? {
    val file by produceState<File?>(initialValue = null, key1 = path) {
        value = if (path.isNullOrBlank()) null
        else withContext(Dispatchers.IO) { File(path).takeIf { it.exists() } }
    }
    return file
}

// =========================================================================
// 📌 MAIN SEARCH SCREEN (Discovery Hub + Unified Fuzzy Results + Voice Mic)
// =========================================================================

private val VOICE_AUTO_PLAY_PREFIX_REGEX = Regex(
    """^(?:play\s+(?:the\s+)?(?:song\s+|track\s+|music\s+)?|baja\s+|chalao\s+)""",
    RegexOption.IGNORE_CASE
)

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun SearchScreen(
    manager: MusicManager,
    listState: LazyListState,
    focusSearchTrigger: Long = 0L,
    onSongMenuClick: (Song) -> Unit,
    onSongClick: (Song, List<Song>) -> Unit = { song, list -> manager.playSong(song, list, "Search Results") },
    onArtistClick: (ArtistItem) -> Unit = {},
    onFolderClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onPlaylistClick: (Playlist) -> Unit = {},
    onSmartCollectionClick: (SmartCollectionType) -> Unit = {},
    selectedSongIds: Set<Long> = emptySet(),
    onSongLongClick: (Song) -> Unit = {},
    onToggleSongSelection: (Song) -> Unit = {}
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val prefs = remember { context.getSharedPreferences("melovish_search_prefs_v1", Context.MODE_PRIVATE) }
    val isSelectionMode = selectedSongIds.isNotEmpty()
    val isDark = manager.isDarkMode
    val cardBg = manager.getCurrentSurfaceColor()
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    val searchHistory = remember {
        mutableStateListOf<String>().apply {
            val savedStr = prefs.getString("recent_search_history", "") ?: ""
            if (savedStr.isNotBlank()) {
                addAll(savedStr.split(";;;").filter { it.isNotBlank() }.take(10))
            }
        }
    }

    val quickJumpIds = remember {
        mutableStateListOf<Long>().apply {
            val savedIds = prefs.getString("recent_search_song_ids", "") ?: ""
            if (savedIds.isNotBlank()) {
                savedIds.split(",").mapNotNull { it.toLongOrNull() }.take(8).forEach { add(it) }
            }
        }
    }

    fun saveHistory(list: List<String>) {
        val serialized = list.take(10).joinToString(";;;")
        manager.managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("recent_search_history", serialized).apply()
        }
    }

    fun addQueryToHistory(q: String) {
        val clean = q.trim()
        if (clean.length >= 2) {
            searchHistory.removeAll { it.equals(clean, ignoreCase = true) }
            searchHistory.add(0, clean)
            while (searchHistory.size > 10) {
                searchHistory.removeAt(searchHistory.size - 1)
            }
            saveHistory(searchHistory)
        }
    }

    fun removeSingleHistory(q: String) {
        searchHistory.remove(q)
        saveHistory(searchHistory)
    }

    fun clearAllHistory() {
        searchHistory.clear()
        saveHistory(emptyList())
    }

    fun recordQuickJumpSong(songId: Long) {
        quickJumpIds.remove(songId)
        quickJumpIds.add(0, songId)
        while (quickJumpIds.size > 8) {
            quickJumpIds.removeAt(quickJumpIds.size - 1)
        }
        val serialized = quickJumpIds.joinToString(",")
        manager.managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("recent_search_song_ids", serialized).apply()
        }
    }

    fun clearQuickJumpSongs() {
        quickJumpIds.clear()
        manager.managerScope.launch(Dispatchers.IO) {
            prefs.edit().remove("recent_search_song_ids").apply()
        }
    }

    // O(1) lookup via MusicManager.getSongById (no main-thread HashMap build)
    val quickJumpSongs: ImmutableList<Song> = remember(quickJumpIds.size, quickJumpIds.firstOrNull(), manager.libraryVersion) {
        if (quickJumpIds.isEmpty()) persistentListOf()
        else quickJumpIds.mapNotNull { manager.getSongById(it) }.toImmutableList()
    }

    // Off-thread Discovery Hub counts + Top Artists & Folders
    val discoveryHub: DiscoveryHubSnapshot by produceState(
        initialValue = DiscoveryHubSnapshot(),
        manager.libraryVersion,
        manager.parsedArtistsList.size
    ) {
        val songsSnap = manager.allSongs.toList()
        val artistsSnap = manager.parsedArtistsList.toList()
        value = withContext(Dispatchers.Default) {
            var playedCount = 0
            var unplayedCount = 0
            var favCount = 0
            val folderMap = HashMap<String, Pair<Int, Long>>(32)

            for (s in songsSnap) {
                if (s.playCount > 0) playedCount++ else unplayedCount++
                if (s.isFavorite) favCount++
                val prev = folderMap[s.folderName]
                folderMap[s.folderName] = if (prev == null) {
                    1 to s.size
                } else {
                    (prev.first + 1) to (prev.second + s.size)
                }
            }

            val topArtists = artistsSnap
                .filter { !it.name.equals("Unknown Artist", ignoreCase = true) && !it.name.equals("Others", ignoreCase = true) }
                .sortedByDescending { it.songs.size }
                .take(10)
                .toImmutableList()

            val topFolders = folderMap.entries
                .map { FolderSearchHit(it.key, it.value.first, it.value.second) }
                .sortedByDescending { it.songCount }
                .take(10)
                .toImmutableList()

            DiscoveryHubSnapshot(
                mostPlayedCount = playedCount,
                forgottenCount = unplayedCount,
                recentlyAddedCount = min(songsSnap.size, 120),
                favouritesCount = favCount,
                topArtists = topArtists,
                topFolders = topFolders
            )
        }
    }

    var query by remember { mutableStateOf("") }
    var selectedScopeTab by remember { mutableIntStateOf(0) } // 0=All, 1=Songs, 2=Artists, 3=Folders
    var resultSortOrder by remember { mutableStateOf(SearchResultSortOrder.BEST_MATCH) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showBulkResultsMenu by remember { mutableStateOf(false) }
    var showSaveSearchPlaylistDialog by remember { mutableStateOf(false) }
    var savePlaylistDraft by remember { mutableStateOf("") }

    val focusRequester = remember { FocusRequester() }
    val showingDiscoveryHub = query.isBlank()

    // Keep shared listState cleanly positioned when switching between Hub and Results or scope tabs
    LaunchedEffect(showingDiscoveryHub, selectedScopeTab) {
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            try { listState.scrollToItem(0) } catch (_: Exception) {}
        }
    }

    // Hands-free RecognizerIntent Voice Search + "Play [song]" Auto-Play Phrase
    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()

            if (spoken.isNotBlank()) {
                val isAutoPlayRequest = VOICE_AUTO_PLAY_PREFIX_REGEX.containsMatchIn(spoken)
                val targetQuery = if (isAutoPlayRequest) {
                    spoken.replaceFirst(VOICE_AUTO_PLAY_PREFIX_REGEX, "").trim()
                } else {
                    spoken
                }

                if (targetQuery.isNotBlank()) {
                    query = targetQuery
                    selectedScopeTab = 0
                    resultSortOrder = SearchResultSortOrder.BEST_MATCH
                    addQueryToHistory(targetQuery)
                    keyboardController?.hide()

                    if (isAutoPlayRequest) {
                        val songsSnap = manager.allSongs.toList()
                        val artistsSnap = manager.parsedArtistsList.toList()
                        val playlistsSnap = manager.customPlaylists.toList()
                        val libVer = manager.libraryVersion

                        manager.managerScope.launch(Dispatchers.Default) {
                            val matched = MelovishSearchEngine.search(
                                query = targetQuery,
                                songs = songsSnap,
                                artists = artistsSnap,
                                playlists = playlistsSnap,
                                libraryVersion = libVer,
                                sortOrder = SearchResultSortOrder.BEST_MATCH
                            )
                            withContext(Dispatchers.Main.immediate) {
                                val topSong = matched.songs.firstOrNull()
                                if (topSong != null) {
                                    manager.triggerHapticFeedback(true)
                                    recordQuickJumpSong(topSong.id)
                                    onSongClick(topSong, matched.songs)
                                    Toast.makeText(context, "▶ Playing ${topSong.title}", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "No track found for \"$targetQuery\"", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun launchVoiceSearch() {
        manager.triggerHapticFeedback(false)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a song, artist, or \"Play [song]\"")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Voice search is not supported on this device", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Could not start voice search", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(focusSearchTrigger) {
        if (focusSearchTrigger > 0L) {
            delay(120)
            try {
                focusRequester.requestFocus()
                keyboardController?.show()
            } catch (_: Exception) {}
        }
    }

    val searchResults: UnifiedSearchResults by produceState(
        initialValue = UnifiedSearchResults(),
        query,
        resultSortOrder,
        manager.libraryVersion,
        manager.parsedArtistsList.size,
        manager.customPlaylists.size
    ) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            value = UnifiedSearchResults()
            return@produceState
        }
        delay(85L)
        val songsSnap = manager.allSongs.toList()
        val artistsSnap = manager.parsedArtistsList.toList()
        val playlistsSnap = manager.customPlaylists.toList()
        val libVer = manager.libraryVersion
        value = withContext(Dispatchers.Default) {
            MelovishSearchEngine.search(
                query = trimmed,
                songs = songsSnap,
                artists = artistsSnap,
                playlists = playlistsSnap,
                libraryVersion = libVer,
                sortOrder = resultSortOrder
            )
        }
    }

    val scopeTabs = remember { listOf("All", "Songs", "Artists", "Folders") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(8.dp))

            // Frosted Search Bar with Inline RecognizerIntent Voice Search Mic
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    if (it.isBlank()) {
                        selectedScopeTab = 0
                        resultSortOrder = SearchResultSortOrder.BEST_MATCH
                    }
                },
                placeholder = { Text("Search songs, artists, albums, folders...", color = Color(0xFF64748B), fontSize = 14.sp) },
                leadingIcon = {
                    Text("🔍", fontSize = 16.sp, modifier = Modifier.padding(start = 6.dp))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                shape = SearchBarShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor,
                    focusedContainerColor = cardBg,
                    unfocusedContainerColor = cardBg,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = manager.getCurrentBorderColor(),
                    cursorColor = accent
                ),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        Text(
                            text = "✕",
                            color = Color(0xFF64748B),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .bounceClick {
                                    manager.triggerHapticFeedback(false)
                                    query = ""
                                }
                                .padding(8.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(34.dp)
                                .bounceClick { launchVoiceSearch() }
                                .clip(CircleShape)
                                .background(accent.copy(alpha = if (isDark) 0.20f else 0.14f))
                                .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🎙️", fontSize = 15.sp)
                        }
                    }
                },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Categorized Scope Bar (Visible smoothly while typing)
            AnimatedVisibility(
                visible = !showingDiscoveryHub,
                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(140)),
                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(110))
            ) {
                Column {
                    LiquidGlassSegmentedBar(
                        items = scopeTabs,
                        selectedIndex = selectedScopeTab,
                        onItemSelected = { selectedScopeTab = it },
                        manager = manager,
                        height = 40.dp,
                        cornerRadius = 20.dp,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // "Did You Mean...?" Smart Correction Pill
            AnimatedVisibility(
                visible = !showingDiscoveryHub && searchResults.didYouMean != null,
                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(150)),
                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(110))
            ) {
                val suggestion = searchResults.didYouMean ?: ""
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(SearchPillShape14)
                        .background(accent.copy(alpha = if (isDark) 0.16f else 0.12f))
                        .border(1.1.dp, accent.copy(alpha = 0.50f), SearchPillShape14)
                        .pressScale()
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            query = suggestion
                            addQueryToHistory(suggestion)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text("✨", fontSize = 14.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Did you mean \"$suggestion\"?",
                            color = textColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Apply ›",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Single active LazyColumn binds listState cleanly for top-bar/nav hide & tap-to-top reset
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (showingDiscoveryHub) {
                    SearchDiscoveryHub(
                        manager = manager,
                        listState = listState,
                        hub = discoveryHub,
                        searchHistory = searchHistory,
                        quickJumpSongs = quickJumpSongs,
                        onHistoryChipClick = { hist ->
                            manager.triggerHapticFeedback(false)
                            query = hist
                            addQueryToHistory(hist)
                        },
                        onRemoveHistory = { removeSingleHistory(it) },
                        onClearHistory = { clearAllHistory() },
                        onQuickJumpSongClick = { song ->
                            recordQuickJumpSong(song.id)
                            onSongClick(song, quickJumpSongs)
                        },
                        onClearQuickJump = { clearQuickJumpSongs() },
                        onSmartCollectionClick = onSmartCollectionClick,
                        onRediscoverMixClick = {
                            val recentIds = manager.historySongs.map { it.id }.toHashSet()
                            val unplayedAll = manager.allSongs.filter { it.playCount == 0 }
                            val unplayedFresh = unplayedAll.filter { it.id !in recentIds }
                            val pool = when {
                                unplayedFresh.size >= 15 -> unplayedFresh
                                unplayedAll.isNotEmpty() -> unplayedAll
                                else -> manager.allSongs.sortedBy { it.playCount }
                            }
                            val mix = pool.shuffled().take(30)
                            if (mix.isNotEmpty()) {
                                manager.triggerHapticFeedback(true)
                                manager.playShuffled(mix, "Rediscover Mix")
                                Toast.makeText(context, "Playing ${mix.size} forgotten tracks!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "No tracks available yet", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onArtistClick = onArtistClick,
                        onFolderClick = onFolderClick
                    )
                } else {
                    SearchLiveResultsView(
                        manager = manager,
                        query = query,
                        listState = listState,
                        results = searchResults,
                        selectedScopeTab = selectedScopeTab,
                        resultSortOrder = resultSortOrder,
                        showSortMenu = showSortMenu,
                        showBulkResultsMenu = showBulkResultsMenu,
                        isSelectionMode = isSelectionMode,
                        selectedSongIds = selectedSongIds,
                        onShowSortMenuChange = { showSortMenu = it },
                        onSortOrderSelected = { resultSortOrder = it },
                        onShowBulkMenuChange = { showBulkResultsMenu = it },
                        onOpenSavePlaylistDialog = {
                            savePlaylistDraft = query.trim().replaceFirstChar { it.uppercase() }
                            showSaveSearchPlaylistDialog = true
                        },
                        onClearSearch = { query = "" },
                        onSongPlay = { song ->
                            if (isSelectionMode) {
                                onToggleSongSelection(song)
                            } else {
                                addQueryToHistory(query)
                                recordQuickJumpSong(song.id)
                                onSongClick(song, searchResults.songs)
                            }
                        },
                        onSongLongClick = onSongLongClick,
                        onSongMenuClick = onSongMenuClick,
                        onArtistClick = { artist ->
                            addQueryToHistory(query)
                            onArtistClick(artist)
                        },
                        onFolderClick = { folder ->
                            addQueryToHistory(query)
                            onFolderClick(folder)
                        },
                        onAlbumClick = { album ->
                            addQueryToHistory(query)
                            onAlbumClick(album)
                        },
                        onPlaylistClick = { pl ->
                            addQueryToHistory(query)
                            onPlaylistClick(pl)
                        }
                    )
                }
            }
        }

        // Slide-Only Fast Scroller for Search Songs (All & Songs tabs)
        if (!showingDiscoveryHub && (selectedScopeTab == 0 || selectedScopeTab == 1) && searchResults.songs.isNotEmpty()) {
            val fastScrollSort = when (resultSortOrder) {
                SearchResultSortOrder.MOST_PLAYED -> SongSortOrder.MOST_PLAYED
                SearchResultSortOrder.DURATION -> SongSortOrder.DURATION
                SearchResultSortOrder.FILE_SIZE -> SongSortOrder.FILE_SIZE
                else -> SongSortOrder.A_TO_Z
            }
            val extraHeaderCount = if (selectedScopeTab == 0) {
                var headers = 1
                if (searchResults.artists.isNotEmpty()) headers++
                if (searchResults.folders.isNotEmpty()) headers++
                if (searchResults.playlists.isNotEmpty()) headers++
                if (searchResults.albums.isNotEmpty()) headers++
                headers
            } else {
                1
            }

            MelovishFastScroller(
                listState = listState,
                itemCount = searchResults.songs.size,
                headerItemCount = extraHeaderCount,
                manager = manager,
                minItemsToShow = 12,
                topPadding = if (searchResults.didYouMean != null) 168.dp else 124.dp,
                bottomPadding = 148.dp,
                labelForIndex = { idx ->
                    songFastScrollLabel(searchResults.songs[idx], fastScrollSort)
                }
            )
        }

        // Save Search Results as Playlist Dialog
        if (showSaveSearchPlaylistDialog && searchResults.songs.isNotEmpty()) {
            AnimatedCenterDialog(
                manager = manager,
                onDismiss = { showSaveSearchPlaylistDialog = false }
            ) { dismissDialog ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(manager.getCurrentDialogColor())
                        .border(1.4.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Save ${searchResults.songs.size} Results as Playlist",
                        color = textColor,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    OutlinedTextField(
                        value = savePlaylistDraft,
                        onValueChange = { savePlaylistDraft = it },
                        placeholder = { Text("Playlist Name", color = Color(0xFF64748B)) },
                        singleLine = true,
                        shape = SearchPillShape14,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = textColor,
                            unfocusedTextColor = textColor,
                            focusedContainerColor = cardBg,
                            unfocusedContainerColor = cardBg,
                            focusedBorderColor = accent,
                            unfocusedBorderColor = manager.getCurrentBorderColor(),
                            cursorColor = accent
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = dismissDialog,
                            modifier = Modifier.weight(1f).height(46.dp).pressScale(),
                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                            border = BorderStroke(1.2.dp, glassBorderBrush),
                            shape = SearchChipShape12
                        ) {
                            Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val cleanName = savePlaylistDraft.trim()
                                if (cleanName.isNotEmpty()) {
                                    manager.triggerHapticFeedback(true)
                                    manager.createPlaylistAndAddSongs(cleanName, searchResults.songs.map { it.id })
                                    Toast.makeText(context, "Saved \"$cleanName\" (${searchResults.songs.size} tracks)", Toast.LENGTH_SHORT).show()
                                    dismissDialog()
                                }
                            },
                            modifier = Modifier.weight(1f).height(46.dp).pressScale(),
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = SearchChipShape12
                        ) {
                            Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 DISCOVERY HUB (Empty Search State: History, Quick Jump, 2x2 Grid, Mix, Top)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
private fun SearchDiscoveryHub(
    manager: MusicManager,
    listState: LazyListState,
    hub: DiscoveryHubSnapshot,
    searchHistory: List<String>,
    quickJumpSongs: ImmutableList<Song>,
    onHistoryChipClick: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onQuickJumpSongClick: (Song) -> Unit,
    onClearQuickJump: () -> Unit,
    onSmartCollectionClick: (SmartCollectionType) -> Unit,
    onRediscoverMixClick: () -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onFolderClick: (String) -> Unit
) {
    val isDark = manager.isDarkMode
    val cardBg = manager.getCurrentSurfaceColor()
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 2.dp, bottom = 152.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (searchHistory.isNotEmpty()) {
            item(key = "disc_recent_searches", contentType = "recent_searches") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Searches",
                            color = textColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Clear",
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .bounceClick {
                                    manager.triggerHapticFeedback(true)
                                    onClearHistory()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchHistory, key = { "hist_$it" }) { historyQuery ->
                            Row(
                                modifier = Modifier
                                    .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                                    .clip(SearchChipShape12)
                                    .background(cardBg)
                                    .border(1.dp, glassBorderBrush, SearchChipShape12)
                                    .pressScale()
                                    .clickable { onHistoryChipClick(historyQuery) }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🕒", fontSize = 11.sp)
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = historyQuery,
                                    color = textColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "✕",
                                    color = Color(0xFF64748B),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            onRemoveHistory(historyQuery)
                                        }
                                        .padding(2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (quickJumpSongs.isNotEmpty()) {
            item(key = "disc_quick_jump", contentType = "quick_jump") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick Jump",
                            color = textColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Clear",
                            color = Color(0xFF64748B),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .bounceClick {
                                    manager.triggerHapticFeedback(false)
                                    onClearQuickJump()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(
                            items = quickJumpSongs,
                            key = { "qj_${it.id}" },
                            contentType = { "quick_jump_card" }
                        ) { song ->
                            SearchQuickJumpCard(
                                song = song,
                                manager = manager,
                                onClick = { onQuickJumpSongClick(song) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "disc_rediscover_mix", contentType = "rediscover_banner") {
            val bannerGradient = remember(accent, isDark) {
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = if (isDark) 0.30f else 0.22f),
                        accent.copy(alpha = if (isDark) 0.12f else 0.08f)
                    )
                )
            }
            val bannerBorder = remember(accent, isDark) {
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = if (isDark) 0.65f else 0.55f),
                        Color.White.copy(alpha = if (isDark) 0.22f else 0.70f)
                    )
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, SearchCardShape20, spotColor = accent.copy(alpha = 0.25f))
                    .clip(SearchCardShape20)
                    .background(cardBg)
                    .background(bannerGradient)
                    .border(1.2.dp, bannerBorder, SearchCardShape20)
                    .pressScale()
                    .clickable { onRediscoverMixClick() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(SearchPillShape14)
                            .background(accent.copy(alpha = if (isDark) 0.28f else 0.18f))
                            .border(1.dp, accent.copy(alpha = 0.45f), SearchPillShape14),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎲", fontSize = 22.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Rediscover Mix",
                            color = textColor,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (hub.forgottenCount > 0) {
                                "Shuffle 30 of ${hub.forgottenCount} forgotten tracks"
                            } else {
                                "Surprise me — shuffle 30 fresh tracks"
                            },
                            color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    ShuffleActionVector(tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }
        }

        item(key = "disc_smart_collections", contentType = "smart_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Smart Collections",
                    color = textColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmartCollectionGridCard(
                        type = SmartCollectionType.MOST_PLAYED,
                        count = hub.mostPlayedCount,
                        manager = manager,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            onSmartCollectionClick(SmartCollectionType.MOST_PLAYED)
                        }
                    )
                    SmartCollectionGridCard(
                        type = SmartCollectionType.FORGOTTEN_GEMS,
                        count = hub.forgottenCount,
                        manager = manager,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            onSmartCollectionClick(SmartCollectionType.FORGOTTEN_GEMS)
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmartCollectionGridCard(
                        type = SmartCollectionType.RECENTLY_ADDED,
                        count = hub.recentlyAddedCount,
                        manager = manager,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            onSmartCollectionClick(SmartCollectionType.RECENTLY_ADDED)
                        }
                    )
                    SmartCollectionGridCard(
                        type = SmartCollectionType.FAVOURITES,
                        count = hub.favouritesCount,
                        manager = manager,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            onSmartCollectionClick(SmartCollectionType.FAVOURITES)
                        }
                    )
                }
            }
        }

        if (hub.topArtists.isNotEmpty()) {
            item(key = "disc_top_artists", contentType = "top_artists") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Top Artists",
                        color = textColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(
                            items = hub.topArtists,
                            key = { "top_art_${it.name}" },
                            contentType = { "search_artist_pill" }
                        ) { artist ->
                            SearchArtistPillCard(
                                artist = artist,
                                manager = manager,
                                queryTokens = emptyList(),
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    onArtistClick(artist)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (hub.topFolders.isNotEmpty()) {
            item(key = "disc_top_folders", contentType = "top_folders") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Top Folders",
                        color = textColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(
                            items = hub.topFolders,
                            key = { "top_fold_${it.name}" },
                            contentType = { "search_folder_pill" }
                        ) { folderHit ->
                            SearchFolderPillCard(
                                folderHit = folderHit,
                                manager = manager,
                                queryTokens = emptyList(),
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    onFolderClick(folderHit.name)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 LIVE UNIFIED CATEGORIZED RESULTS VIEW
// =========================================================================

@UnstableApi
@Composable
private fun SearchLiveResultsView(
    manager: MusicManager,
    query: String,
    listState: LazyListState,
    results: UnifiedSearchResults,
    selectedScopeTab: Int,
    resultSortOrder: SearchResultSortOrder,
    showSortMenu: Boolean,
    showBulkResultsMenu: Boolean,
    isSelectionMode: Boolean,
    selectedSongIds: Set<Long>,
    onShowSortMenuChange: (Boolean) -> Unit,
    onSortOrderSelected: (SearchResultSortOrder) -> Unit,
    onShowBulkMenuChange: (Boolean) -> Unit,
    onOpenSavePlaylistDialog: () -> Unit,
    onClearSearch: () -> Unit,
    onSongPlay: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onSongMenuClick: (Song) -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onFolderClick: (String) -> Unit,
    onAlbumClick: (String) -> Unit,
    onPlaylistClick: (Playlist) -> Unit
) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val cardBg = manager.getCurrentSurfaceColor()
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    when (selectedScopeTab) {
        2 -> {
            if (results.artists.isEmpty()) {
                SearchEmptyStateCard(
                    query = query,
                    scopeName = "artists",
                    manager = manager,
                    onClear = onClearSearch
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 152.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "artists_tab_count") {
                        Text(
                            text = "${results.artists.size} matching ${if (results.artists.size == 1) "artist" else "artists"}",
                            color = Color(0xFF64748B),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(
                        items = results.artists,
                        key = { "full_art_${it.name}" },
                        contentType = { "search_artist_full_row" }
                    ) { artist ->
                        val highlightedName = remember(artist.name, results.queryTokens, accent) {
                            MelovishSearchEngine.buildHighlightedText(artist.name, results.queryTokens, accent)
                        }
                        val customImg = ArtistDataManager.customArtistImages[artist.name]
                        val customFile = rememberExistingSearchArtistFile(customImg)
                        val firstSong = artist.songs.firstOrNull()
                        var bmp by remember(firstSong?.id, customImg) {
                            mutableStateOf(if (customImg == null && firstSong != null) manager.getCachedAlbumArt(firstSong.id) else null)
                        }
                        LaunchedEffect(firstSong?.id, customImg) {
                            if (customImg == null && firstSong != null &&
                                !manager.hasConfirmedNoAlbumArt(firstSong.id) &&
                                (bmp == null || bmp?.isRecycled == true)
                            ) {
                                bmp = manager.loadAlbumArtAsync(firstSong)
                            }
                        }
                        val safeBmp = bmp?.takeIf { !it.isRecycled }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SearchCardShape18)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, SearchCardShape18)
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    onArtistClick(artist)
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f))
                                    .border(1.4.dp, accent.copy(alpha = 0.50f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (customFile != null) {
                                    AsyncImage(
                                        model = customFile,
                                        contentDescription = artist.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (safeBmp != null) {
                                    Image(
                                        bitmap = safeBmp.asImageBitmap(),
                                        contentDescription = artist.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text("🎙️", fontSize = 18.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = highlightedName,
                                    color = textColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${artist.songs.size} ${if (artist.songs.size == 1) "track" else "tracks"}",
                                    color = Color(0xFF64748B),
                                    fontSize = 12.sp
                                )
                            }
                            Text("›", color = accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        3 -> {
            if (results.folders.isEmpty()) {
                SearchEmptyStateCard(
                    query = query,
                    scopeName = "folders",
                    manager = manager,
                    onClear = onClearSearch
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 152.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "folders_tab_count") {
                        Text(
                            text = "${results.folders.size} matching ${if (results.folders.size == 1) "folder" else "folders"}",
                            color = Color(0xFF64748B),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(
                        items = results.folders,
                        key = { "full_fold_${it.name}" },
                        contentType = { "search_folder_full_row" }
                    ) { folderHit ->
                        val fColor = manager.getFolderColor(folderHit.name)
                        val highlightedFolder = remember(folderHit.name, results.queryTokens, accent) {
                            MelovishSearchEngine.buildHighlightedText(folderHit.name, results.queryTokens, accent)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SearchCardShape18)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, SearchCardShape18)
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    onFolderClick(folderHit.name)
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassmorphicFolderIcon(folderColor = fColor, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = highlightedFolder,
                                    color = textColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatFileSize(folderHit.totalSize)} • ${folderHit.songCount} songs",
                                    color = Color(0xFF64748B),
                                    fontSize = 12.sp
                                )
                            }
                            Text("›", color = fColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        else -> {
            val hasAnyResult = if (selectedScopeTab == 0) {
                results.songs.isNotEmpty() || results.artists.isNotEmpty() ||
                    results.folders.isNotEmpty() || results.playlists.isNotEmpty() ||
                    results.albums.isNotEmpty()
            } else {
                results.songs.isNotEmpty()
            }

            if (!hasAnyResult) {
                SearchEmptyStateCard(
                    query = query,
                    scopeName = if (selectedScopeTab == 1) "songs" else "results",
                    manager = manager,
                    onClear = onClearSearch
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 152.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectedScopeTab == 0 && results.artists.isNotEmpty()) {
                        item(key = "cat_artists", contentType = "cat_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Artists (${results.artists.size})", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(results.artists.take(15), key = { "c_art_${it.name}" }) { artist ->
                                        SearchArtistPillCard(
                                            artist = artist,
                                            manager = manager,
                                            queryTokens = results.queryTokens,
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                onArtistClick(artist)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedScopeTab == 0 && results.folders.isNotEmpty()) {
                        item(key = "cat_folders", contentType = "cat_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Folders (${results.folders.size})", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(results.folders.take(15), key = { "c_fold_${it.name}" }) { folderHit ->
                                        SearchFolderPillCard(
                                            folderHit = folderHit,
                                            manager = manager,
                                            queryTokens = results.queryTokens,
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                onFolderClick(folderHit.name)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedScopeTab == 0 && results.playlists.isNotEmpty()) {
                        item(key = "cat_playlists", contentType = "cat_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Playlists (${results.playlists.size})", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(results.playlists.take(15), key = { "c_pl_${it.id}" }) { pl ->
                                        SearchPlaylistPillCard(
                                            playlist = pl,
                                            manager = manager,
                                            queryTokens = results.queryTokens,
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                onPlaylistClick(pl)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedScopeTab == 0 && results.albums.isNotEmpty()) {
                        item(key = "cat_albums", contentType = "cat_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Albums (${results.albums.size})", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(results.albums.take(15), key = { "c_alb_${it.name}" }) { albumHit ->
                                        SearchAlbumPillCard(
                                            albumHit = albumHit,
                                            manager = manager,
                                            queryTokens = results.queryTokens,
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                onAlbumClick(albumHit.name)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (results.songs.isNotEmpty()) {
                        item(key = "songs_result_bar", contentType = "songs_result_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (selectedScopeTab == 0) 4.dp else 0.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${results.songs.size} ${if (results.songs.size == 1) "track" else "tracks"} found",
                                        color = textColor,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${formatSearchDurationSummary(results.totalDurationMs)} • ${formatFileSize(results.totalSizeBytes)}" +
                                            if (results.hasFuzzyMatches) " • Close matches" else "",
                                        color = Color(0xFF64748B),
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .bounceClick {
                                                    manager.triggerHapticFeedback(false)
                                                    onShowSortMenuChange(true)
                                                }
                                                .clip(CircleShape)
                                                .background(cardBg)
                                                .border(1.2.dp, glassBorderBrush, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            SortListVector(tint = accent, modifier = Modifier.size(18.dp))
                                        }

                                        GlassmorphicDropdownMenu(
                                            expanded = showSortMenu,
                                            onDismissRequest = { onShowSortMenuChange(false) },
                                            manager = manager
                                        ) {
                                            SearchResultSortOrder.values().forEach { order ->
                                                GlassDropdownMenuItem(
                                                    text = order.label,
                                                    isSelected = resultSortOrder == order,
                                                    manager = manager,
                                                    onClick = {
                                                        manager.triggerHapticFeedback(false)
                                                        onSortOrderSelected(order)
                                                        onShowSortMenuChange(false)
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(true)
                                                manager.playShuffled(results.songs, "Search: ${query.trim()}")
                                            }
                                            .clip(CircleShape)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ShuffleActionVector(tint = accent, modifier = Modifier.size(19.dp))
                                    }

                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .bounceClick {
                                                    manager.triggerHapticFeedback(false)
                                                    onShowBulkMenuChange(true)
                                                }
                                                .clip(CircleShape)
                                                .background(cardBg)
                                                .border(1.2.dp, glassBorderBrush, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AddTrackActionVector(tint = accent, modifier = Modifier.size(18.dp))
                                        }

                                        GlassmorphicDropdownMenu(
                                            expanded = showBulkResultsMenu,
                                            onDismissRequest = { onShowBulkMenuChange(false) },
                                            manager = manager
                                        ) {
                                            GlassDropdownMenuItem(
                                                text = "💾 Save as Playlist (${results.songs.size})",
                                                isSelected = false,
                                                manager = manager,
                                                onClick = {
                                                    onShowBulkMenuChange(false)
                                                    onOpenSavePlaylistDialog()
                                                }
                                            )
                                            GlassDropdownMenuItem(
                                                text = "▶≡ Play All Next",
                                                isSelected = false,
                                                manager = manager,
                                                onClick = {
                                                    onShowBulkMenuChange(false)
                                                    manager.triggerHapticFeedback(true)
                                                    manager.playSongsNextInQueue(results.songs)
                                                    Toast.makeText(context, "Queued ${results.songs.size} tracks next", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                            GlassDropdownMenuItem(
                                                text = "≡♪ Add All to Queue",
                                                isSelected = false,
                                                manager = manager,
                                                onClick = {
                                                    onShowBulkMenuChange(false)
                                                    manager.triggerHapticFeedback(true)
                                                    manager.addSongsToQueue(results.songs)
                                                    Toast.makeText(context, "Added ${results.songs.size} tracks to queue", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(
                            items = results.songs,
                            key = { it.id },
                            contentType = { "search_highlighted_song_row" }
                        ) { song ->
                            SearchResultSongRow(
                                song = song,
                                manager = manager,
                                isDark = isDark,
                                queryTokens = results.queryTokens,
                                isSelected = song.id in selectedSongIds,
                                isSelectionMode = isSelectionMode,
                                onPlay = { onSongPlay(song) },
                                onLongClick = { onSongLongClick(song) },
                                onMenuClick = { onSongMenuClick(song) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 REUSABLE GLASSMORPHIC SEARCH CARDS & MATCH-HIGHLIGHTED SONG ROW
// =========================================================================

@UnstableApi
@Composable
private fun SmartCollectionGridCard(
    type: SmartCollectionType,
    count: Int,
    manager: MusicManager,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = manager.isDarkMode
    val cardBg = manager.getCurrentSurfaceColor()
    val textColor = manager.getCurrentTextColor()
    val tint = remember(type.tintHex) { Color(type.tintHex) }

    val washBrush = remember(tint, isDark) {
        Brush.linearGradient(
            listOf(
                tint.copy(alpha = if (isDark) 0.24f else 0.16f),
                tint.copy(alpha = if (isDark) 0.06f else 0.04f)
            )
        )
    }
    val borderBrush = remember(tint, isDark) {
        Brush.linearGradient(
            listOf(
                tint.copy(alpha = if (isDark) 0.50f else 0.42f),
                Color.White.copy(alpha = if (isDark) 0.14f else 0.65f)
            )
        )
    }

    Column(
        modifier = modifier
            .height(94.dp)
            .clip(SearchCardShape20)
            .background(cardBg)
            .background(washBrush)
            .border(1.2.dp, borderBrush, SearchCardShape20)
            .pressScale()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = type.emoji, fontSize = 20.sp)
            Box(
                modifier = Modifier
                    .clip(SearchBadgeShape9)
                    .background(tint.copy(alpha = if (isDark) 0.28f else 0.18f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "$count",
                    color = tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        Column {
            Text(
                text = type.title,
                color = textColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = type.subtitle,
                color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@UnstableApi
@Composable
private fun SearchQuickJumpCard(
    song: Song,
    manager: MusicManager,
    onClick: () -> Unit
) {
    val glassBorderBrush = manager.getGlassBorderBrush()
    val cachedArt = remember(song.id) { manager.getCachedAlbumArt(song.id) }
    var bmp by remember(song.id) { mutableStateOf(cachedArt) }
    var revealed by remember(song.id) { mutableStateOf(cachedArt != null) }

    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) && (bmp == null || bmp?.isRecycled == true)) {
            bmp = manager.loadAlbumArtAsync(song)
            revealed = true
        }
    }
    val safeBmp = bmp?.takeIf { !it.isRecycled }
    val artAlpha by animateFloatAsState(
        targetValue = if (safeBmp != null && revealed) 1f else 0f,
        animationSpec = tween(140),
        label = "qjArt_${song.id}"
    )

    Box(
        modifier = Modifier
            .size(92.dp)
            .clip(SearchCardShape18)
            .background(Color(0xFF1E293B))
            .border(1.2.dp, glassBorderBrush, SearchCardShape18)
            .pressScale()
            .clickable { onClick() }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("🎵", fontSize = 28.sp)
        }
        if (safeBmp != null) {
            Image(
                bitmap = safeBmp.asImageBitmap(),
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = artAlpha }
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(QuickJumpScrimBrush)
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@UnstableApi
@Composable
private fun SearchArtistPillCard(
    artist: ArtistItem,
    manager: MusicManager,
    queryTokens: List<String>,
    onClick: () -> Unit
) {
    val cardBg = manager.getCurrentSurfaceColor()
    val textColor = manager.getCurrentTextColor()
    val accent = manager.accentColor
    val glassBorderBrush = manager.getGlassBorderBrush()

    val customImg = ArtistDataManager.customArtistImages[artist.name]
    val customFile = rememberExistingSearchArtistFile(customImg)
    val firstSong = artist.songs.firstOrNull()
    var bmp by remember(firstSong?.id, customImg) {
        mutableStateOf(if (customImg == null && firstSong != null) manager.getCachedAlbumArt(firstSong.id) else null)
    }
    LaunchedEffect(firstSong?.id, customImg) {
        if (customImg == null && firstSong != null &&
            !manager.hasConfirmedNoAlbumArt(firstSong.id) &&
            (bmp == null || bmp?.isRecycled == true)
        ) {
            bmp = manager.loadAlbumArtAsync(firstSong)
        }
    }
    val safeBmp = bmp?.takeIf { !it.isRecycled }
    val displayName = remember(artist.name, queryTokens, accent) {
        MelovishSearchEngine.buildHighlightedText(artist.name, queryTokens, accent)
    }

    Column(
        modifier = Modifier
            .width(88.dp)
            .clip(SearchCardShape18)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, SearchCardShape18)
            .pressScale()
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f))
                .border(1.5.dp, accent.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (customFile != null) {
                AsyncImage(
                    model = customFile,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (safeBmp != null) {
                Image(
                    bitmap = safeBmp.asImageBitmap(),
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text("🎙️", fontSize = 20.sp)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = displayName,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "${artist.songs.size} tracks",
            color = Color(0xFF64748B),
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@UnstableApi
@Composable
private fun SearchFolderPillCard(
    folderHit: FolderSearchHit,
    manager: MusicManager,
    queryTokens: List<String>,
    onClick: () -> Unit
) {
    val cardBg = manager.getCurrentSurfaceColor()
    val textColor = manager.getCurrentTextColor()
    val accent = manager.accentColor
    val glassBorderBrush = manager.getGlassBorderBrush()
    val folderColor = manager.getFolderColor(folderHit.name)
    val displayName = remember(folderHit.name, queryTokens, accent) {
        MelovishSearchEngine.buildHighlightedText(folderHit.name, queryTokens, accent)
    }

    Column(
        modifier = Modifier
            .width(88.dp)
            .clip(SearchCardShape18)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, SearchCardShape18)
            .pressScale()
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlassmorphicFolderIcon(
            folderColor = folderColor,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = displayName,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "${folderHit.songCount} songs",
            color = folderColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@UnstableApi
@Composable
private fun SearchPlaylistPillCard(
    playlist: Playlist,
    manager: MusicManager,
    queryTokens: List<String>,
    onClick: () -> Unit
) {
    val cardBg = manager.getCurrentSurfaceColor()
    val textColor = manager.getCurrentTextColor()
    val accent = manager.accentColor
    val glassBorderBrush = manager.getGlassBorderBrush()
    val plColor = remember(playlist.iconColorHex) { Color(playlist.iconColorHex) }
    val displayName = remember(playlist.name, queryTokens, accent) {
        MelovishSearchEngine.buildHighlightedText(playlist.name, queryTokens, accent)
    }

    Row(
        modifier = Modifier
            .clip(SearchRowShape16)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, SearchRowShape16)
            .pressScale()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassmorphicFolderIcon(folderColor = plColor, modifier = Modifier.size(30.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = displayName,
                color = textColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${playlist.songIds.size} tracks",
                color = Color(0xFF64748B),
                fontSize = 10.5.sp
            )
        }
    }
}

@UnstableApi
@Composable
private fun SearchAlbumPillCard(
    albumHit: AlbumSearchHit,
    manager: MusicManager,
    queryTokens: List<String>,
    onClick: () -> Unit
) {
    val cardBg = manager.getCurrentSurfaceColor()
    val textColor = manager.getCurrentTextColor()
    val accent = manager.accentColor
    val glassBorderBrush = manager.getGlassBorderBrush()
    val displayName = remember(albumHit.name, queryTokens, accent) {
        MelovishSearchEngine.buildHighlightedText(albumHit.name, queryTokens, accent)
    }

    Row(
        modifier = Modifier
            .clip(SearchRowShape16)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, SearchRowShape16)
            .pressScale()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(SearchBadgeShape9)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text("💿", fontSize = 16.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = displayName,
                color = textColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${albumHit.songCount} ${if (albumHit.songCount == 1) "track" else "tracks"}",
                color = Color(0xFF64748B),
                fontSize = 10.5.sp
            )
        }
    }
}

@UnstableApi
@Composable
private fun SearchEmptyStateCard(
    query: String,
    scopeName: String,
    manager: MusicManager,
    onClear: () -> Unit
) {
    val cardBg = manager.getCurrentSurfaceColor()
    val textColor = manager.getCurrentTextColor()
    val accent = manager.accentColor
    val glassBorderBrush = manager.getGlassBorderBrush()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 120.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(cardBg)
                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🔍", fontSize = 36.sp)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "No matching $scopeName",
                color = textColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Nothing matched \"${query.trim()}\". Try fewer words or another spelling.",
                color = Color(0xFF64748B),
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    manager.triggerHapticFeedback(false)
                    onClear()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = SearchChipShape12,
                modifier = Modifier.pressScale()
            ) {
                Text("Clear Search", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// Match-Highlighted Song Row (Exact Melovish Glassmorphic Parity with UniversalSongRow)
@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
private fun SearchResultSongRow(
    song: Song,
    manager: MusicManager,
    isDark: Boolean,
    queryTokens: List<String>,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onMenuClick: () -> Unit
) {
    val isPlayingThis = manager.currentSong?.id == song.id
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    val baseTitleColor = if (isSelected || isPlayingThis) accent else manager.getCurrentTextColor()
    val cardBg = when {
        isSelected -> accent.copy(alpha = 0.20f)
        isPlayingThis -> accent.copy(alpha = 0.12f)
        else -> manager.getCurrentSurfaceColor()
    }
    val glassBorderBrush = if (isSelected || isPlayingThis) accentBorderBrush else manager.getGlassBorderBrush()

    val highlightedTitle = remember(song.title, queryTokens, accent, isPlayingThis, isSelected) {
        if (isPlayingThis || isSelected) AnnotatedString(song.title)
        else MelovishSearchEngine.buildHighlightedText(song.title, queryTokens, accent)
    }
    val metaLine = remember(song.size, song.artist) {
        val artistDisplay = if (song.artist.isNotBlank()) song.artist else "Unknown"
        "${formatFileSize(song.size)} • $artistDisplay"
    }
    val highlightedMeta = remember(metaLine, queryTokens, accent) {
        MelovishSearchEngine.buildHighlightedText(metaLine, queryTokens, accent)
    }

    val cachedArt = remember(song.id) { manager.getCachedAlbumArt(song.id) }
    var albumArtBitmap by remember(song.id) { mutableStateOf(cachedArt) }
    var artRevealed by remember(song.id) { mutableStateOf(cachedArt != null) }

    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
            artRevealed = true
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }
    val artAlpha by animateFloatAsState(
        targetValue = if (safeBmp != null && artRevealed) 1f else 0f,
        animationSpec = tween(140),
        label = "searchRowArt_${song.id}"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SearchRowShape16)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, SearchRowShape16)
            .combinedClickable(
                onClick = { onPlay() },
                onLongClick = { onLongClick() }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(SearchThumbShape10)
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            Text("🎵", fontSize = 20.sp)
            if (safeBmp != null) {
                Image(
                    bitmap = safeBmp.asImageBitmap(),
                    contentDescription = "Art",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = artAlpha },
                    contentScale = ContentScale.Crop
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = highlightedTitle,
                color = baseTitleColor,
                fontSize = 14.sp,
                fontWeight = if (isPlayingThis || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = highlightedMeta,
                color = Color(0xFF64748B),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelectionMode) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accent else Color.Transparent)
                    .border(1.6.dp, if (isSelected) accent else Color(0xFF64748B), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(initialScale = 0.4f, animationSpec = MelovishMotion.snappySpring()) + fadeIn(tween(100)),
                    exit = scaleOut(targetScale = 0.4f) + fadeOut(tween(80))
                ) {
                    Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }
        } else {
            if (isPlayingThis) {
                LiveAudioWaveEqualizer(isAnimating = manager.isPlaying, accentColor = accent)
            } else {
                Text(formatTime(song.duration), color = Color(0xFF94A3B8), fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onMenuClick() },
                contentAlignment = Alignment.Center
            ) {
                Text("⋮", color = baseTitleColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
