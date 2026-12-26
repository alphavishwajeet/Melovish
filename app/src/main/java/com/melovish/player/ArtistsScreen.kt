package com.melovish.player

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

private val ArtistSheetShape28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val ArtistCardShape20 = RoundedCornerShape(20.dp)
private val ArtistCardShape18 = RoundedCornerShape(18.dp)
private val ArtistCardShape16 = RoundedCornerShape(16.dp)
private val ArtistRowShape12 = RoundedCornerShape(12.dp)
private val ArtistChipShape10 = RoundedCornerShape(10.dp)
private val ArtistBtnShape8 = RoundedCornerShape(8.dp)

internal data class ArtistRulesSnapshot(
    val splitDelimiters: List<String>,
    val protectedArtists: List<String>,
    val minSongsForArtist: Int,
    val groupSmallArtistsIntoOthers: Boolean,
    val artistAliases: Map<String, String>,
    val manuallyCreatedArtists: List<String>,
    val hiddenArtists: Set<String>,
    val pinnedArtists: Set<String>,
    val removedSongMap: Map<String, Set<Long>>,
    val movedSongMap: Map<String, List<Long>>
)

// =========================================================================
// 📌 THREAD-SAFE ARTIST CUSTOMIZATION, RULES & PERSISTENCE ENGINE
// =========================================================================

object ArtistDataManager {
    private const val PREFS_NAME = "melovish_artists_prefs_v12"
    private var prefs: SharedPreferences? = null

    @Volatile
    private var isInitialized: Boolean = false

    private val ioExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + ioExceptionHandler)
    private val sanitizeFileRegex = Regex("[^a-zA-Z0-9_]")

    val DEFAULT_DELIMITERS = listOf(",", "/", "&", "feat.", "ft.", "featuring")
    val DEFAULT_PROTECTED_ARTISTS = listOf(
        "Vishal & Shekhar",
        "Salim-Sulaiman",
        "Ajay-Atul",
        "Sachin-Jigar",
        "Nadeem-Shravan",
        "Shankar-Ehsaan-Loy",
        "Simon & Garfunkel",
        "Above & Beyond"
    )

    val hiddenArtists = mutableStateListOf<String>()
    val pinnedArtists = mutableStateListOf<String>()
    val artistAliases = mutableStateMapOf<String, String>()
    val manuallyCreatedArtists = mutableStateListOf<String>()
    val removedSongMap = mutableStateMapOf<String, MutableList<Long>>()
    val movedSongMap = mutableStateMapOf<String, MutableList<Long>>()
    val customArtistImages = mutableStateMapOf<String, String>()

    // Phase 4: Artist Rules State
    var minSongsForArtist by mutableIntStateOf(1)
    var groupSmallArtistsIntoOthers by mutableStateOf(true)
    val splitDelimiters = mutableStateListOf<String>()
    val protectedArtists = mutableStateListOf<String>()

    var refreshTrigger by mutableIntStateOf(0)

    @Volatile
    private var threadSafeSnapshot: ArtistRulesSnapshot = ArtistRulesSnapshot(
        splitDelimiters = DEFAULT_DELIMITERS,
        protectedArtists = DEFAULT_PROTECTED_ARTISTS,
        minSongsForArtist = 1,
        groupSmallArtistsIntoOthers = true,
        artistAliases = emptyMap(),
        manuallyCreatedArtists = emptyList(),
        hiddenArtists = emptySet(),
        pinnedArtists = emptySet(),
        removedSongMap = emptyMap(),
        movedSongMap = emptyMap()
    )

    internal fun getThreadSafeSnapshot(): ArtistRulesSnapshot = threadSafeSnapshot

    private fun publishSnapshot() {
        threadSafeSnapshot = ArtistRulesSnapshot(
            splitDelimiters = splitDelimiters.toList(),
            protectedArtists = protectedArtists.toList(),
            minSongsForArtist = minSongsForArtist.coerceIn(1, 20),
            groupSmallArtistsIntoOthers = groupSmallArtistsIntoOthers,
            artistAliases = HashMap(artistAliases),
            manuallyCreatedArtists = manuallyCreatedArtists.toList(),
            hiddenArtists = hiddenArtists.toHashSet(),
            pinnedArtists = pinnedArtists.toHashSet(),
            removedSongMap = removedSongMap.mapValues { it.value.toHashSet() },
            movedSongMap = movedSongMap.mapValues { it.value.toList() }
        )
    }

    @Synchronized
    fun init(context: Context) {
        if (isInitialized && prefs != null) return
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
        loadData()
        isInitialized = true
    }

    private fun loadData() {
        val p = prefs ?: return
        hiddenArtists.clear()
        hiddenArtists.addAll(p.getStringSet("hidden_artists", emptySet()) ?: emptySet())

        pinnedArtists.clear()
        pinnedArtists.addAll(p.getStringSet("pinned_artists", emptySet()) ?: emptySet())

        artistAliases.clear()
        val aliasJson = p.getString("artist_aliases", null)
        if (aliasJson != null) {
            try {
                val obj = JSONObject(aliasJson)
                obj.keys().forEach { artistAliases[it] = obj.getString(it) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }

        manuallyCreatedArtists.clear()
        val customJson = p.getString("custom_artists", null)
        if (customJson != null) {
            try {
                val arr = JSONArray(customJson)
                for (i in 0 until arr.length()) {
                    manuallyCreatedArtists.add(arr.getString(i))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }

        removedSongMap.clear()
        val remJson = p.getString("removed_songs_map", null)
        if (remJson != null) {
            try {
                val obj = JSONObject(remJson)
                obj.keys().forEach { key ->
                    val arr = obj.getJSONArray(key)
                    val list = mutableListOf<Long>()
                    for (i in 0 until arr.length()) list.add(arr.getLong(i))
                    removedSongMap[key] = list
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }

        movedSongMap.clear()
        val movJson = p.getString("moved_songs_map", null)
        if (movJson != null) {
            try {
                val obj = JSONObject(movJson)
                obj.keys().forEach { key ->
                    val arr = obj.getJSONArray(key)
                    val list = mutableListOf<Long>()
                    for (i in 0 until arr.length()) list.add(arr.getLong(i))
                    movedSongMap[key] = list
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }

        customArtistImages.clear()
        val imgJson = p.getString("custom_artist_images", null)
        if (imgJson != null) {
            try {
                val obj = JSONObject(imgJson)
                obj.keys().forEach { customArtistImages[it] = obj.getString(it) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }

        // Phase 4: Load Artist Rules
        minSongsForArtist = p.getInt("rule_min_songs_for_artist", 1).coerceIn(1, 20)
        groupSmallArtistsIntoOthers = p.getBoolean("rule_group_into_others", true)

        splitDelimiters.clear()
        val delimJson = p.getString("rule_split_delimiters", null)
        if (delimJson != null) {
            try {
                val arr = JSONArray(delimJson)
                for (i in 0 until arr.length()) {
                    val d = arr.getString(i)
                    if (d.isNotBlank()) splitDelimiters.add(d)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
        if (splitDelimiters.isEmpty()) {
            splitDelimiters.addAll(DEFAULT_DELIMITERS)
        }

        protectedArtists.clear()
        val protJson = p.getString("rule_protected_artists", null)
        if (protJson != null) {
            try {
                val arr = JSONArray(protJson)
                for (i in 0 until arr.length()) {
                    val name = arr.getString(i)
                    if (name.isNotBlank()) protectedArtists.add(name)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        } else {
            protectedArtists.addAll(DEFAULT_PROTECTED_ARTISTS)
        }

        publishSnapshot()
    }

    fun saveData() {
        val p = prefs ?: return
        publishSnapshot()
        val snap = threadSafeSnapshot
        val imgSnap = HashMap(customArtistImages)

        refreshTrigger++

        ioScope.launch {
            try {
                val aliasObj = JSONObject()
                snap.artistAliases.forEach { (k, v) -> aliasObj.put(k, v) }

                val customArr = JSONArray()
                snap.manuallyCreatedArtists.forEach { customArr.put(it) }

                val remObj = JSONObject()
                snap.removedSongMap.forEach { (k, v) ->
                    val arr = JSONArray()
                    v.forEach { arr.put(it) }
                    remObj.put(k, arr)
                }

                val movObj = JSONObject()
                snap.movedSongMap.forEach { (k, v) ->
                    val arr = JSONArray()
                    v.forEach { arr.put(it) }
                    movObj.put(k, arr)
                }

                val imgObj = JSONObject()
                imgSnap.forEach { (k, v) -> imgObj.put(k, v) }

                val delimArr = JSONArray()
                snap.splitDelimiters.forEach { delimArr.put(it) }

                val protArr = JSONArray()
                snap.protectedArtists.forEach { protArr.put(it) }

                p.edit()
                    .putStringSet("hidden_artists", snap.hiddenArtists)
                    .putStringSet("pinned_artists", snap.pinnedArtists)
                    .putString("artist_aliases", aliasObj.toString())
                    .putString("custom_artists", customArr.toString())
                    .putString("removed_songs_map", remObj.toString())
                    .putString("moved_songs_map", movObj.toString())
                    .putString("custom_artist_images", imgObj.toString())
                    .putInt("rule_min_songs_for_artist", snap.minSongsForArtist)
                    .putBoolean("rule_group_into_others", snap.groupSmallArtistsIntoOthers)
                    .putString("rule_split_delimiters", delimArr.toString())
                    .putString("rule_protected_artists", protArr.toString())
                    .apply()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            }
        }
    }

    fun setMinSongsThreshold(min: Int) {
        minSongsForArtist = min.coerceIn(1, 20)
        saveData()
    }

    fun setGroupIntoOthers(enabled: Boolean) {
        groupSmallArtistsIntoOthers = enabled
        saveData()
    }

    fun addSplitDelimiter(delimiter: String) {
        val trimmed = delimiter.trim()
        if (trimmed.isNotBlank() && splitDelimiters.none { it.equals(trimmed, ignoreCase = true) }) {
            splitDelimiters.add(trimmed)
            saveData()
        }
    }

    fun removeSplitDelimiter(delimiter: String) {
        splitDelimiters.removeAll { it.equals(delimiter, ignoreCase = true) }
        saveData()
    }

    fun addProtectedArtist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotBlank() && protectedArtists.none { it.equals(trimmed, ignoreCase = true) }) {
            protectedArtists.add(trimmed)
            saveData()
        }
    }

    fun removeProtectedArtist(name: String) {
        protectedArtists.removeAll { it.equals(name, ignoreCase = true) }
        saveData()
    }

    fun resetArtistRulesToDefault() {
        minSongsForArtist = 1
        groupSmallArtistsIntoOthers = true
        splitDelimiters.clear()
        splitDelimiters.addAll(DEFAULT_DELIMITERS)
        protectedArtists.clear()
        protectedArtists.addAll(DEFAULT_PROTECTED_ARTISTS)
        saveData()
    }

    fun togglePinArtist(name: String) {
        if (pinnedArtists.contains(name)) {
            pinnedArtists.remove(name)
        } else {
            pinnedArtists.add(name)
        }
        saveData()
    }

    fun hideArtist(name: String) {
        if (!hiddenArtists.contains(name)) {
            hiddenArtists.add(name)
            saveData()
        }
    }

    fun mergeArtists(sourceName: String, targetName: String) {
        if (sourceName.equals(targetName, ignoreCase = true)) return
        artistAliases[sourceName] = targetName
        saveData()
    }

    fun setArtistCustomImage(
        context: Context,
        artistName: String,
        uri: Uri,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val previousPath = customArtistImages[artistName]
        ioScope.launch {
            val savedPath = try {
                val sanitized = artistName.replace(sanitizeFileRegex, "_").take(48)
                val targetFile = File(appContext.filesDir, "artist_${sanitized}_${System.currentTimeMillis()}.jpg")
                val copied = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                        true
                    }
                } ?: false
                if (copied && targetFile.exists() && targetFile.length() > 0L) {
                    if (!previousPath.isNullOrBlank() && previousPath != targetFile.absolutePath) {
                        try {
                            val oldFile = File(previousPath)
                            if (oldFile.exists()) oldFile.delete()
                        } catch (_: Exception) {}
                    }
                    targetFile.absolutePath
                } else {
                    try { if (targetFile.exists()) targetFile.delete() } catch (_: Exception) {}
                    null
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
                null
            }

            withContext(Dispatchers.Main.immediate) {
                if (savedPath != null) {
                    customArtistImages[artistName] = savedPath
                    saveData()
                    onComplete?.invoke(true)
                } else {
                    onComplete?.invoke(false)
                }
            }
        }
    }

    fun createNewArtist(name: String, initialSongs: List<Song> = emptyList()) {
        val trimmed = name.trim()
        if (trimmed.isNotBlank() && !manuallyCreatedArtists.any { it.equals(trimmed, ignoreCase = true) }) {
            manuallyCreatedArtists.add(trimmed)
            if (initialSongs.isNotEmpty()) {
                val list = movedSongMap.getOrPut(trimmed) { mutableListOf() }
                initialSongs.forEach { list.add(it.id) }
            }
            saveData()
        }
    }

    fun removeSongFromArtist(artistName: String, songId: Long) {
        val list = removedSongMap.getOrPut(artistName) { mutableListOf() }
        if (!list.contains(songId)) {
            list.add(songId)
            saveData()
        }
    }

    fun moveSongToArtist(song: Song, fromArtist: String, toArtist: String) {
        removeSongFromArtist(fromArtist, song.id)
        val list = movedSongMap.getOrPut(toArtist) { mutableListOf() }
        if (!list.contains(song.id)) {
            list.add(song.id)
        }
        saveData()
    }

    fun addSongToArtist(artistName: String, songId: Long) {
        removedSongMap[artistName]?.remove(songId)
        val list = movedSongMap.getOrPut(artistName) { mutableListOf() }
        if (!list.contains(songId)) {
            list.add(songId)
        }
        saveData()
    }
}

// =========================================================================
// 📌 REGEX-OPTIMIZED CANONICAL ARTIST PARSING ENGINE (Thread-Safe Snapshot)
// =========================================================================

object ArtistParsingEngine {
    private val promoWebsitesRegex = Regex(
        """(?i)\s*[\(\[\-–]\s*(?:pagalworld|ghantalele|djmaza|songsmp3|mp3mad|mirchifun|hungama|wynk|jiosaavn|gaana|pendujatt|mr-jatt|naasongs)[\w.\-]*\s*[\)\]]?"""
    )
    private val domainExtensionsRegex = Regex("""(?i)\b\w+\.(?:com|co|tv|pw|click|info|cool|in|org|net|xyz|me|club|top)\b""")
    private val htmlEntitiesRegex = Regex("""(?i)&?#\d+;?""")
    private val invalidCharPunctuation = Regex("""^[.,#\-_:;/\s\d]+$""")
    private val bracketsRegex = Regex("""[\(\[\{\}\]\)]""")
    private val leadingJunkRegex = Regex("""^[0-9.\-#\s]+""")
    private val whitespaceRegex = Regex("""\s+""")

    private fun buildDynamicSplitRegex(delimiters: List<String>): Regex? {
        val clean = delimiters.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return null
        val parts = clean.map { d ->
            val escaped = Regex.escape(d)
            if (d.all { it.isLetter() || it == '.' }) {
                val startsWord = d.first().isLetter()
                val endsWord = d.last().isLetter()
                "${if (startsWord) "\\b" else ""}$escaped${if (endsWord) "\\b" else ""}"
            } else {
                escaped
            }
        }
        return try {
            Regex("""\s*(?:${parts.joinToString("|")})\s*""", RegexOption.IGNORE_CASE)
        } catch (_: Exception) {
            Regex("""\s*(?:,|/|&|\bfeat\.|\bft\.|\bfeaturing\b)\s*""", RegexOption.IGNORE_CASE)
        }
    }

    fun sanitizeArtistName(raw: String): String {
        var clean = raw
        clean = htmlEntitiesRegex.replace(clean, " ")
        clean = promoWebsitesRegex.replace(clean, "")
        clean = domainExtensionsRegex.replace(clean, "")
        clean = bracketsRegex.replace(clean, "")
        clean = clean.trim()
        clean = leadingJunkRegex.replace(clean, "").trim()
        return clean
    }

    fun parseAndGroupArtists(allSongs: List<Song>): List<ArtistItem> {
        val snap = ArtistDataManager.getThreadSafeSnapshot()
        val intermediateMap = LinkedHashMap<String, ArrayList<Song>>()
        val delimitersSnapshot = snap.splitDelimiters
        val protectedSnapshot = snap.protectedArtists
        val minThreshold = snap.minSongsForArtist
        val groupOthers = snap.groupSmallArtistsIntoOthers
        val aliasSnapshot = snap.artistAliases
        val customArtistsSnapshot = snap.manuallyCreatedArtists
        val hiddenSet = snap.hiddenArtists
        val pinnedSet = snap.pinnedArtists
        val removedSnapshot = snap.removedSongMap
        val movedSnapshot = snap.movedSongMap
        val dynamicSplitRegex = buildDynamicSplitRegex(delimitersSnapshot)

        for (song in allSongs) {
            val rawArtist = song.artist.trim()
            if (rawArtist.isEmpty() || rawArtist.contains("unknown", ignoreCase = true)) {
                intermediateMap.getOrPut("Unknown Artist") { ArrayList() }.add(song)
            } else {
                var remainingText = rawArtist
                var matched = false

                for (prot in protectedSnapshot) {
                    if (prot.isNotBlank() && remainingText.contains(prot, ignoreCase = true)) {
                        intermediateMap.getOrPut(prot) { ArrayList() }.add(song)
                        remainingText = remainingText.replace(prot, " ", ignoreCase = true)
                        matched = true
                    }
                }

                val remainingTrimmed = remainingText.trim()
                if (remainingTrimmed.isNotEmpty()) {
                    val splitNames = if (dynamicSplitRegex != null) {
                        remainingTrimmed.split(dynamicSplitRegex)
                    } else {
                        listOf(remainingTrimmed)
                    }
                    for (part in splitNames) {
                        val clean = sanitizeArtistName(part)
                        if (clean.isNotBlank() && !clean.matches(invalidCharPunctuation)) {
                            intermediateMap.getOrPut(clean) { ArrayList() }.add(song)
                            matched = true
                        }
                    }
                }

                if (!matched) {
                    intermediateMap.getOrPut("Unknown Artist") { ArrayList() }.add(song)
                }
            }
        }

        val groupedPrefixMap = LinkedHashMap<String, ArrayList<Pair<String, List<Song>>>>()

        intermediateMap.forEach { (name, songs) ->
            val words = name.lowercase(Locale.getDefault()).split(whitespaceRegex).filter { it.isNotBlank() }
            val key = if (words.size >= 2) "${words[0]} ${words[1]}" else words.firstOrNull() ?: name.lowercase(Locale.getDefault())
            groupedPrefixMap.getOrPut(key) { ArrayList() }.add(name to songs)
        }

        val canonicalMap = LinkedHashMap<String, ArrayList<Song>>()
        val canonicalSongIds = LinkedHashMap<String, HashSet<Long>>()

        for ((_, group) in groupedPrefixMap) {
            val bestName = group.maxByOrNull { it.second.size }?.first ?: group.first().first
            val mergedSongs = canonicalMap.getOrPut(bestName) { ArrayList() }
            val idSet = canonicalSongIds.getOrPut(bestName) { HashSet() }

            group.forEach { (_, songs) ->
                songs.forEach { s ->
                    if (idSet.add(s.id)) {
                        mergedSongs.add(s)
                    }
                }
            }
        }

        val userMergedMap = LinkedHashMap<String, ArrayList<Song>>()
        val userMergedIds = LinkedHashMap<String, HashSet<Long>>()

        canonicalMap.forEach { (name, songs) ->
            var target = name
            val visited = HashSet<String>()
            while (aliasSnapshot.containsKey(target) && visited.add(target)) {
                target = aliasSnapshot[target] ?: target
            }
            val list = userMergedMap.getOrPut(target) { ArrayList() }
            val set = userMergedIds.getOrPut(target) { HashSet() }
            songs.forEach { s ->
                if (set.add(s.id)) {
                    list.add(s)
                }
            }
        }

        customArtistsSnapshot.forEach { customName ->
            var target = customName
            val visited = HashSet<String>()
            while (aliasSnapshot.containsKey(target) && visited.add(target)) {
                target = aliasSnapshot[target] ?: target
            }
            if (!userMergedMap.containsKey(target)) {
                userMergedMap[target] = ArrayList()
                userMergedIds[target] = HashSet()
            }
        }

        val finalResult = ArrayList<ArtistItem>(userMergedMap.size)
        val songLookup = allSongs.associateBy { it.id }

        val othersBucketSongs = ArrayList<Song>()
        val othersBucketIds = HashSet<Long>()

        userMergedMap.forEach { (name, songs) ->
            if (!hiddenSet.contains(name)) {
                val distinctSongs = ArrayList(songs)

                removedSnapshot[name]?.let { remSet ->
                    if (remSet.isNotEmpty()) {
                        distinctSongs.removeAll { remSet.contains(it.id) }
                    }
                }

                movedSnapshot[name]?.let { movedIds ->
                    if (movedIds.isNotEmpty()) {
                        val currentIds = distinctSongs.map { it.id }.toHashSet()
                        movedIds.forEach { mId ->
                            if (currentIds.add(mId)) {
                                songLookup[mId]?.let { distinctSongs.add(it) }
                            }
                        }
                    }
                }

                val isCustomCreated = customArtistsSnapshot.any { it.equals(name, ignoreCase = true) }
                val isPinned = pinnedSet.contains(name)
                val isUnknown = name.equals("Unknown Artist", ignoreCase = true)

                if (distinctSongs.isNotEmpty() || isCustomCreated) {
                    if (minThreshold > 1 && distinctSongs.size < minThreshold && !isPinned && !isCustomCreated && !isUnknown) {
                        if (groupOthers) {
                            distinctSongs.forEach { s ->
                                if (othersBucketIds.add(s.id)) {
                                    othersBucketSongs.add(s)
                                }
                            }
                        }
                    } else {
                        finalResult.add(
                            ArtistItem(
                                name = name,
                                songs = distinctSongs.toImmutableList(),
                                isPinned = isPinned
                            )
                        )
                    }
                }
            }
        }

        if (minThreshold > 1 && groupOthers && othersBucketSongs.isNotEmpty()) {
            finalResult.add(
                ArtistItem(
                    name = "Others",
                    songs = othersBucketSongs.toImmutableList(),
                    isPinned = false
                )
            )
        }

        return finalResult
    }
}

// Off-Thread Friendly Cache with Synchronous Frame-1 Peek (Zero "No artists found." Flash)
private object ArtistsTabCache {
    private var lastKey: List<Any>? = null
    private var lastResult: ImmutableList<ArtistItem> = persistentListOf()

    @Synchronized
    fun peekLast(): ImmutableList<ArtistItem> = lastResult

    @Synchronized
    fun getIfValid(key: List<Any>, artistsEmpty: Boolean): ImmutableList<ArtistItem>? {
        return if (lastKey == key && (lastResult.isNotEmpty() || artistsEmpty)) lastResult else null
    }

    fun compute(
        key: List<Any>,
        artistsSnapshot: List<ArtistItem>,
        allSongs: List<Song>,
        sortOrder: ArtistSortOrder,
        query: String
    ): ImmutableList<ArtistItem> {
        getIfValid(key, artistsSnapshot.isEmpty())?.let { return it }

        val trimmed = query.trim()
        val needsPlayCounts = sortOrder == ArtistSortOrder.MOST_PLAYED || sortOrder == ArtistSortOrder.LEAST_PLAYED
        val liveArtists = if (needsPlayCounts) {
            val liveSongsById = allSongs.associateBy { it.id }
            artistsSnapshot.map { a ->
                a.copy(songs = a.songs.map { liveSongsById[it.id] ?: it }.toImmutableList())
            }
        } else {
            artistsSnapshot
        }

        val filtered = if (trimmed.isEmpty()) liveArtists
        else liveArtists.filter { it.name.contains(trimmed, ignoreCase = true) }

        fun specialRank(name: String): Int = when {
            name.equals("Others", ignoreCase = true) -> 1
            name.equals("Unknown Artist", ignoreCase = true) -> 2
            else -> 0
        }

        val comparator = when (sortOrder) {
            ArtistSortOrder.NAME_A_TO_Z -> Comparator<ArtistItem> { a, b ->
                val ra = specialRank(a.name)
                val rb = specialRank(b.name)
                if (ra != rb) ra - rb else a.name.compareTo(b.name, true)
            }
            ArtistSortOrder.NAME_Z_TO_A -> Comparator<ArtistItem> { a, b ->
                val ra = specialRank(a.name)
                val rb = specialRank(b.name)
                if (ra != rb) ra - rb else b.name.compareTo(a.name, true)
            }
            ArtistSortOrder.MOST_TRACKS -> compareByDescending<ArtistItem> { it.songs.size }
            ArtistSortOrder.FEWEST_TRACKS -> compareBy<ArtistItem> { it.songs.size }
            ArtistSortOrder.MOST_PLAYED -> compareByDescending<ArtistItem> { a ->
                a.songs.sumOf { it.playCount }
            }.thenBy { it.name.lowercase(Locale.getDefault()) }
            ArtistSortOrder.LEAST_PLAYED -> compareBy<ArtistItem> { a ->
                a.songs.sumOf { it.playCount }
            }.thenBy { it.name.lowercase(Locale.getDefault()) }
        }

        val pinned = filtered.filter { it.isPinned }.sortedWith(comparator)
        val unpinned = filtered.filter { !it.isPinned }.sortedWith(comparator)
        val computed = (pinned + unpinned).toImmutableList()
        synchronized(this) {
            lastKey = key
            lastResult = computed
        }
        return computed
    }
}

// =========================================================================
// 📌 PHASE 4: ARTIST RULES MANAGEMENT SCREEN (Spring Chips + Press Scale)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ArtistRulesScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val thresholdOptions = remember { listOf(1, 2, 3, 5, 10) }

    var newDelimiterInput by remember { mutableStateOf("") }
    var newProtectedInput by remember { mutableStateOf("") }

    val totalArtistsCount = manager.parsedArtistsList.size
    val othersCount = manager.parsedArtistsList.find { it.name == "Others" }?.songs?.size ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                GlassBackButton(
                    isDark = isDark,
                    onClick = {
                        manager.triggerHapticFeedback(false)
                        onBack()
                    }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Artist Grouping Rules", color = textColor, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Control splitting, minimum tracks & whitelists", color = Color(0xFF64748B), fontSize = 11.5.sp)
                }
            }

            Button(
                onClick = {
                    manager.triggerHapticFeedback(true)
                    ArtistDataManager.resetArtistRulesToDefault()
                    manager.refreshArtistsInBackground()
                },
                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                border = BorderStroke(1.dp, glassBorderBrush),
                shape = ArtistChipShape10,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.pressScale()
            ) {
                Text("Reset", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "artist_rules_live_preview", contentType = "preview_card") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistCardShape16)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.2.dp, accent.copy(alpha = 0.55f), ArtistCardShape16)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Live Result Preview", color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = if (othersCount > 0) {
                                "$totalArtistsCount artist groups ($othersCount tracks in 'Others')"
                            } else {
                                "$totalArtistsCount artist groups active"
                            },
                            color = textColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text("🎙️", fontSize = 22.sp)
                }
            }

            item(key = "artist_rules_min_tracks", contentType = "min_tracks_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistCardShape20)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, ArtistCardShape20)
                        .padding(16.dp)
                ) {
                    Text("Minimum Tracks per Artist", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Prevent one-off collaborations from cluttering your Artists tab.", color = Color(0xFF64748B), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        thresholdOptions.forEach { count ->
                            val isSel = ArtistDataManager.minSongsForArtist == count
                            val pillBg by animateColorAsState(
                                targetValue = if (isSel) accent else cardBg,
                                animationSpec = MelovishMotion.effectSpring(),
                                label = "thresholdPillBg_$count"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(ArtistChipShape10)
                                    .background(pillBg)
                                    .border(
                                        1.2.dp,
                                        if (isSel) accentBorderBrush else glassBorderBrush,
                                        ArtistChipShape10
                                    )
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        ArtistDataManager.setMinSongsThreshold(count)
                                        manager.refreshArtistsInBackground()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (count == 1) "All" else "$count+",
                                    color = if (isSel) Color.White else textColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = ArtistDataManager.minSongsForArtist > 1,
                        enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                        exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bundle Smaller Artists into 'Others'", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("If off, artists below threshold are hidden from the tab.", color = Color(0xFF64748B), fontSize = 11.5.sp)
                            }
                            Switch(
                                checked = ArtistDataManager.groupSmallArtistsIntoOthers,
                                onCheckedChange = {
                                    manager.triggerHapticFeedback(false)
                                    ArtistDataManager.setGroupIntoOthers(it)
                                    manager.refreshArtistsInBackground()
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                            )
                        }
                    }
                }
            }

            item(key = "artist_rules_delimiters", contentType = "delimiters_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistCardShape20)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, ArtistCardShape20)
                        .padding(16.dp)
                ) {
                    Text("Artist Split Delimiters", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Symbols or words used to separate featured artists.", color = Color(0xFF64748B), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ArtistDataManager.splitDelimiters, key = { "del_$it" }) { delim ->
                            Row(
                                modifier = Modifier
                                    .animateItemPlacement(spring(stiffness = 600f, dampingRatio = 0.85f))
                                    .clip(ArtistChipShape10)
                                    .background(accent.copy(alpha = 0.14f))
                                    .border(1.dp, accent.copy(alpha = 0.5f), ArtistChipShape10)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(delim, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "✕",
                                    color = Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        ArtistDataManager.removeSplitDelimiter(delim)
                                        manager.refreshArtistsInBackground()
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newDelimiterInput,
                            onValueChange = { newDelimiterInput = it },
                            placeholder = { Text("Add delimiter (e.g. ; or x)", color = Color(0xFF64748B), fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = ArtistRowShape12,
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
                        Button(
                            onClick = {
                                if (newDelimiterInput.isNotBlank()) {
                                    manager.triggerHapticFeedback(false)
                                    ArtistDataManager.addSplitDelimiter(newDelimiterInput)
                                    newDelimiterInput = ""
                                    manager.refreshArtistsInBackground()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = ArtistRowShape12,
                            modifier = Modifier.height(52.dp).pressScale()
                        ) {
                            Text("+ Add", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item(key = "artist_rules_whitelist", contentType = "whitelist_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistCardShape20)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, ArtistCardShape20)
                        .padding(16.dp)
                ) {
                    Text("Protected Artist Whitelist", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Duo or band names that should never be split at '&' or '-'.", color = Color(0xFF64748B), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ArtistDataManager.protectedArtists, key = { "prot_$it" }) { prot ->
                            Row(
                                modifier = Modifier
                                    .animateItemPlacement(spring(stiffness = 600f, dampingRatio = 0.85f))
                                    .clip(ArtistChipShape10)
                                    .background(cardBg)
                                    .border(1.dp, glassBorderBrush, ArtistChipShape10)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(prot, color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "✕",
                                    color = Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        ArtistDataManager.removeProtectedArtist(prot)
                                        manager.refreshArtistsInBackground()
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newProtectedInput,
                            onValueChange = { newProtectedInput = it },
                            placeholder = { Text("e.g. Vishal & Shekhar", color = Color(0xFF64748B), fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = ArtistRowShape12,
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
                        Button(
                            onClick = {
                                if (newProtectedInput.isNotBlank()) {
                                    manager.triggerHapticFeedback(false)
                                    ArtistDataManager.addProtectedArtist(newProtectedInput)
                                    newProtectedInput = ""
                                    manager.refreshArtistsInBackground()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = ArtistRowShape12,
                            modifier = Modifier.height(52.dp).pressScale()
                        ) {
                            Text("+ Add", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 ROOT ARTIST ACTION MODAL (AnimatedSheetContainer + Press Scale)
// =========================================================================

@UnstableApi
@Composable
fun RootArtistActionModal(
    artist: ArtistItem,
    manager: MusicManager,
    isDark: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val accentColor = manager.accentColor
    var artistToMergeSource by remember { mutableStateOf<ArtistItem?>(null) }
    var artistForCustomImage by remember { mutableStateOf<ArtistItem?>(null) }

    val modalScrollInterceptor = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = Offset.Zero
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
        }
    }

    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val targetArtist = artistForCustomImage
        artistForCustomImage = null
        if (uri != null && targetArtist != null) {
            ArtistDataManager.setArtistCustomImage(context, targetArtist.name, uri) { success ->
                if (success) {
                    manager.refreshArtistsInBackground()
                    Toast.makeText(context, "Artist image updated!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Could not update artist photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
        onDismiss()
    }

    if (artistToMergeSource != null) {
        val src = artistToMergeSource!!
        var mergeSearchQuery by remember { mutableStateOf("") }
        val targetCandidates by produceState(
            initialValue = emptyList<ArtistItem>(),
            src.name,
            mergeSearchQuery,
            manager.parsedArtistsList.size
        ) {
            val snapshot = manager.parsedArtistsList.toList()
            val q = mergeSearchQuery.trim()
            if (q.isNotEmpty()) delay(60L)
            value = withContext(Dispatchers.Default) {
                snapshot.filter { it.name != src.name && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }
            }
        }

        AnimatedSheetContainer(
            manager = manager,
            onDismiss = { artistToMergeSource = null }
        ) { dismissMerge ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .imePadding()
                    .navigationBarsPadding()
                    .clip(ArtistSheetShape28)
                    .background(dialogSurface)
                    .border(1.5.dp, glassBorderBrush, ArtistSheetShape28)
                    .nestedScroll(modalScrollInterceptor)
                    .padding(20.dp)
            ) {
                Column {
                    Text("Merge '${src.name}' into:", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = mergeSearchQuery,
                        onValueChange = { mergeSearchQuery = it },
                        placeholder = { Text("Search target artist...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = textColor,
                            unfocusedTextColor = textColor,
                            focusedContainerColor = cardBg,
                            unfocusedContainerColor = cardBg,
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = manager.getCurrentBorderColor(),
                            cursorColor = accentColor
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            items = targetCandidates,
                            key = { it.name },
                            contentType = { "merge_target_row" }
                        ) { targetArtist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ArtistRowShape12)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, ArtistRowShape12)
                                    .clickable {
                                        ArtistDataManager.mergeArtists(src.name, targetArtist.name)
                                        manager.refreshArtistsInBackground()
                                        Toast.makeText(context, "Merged into ${targetArtist.name}", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🎙", fontSize = 18.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(targetArtist.name, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = dismissMerge,
                        modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                        border = BorderStroke(1.2.dp, glassBorderBrush),
                        shape = ArtistRowShape12
                    ) {
                        Text("Back", color = textColor, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(ArtistSheetShape28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, ArtistSheetShape28)
                .nestedScroll(modalScrollInterceptor)
                .padding(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 6.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text(artist.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistRowShape12)
                        .clickable {
                            ArtistDataManager.togglePinArtist(artist.name)
                            manager.refreshArtistsInBackground()
                            onDismiss()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (artist.isPinned) "📍" else "📌", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Pin / Unpin from top", fontSize = 15.sp, color = textColor, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistRowShape12)
                        .clickable {
                            artistForCustomImage = artist
                            imagePickerLauncher.launch("image/*")
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🖼", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Change artist photo...", fontSize = 15.sp, color = textColor, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistRowShape12)
                        .clickable {
                            addArtistToFavouritePlaylists(context, manager, artist)
                            onDismiss()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⭐", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Add to Favourite Playlists (Home)", fontSize = 15.sp, color = textColor, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistRowShape12)
                        .clickable {
                            artistToMergeSource = artist
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔀", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Merge into another artist...", fontSize = 15.sp, color = textColor, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ArtistRowShape12)
                        .clickable {
                            ArtistDataManager.hideArtist(artist.name)
                            manager.refreshArtistsInBackground()
                            onDismiss()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🚫", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Hide artist group", fontSize = 15.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = ArtistRowShape12
                ) {
                    Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun rememberExistingImageFile(path: String?): File? {
    val file by produceState<File?>(initialValue = null, key1 = path) {
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                File(path).takeIf { it.exists() }
            }
        }
    }
    return file
}

// =========================================================================
// 📌 1:1 DYNAMIC SQUARE ARTIST CARD
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ArtistSquareCard(
    artist: ArtistItem,
    manager: MusicManager,
    isDark: Boolean,
    cardBg: Color,
    glassBorderBrush: Brush,
    accentColor: Color,
    textColor: Color,
    isHero: Boolean,
    gridColumns: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val customImgPath = ArtistDataManager.customArtistImages[artist.name]
    val existingCustomFile = rememberExistingImageFile(customImgPath)
    val firstSong = artist.songs.firstOrNull()
    val accentBorderBrush = remember(accentColor) { Brush.linearGradient(listOf(accentColor, accentColor)) }

    var albumArtBitmap by remember(firstSong?.id, customImgPath) {
        mutableStateOf(if (customImgPath == null && firstSong != null) manager.getCachedAlbumArt(firstSong.id) else null)
    }

    LaunchedEffect(firstSong?.id, customImgPath) {
        if (customImgPath == null && firstSong != null &&
            !manager.hasConfirmedNoAlbumArt(firstSong.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(firstSong)
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(ArtistCardShape18)
            .background(cardBg)
            .border(
                width = if (artist.isPinned) 1.6.dp else 1.2.dp,
                brush = if (artist.isPinned) accentBorderBrush else glassBorderBrush,
                shape = ArtistCardShape18
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (artist.isPinned) {
            Text("📌", fontSize = 11.sp, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).zIndex(2f))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (gridColumns == 4) 24.dp else if (isHero) 32.dp else 28.dp),
            contentAlignment = Alignment.Center
        ) {
            if (existingCustomFile != null) {
                AsyncImage(
                    model = existingCustomFile,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (safeBmp != null) {
                val badgeFraction = when (gridColumns) {
                    2 -> if (isHero) 0.58f else 0.54f
                    3 -> 0.52f
                    else -> 0.48f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(badgeFraction)
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .border(1.5.dp, accentColor.copy(alpha = 0.5f), CircleShape)
                ) {
                    Image(
                        bitmap = safeBmp.asImageBitmap(),
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                val badgeFraction = when (gridColumns) {
                    2 -> if (isHero) 0.56f else 0.52f
                    3 -> 0.50f
                    else -> 0.48f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(badgeFraction)
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.15f))
                        .border(1.5.dp, accentColor.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (artist.name == "Others") "👥" else "🎙️",
                        fontSize = when (gridColumns) {
                            2 -> if (isHero) 32.sp else 28.sp
                            3 -> 22.sp
                            else -> 17.sp
                        }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = if (gridColumns == 4) 6.dp else 10.dp,
                    end = if (gridColumns == 4) 6.dp else 10.dp,
                    bottom = if (gridColumns == 4) 8.dp else if (isHero) 14.dp else 10.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = artist.name,
                    color = textColor,
                    fontSize = when (gridColumns) {
                        2 -> if (isHero) 14.5.sp else 13.5.sp
                        3 -> 12.sp
                        else -> 10.5.sp
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (!isHero && gridColumns < 4) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${artist.songs.size} tracks",
                        color = Color(0xFF64748B),
                        fontSize = if (gridColumns == 2) 10.sp else 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// =========================================================================
// 📌 ARTISTS SCREEN (Style A Slim Header + Off-Thread Zero-Flash Cache)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ArtistsScreen(
    manager: MusicManager,
    listState: LazyListState,
    gridState: LazyGridState = rememberLazyGridState(),
    onArtistClick: (ArtistItem) -> Unit,
    onArtistLongClick: (ArtistItem) -> Unit,
    onOpenCreateArtist: () -> Unit = {},
    onOpenGridSizeDialog: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        ArtistDataManager.init(context)
        if (manager.parsedArtistsList.isEmpty() && manager.allSongs.isNotEmpty()) {
            manager.refreshArtistsInBackground()
        }
    }

    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accentColor = manager.accentColor
    val accentBorderBrush = remember(accentColor) { Brush.linearGradient(listOf(accentColor, accentColor)) }
    val coroutineScope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var isSearchFieldVisible by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val currentSort = manager.artistsSortOrder
    val needsPlayCountVersion = currentSort == ArtistSortOrder.MOST_PLAYED || currentSort == ArtistSortOrder.LEAST_PLAYED
    val cacheKey = remember(
        manager.parsedArtistsList.size,
        if (needsPlayCountVersion) manager.libraryVersion else manager.allSongs.size,
        ArtistDataManager.refreshTrigger,
        currentSort,
        query.trim()
    ) {
        listOf(
            manager.parsedArtistsList.size,
            if (needsPlayCountVersion) manager.libraryVersion else manager.allSongs.size,
            ArtistDataManager.refreshTrigger,
            currentSort,
            query.trim()
        )
    }

    val sortedArtists: ImmutableList<ArtistItem> by produceState(
        initialValue = ArtistsTabCache.getIfValid(cacheKey, manager.parsedArtistsList.isEmpty())
            ?: ArtistsTabCache.peekLast(),
        key1 = cacheKey
    ) {
        ArtistsTabCache.getIfValid(cacheKey, manager.parsedArtistsList.isEmpty())?.let { cached ->
            value = cached
            return@produceState
        }
        val artistsSnap = manager.parsedArtistsList.toList()
        val songsSnap = if (needsPlayCountVersion) manager.allSongs.toList() else emptyList()
        val trimmedQuery = query.trim()
        if (trimmedQuery.isNotEmpty()) delay(50L)
        value = withContext(Dispatchers.Default) {
            ArtistsTabCache.compute(
                key = cacheKey,
                artistsSnapshot = artistsSnap,
                allSongs = songsSnap,
                sortOrder = currentSort,
                query = trimmedQuery
            )
        }
    }

    var previousSortOrder by remember { mutableStateOf(manager.artistsSortOrder) }
    LaunchedEffect(manager.artistsSortOrder) {
        if (manager.artistsSortOrder != previousSortOrder) {
            previousSortOrder = manager.artistsSortOrder
            coroutineScope.launch {
                try { listState.scrollToItem(0) } catch (_: Exception) {}
                try { gridState.scrollToItem(0) } catch (_: Exception) {}
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            // Style A: Slim single-line header matching Library ("Folders & Storage")
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "Artists",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(ArtistChipShape10)
                            .background(cardBg)
                            .border(1.1.dp, glassBorderBrush, ArtistChipShape10)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${sortedArtists.size}",
                            color = accentColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                isSearchFieldVisible = !isSearchFieldVisible
                                if (!isSearchFieldVisible) query = ""
                            }
                            .clip(CircleShape)
                            .background(if (isSearchFieldVisible || query.isNotEmpty()) accentColor.copy(alpha = 0.22f) else cardBg)
                            .border(
                                1.2.dp,
                                if (isSearchFieldVisible || query.isNotEmpty()) accentBorderBrush else glassBorderBrush,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔍", fontSize = 15.sp)
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    manager.cycleNextArtistsViewMode()
                                },
                                onLongClick = {
                                    manager.triggerHapticFeedback(true)
                                    onOpenGridSizeDialog()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = manager.artistsViewMode, tint = accentColor, modifier = Modifier.size(16.dp))
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .bounceClick {
                                    manager.triggerHapticFeedback(false)
                                    showSortMenu = true
                                }
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accentColor, modifier = Modifier.size(18.dp))
                        }

                        GlassmorphicDropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            manager = manager
                        ) {
                            listOf(
                                Pair("Name (A to Z)", ArtistSortOrder.NAME_A_TO_Z),
                                Pair("Name (Z to A)", ArtistSortOrder.NAME_Z_TO_A),
                                Pair("Most Tracks", ArtistSortOrder.MOST_TRACKS),
                                Pair("Fewest Tracks", ArtistSortOrder.FEWEST_TRACKS),
                                Pair("Most Played", ArtistSortOrder.MOST_PLAYED),
                                Pair("Least Played", ArtistSortOrder.LEAST_PLAYED)
                            ).forEach { (label, order) ->
                                GlassDropdownMenuItem(
                                    text = label,
                                    isSelected = manager.artistsSortOrder == order,
                                    manager = manager,
                                    onClick = {
                                        manager.setPersistentArtistsSort(order)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                onOpenCreateArtist()
                            }
                            .clip(CircleShape)
                            .background(accentColor)
                            .border(1.2.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AddTrackActionVector(tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchFieldVisible,
                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(130))
            ) {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search artists...", color = Color(0xFF64748B)) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        shape = ArtistCardShape16,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = textColor,
                            unfocusedTextColor = textColor,
                            focusedContainerColor = cardBg,
                            unfocusedContainerColor = cardBg,
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = manager.getCurrentBorderColor(),
                            cursorColor = accentColor
                        ),
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                Text(
                                    text = "✕",
                                    color = Color(0xFF64748B),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { query = "" }
                                        .padding(8.dp)
                                )
                            }
                        },
                        singleLine = true
                    )
                }
            }

            if (sortedArtists.isEmpty() && !manager.isScanningStorage && !manager.isInitialLoading) {
                Box(modifier = Modifier.fillMaxSize().padding(bottom = 120.dp), contentAlignment = Alignment.Center) {
                    Text("No artists found.", color = Color(0xFF64748B))
                }
            } else {
                AnimatedContent(
                    targetState = manager.artistsViewMode,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "artistsViewModeMorph"
                ) { viewMode ->
                    when (viewMode) {
                        GridViewMode.LIST -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = sortedArtists,
                                    key = { it.name },
                                    contentType = { "artist_list_row" }
                                ) { artist ->
                                    val customImg = ArtistDataManager.customArtistImages[artist.name]
                                    val existingCustomFile = rememberExistingImageFile(customImg)
                                    val firstSong = artist.songs.firstOrNull()
                                    var albumArtBitmap by remember(firstSong?.id, customImg) {
                                        mutableStateOf(if (customImg == null && firstSong != null) manager.getCachedAlbumArt(firstSong.id) else null)
                                    }

                                    LaunchedEffect(firstSong?.id, customImg) {
                                        if (customImg == null && firstSong != null &&
                                            !manager.hasConfirmedNoAlbumArt(firstSong.id) &&
                                            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
                                        ) {
                                            albumArtBitmap = manager.loadAlbumArtAsync(firstSong)
                                        }
                                    }
                                    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(ArtistCardShape18)
                                            .background(cardBg)
                                            .border(
                                                width = if (artist.isPinned) 1.6.dp else 1.2.dp,
                                                brush = if (artist.isPinned) accentBorderBrush else glassBorderBrush,
                                                shape = ArtistCardShape18
                                            )
                                            .combinedClickable(
                                                onClick = { onArtistClick(artist) },
                                                onLongClick = { onArtistLongClick(artist) }
                                            )
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(accentColor.copy(alpha = 0.15f))
                                                .border(1.5.dp, accentColor.copy(alpha = 0.5f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (existingCustomFile != null) {
                                                AsyncImage(
                                                    model = existingCustomFile,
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
                                                Text(if (artist.name == "Others") "👥" else "🎙️", fontSize = 20.sp)
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(artist.name, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                if (artist.isPinned) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("📌", fontSize = 11.sp)
                                                }
                                            }
                                            val isPlaySort = currentSort == ArtistSortOrder.MOST_PLAYED || currentSort == ArtistSortOrder.LEAST_PLAYED
                                            val totalPlays = remember(artist.songs) { artist.songs.sumOf { it.playCount } }
                                            val subtitle = if (isPlaySort) {
                                                "$totalPlays ${if (totalPlays == 1) "play" else "plays"} • ${artist.songs.size} ${if (artist.songs.size == 1) "track" else "tracks"}"
                                            } else {
                                                "${artist.songs.size} ${if (artist.songs.size == 1) "track" else "tracks"}"
                                            }
                                            Text(subtitle, color = Color(0xFF64748B), fontSize = 12.sp)
                                        }
                                        Text("⋮", fontSize = 20.sp, color = textColor, modifier = Modifier.bounceClick { onArtistLongClick(artist) }.padding(4.dp))
                                    }
                                }
                            }
                        }
                        GridViewMode.GRID_2 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedArtists,
                                    key = { it.name },
                                    contentType = { "artist_grid_card_2" }
                                ) { artist ->
                                    ArtistSquareCard(
                                        artist = artist,
                                        manager = manager,
                                        isDark = manager.isDarkMode,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        accentColor = accentColor,
                                        textColor = textColor,
                                        isHero = false,
                                        gridColumns = 2,
                                        onClick = { onArtistClick(artist) },
                                        onLongClick = { onArtistLongClick(artist) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_3 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedArtists,
                                    key = { it.name },
                                    contentType = { "artist_grid_card_3" }
                                ) { artist ->
                                    ArtistSquareCard(
                                        artist = artist,
                                        manager = manager,
                                        isDark = manager.isDarkMode,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        accentColor = accentColor,
                                        textColor = textColor,
                                        isHero = false,
                                        gridColumns = 3,
                                        onClick = { onArtistClick(artist) },
                                        onLongClick = { onArtistLongClick(artist) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_4 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedArtists,
                                    key = { it.name },
                                    contentType = { "artist_grid_card_4" }
                                ) { artist ->
                                    ArtistSquareCard(
                                        artist = artist,
                                        manager = manager,
                                        isDark = manager.isDarkMode,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        accentColor = accentColor,
                                        textColor = textColor,
                                        isHero = false,
                                        gridColumns = 4,
                                        onClick = { onArtistClick(artist) },
                                        onLongClick = { onArtistLongClick(artist) }
                                    )
                                }
                            }
                        }
                        GridViewMode.HERO_GRID -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedArtists,
                                    key = { it.name },
                                    contentType = { "artist_grid_hero" }
                                ) { artist ->
                                    ArtistSquareCard(
                                        artist = artist,
                                        manager = manager,
                                        isDark = manager.isDarkMode,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        accentColor = accentColor,
                                        textColor = textColor,
                                        isHero = true,
                                        gridColumns = 2,
                                        onClick = { onArtistClick(artist) },
                                        onLongClick = { onArtistLongClick(artist) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (sortedArtists.isNotEmpty()) {
            if (manager.artistsViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = sortedArtists.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 118.dp else 56.dp,
                    bottomPadding = 148.dp,
                    labelForIndex = { idx ->
                        artistFastScrollLabel(sortedArtists[idx], manager.artistsSortOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = sortedArtists.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 118.dp else 56.dp,
                    bottomPadding = 148.dp,
                    labelForIndex = { idx ->
                        artistFastScrollLabel(sortedArtists[idx], manager.artistsSortOrder)
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 ARTIST DETAIL SCREEN (O(1) Live Song Sync + In-Screen Search)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ArtistDetailScreen(
    artistItem: ArtistItem,
    manager: MusicManager,
    isDark: Boolean,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    gridState: LazyGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() },
    onBack: () -> Unit,
    onSongMenuClick: (Song) -> Unit,
    onSongClick: (Song, List<Song>) -> Unit = { song, list -> manager.playSong(song, list, artistItem.name) },
    onOpenGridSizeDialog: () -> Unit = {},
    onOpenAddSongsDialog: () -> Unit = {},
    selectedSongIds: Set<Long> = emptySet(),
    onSongLongClick: (Song) -> Unit = {},
    onToggleSongSelection: (Song) -> Unit = {}
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val isSelectionMode = selectedSongIds.isNotEmpty()

    var showSortMenu by remember { mutableStateOf(false) }
    var isSearchFieldVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(enabled = !isSelectionMode && isSearchFieldVisible) {
        isSearchFieldVisible = false
        searchQuery = ""
    }

    val currentSongs = remember(
        artistItem.name,
        manager.parsedArtistsList.size,
        manager.libraryVersion,
        ArtistDataManager.refreshTrigger
    ) {
        val base = manager.parsedArtistsList
            .find { it.name.equals(artistItem.name, ignoreCase = true) }
            ?.songs ?: artistItem.songs
        base.map { manager.getSongById(it.id) ?: it }.toImmutableList()
    }
    val innerSortOrder = manager.artistInnerSortOrder

    val sortedSongs: ImmutableList<Song> = remember(currentSongs, innerSortOrder) {
        when (innerSortOrder) {
            SongSortOrder.A_TO_Z -> currentSongs.sortedBy { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.Z_TO_A -> currentSongs.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.DURATION -> currentSongs.sortedByDescending { it.duration }
            SongSortOrder.FILE_SIZE -> currentSongs.sortedByDescending { it.size }
            SongSortOrder.NEWEST -> currentSongs.sortedByDescending { it.id }
            SongSortOrder.OLDEST -> currentSongs.sortedBy { it.id }
            SongSortOrder.ARTIST -> currentSongs.sortedBy { it.artist.lowercase(Locale.getDefault()) }
            SongSortOrder.MOST_PLAYED -> currentSongs.sortedWith(
                compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
            )
        }.toImmutableList()
    }

    val filteredSearchSongs: ImmutableList<Song> by produceState(
        initialValue = sortedSongs,
        sortedSongs,
        searchQuery
    ) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            value = sortedSongs
        } else {
            delay(60L)
            val snap = sortedSongs
            value = withContext(Dispatchers.Default) {
                snap.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true)
                }.toImmutableList()
            }
        }
    }

    val isActivelyFiltering = searchQuery.isNotBlank()
    val displayedSongs: ImmutableList<Song> = if (!isActivelyFiltering) sortedSongs else filteredSearchSongs

    var previousInnerSort by remember { mutableStateOf(innerSortOrder) }
    LaunchedEffect(innerSortOrder) {
        if (innerSortOrder != previousInnerSort) {
            previousInnerSort = innerSortOrder
            try { listState.scrollToItem(0) } catch (_: Exception) {}
            try { gridState.scrollToItem(0) } catch (_: Exception) {}
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    GlassBackButton(isDark = isDark, onClick = onBack)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(artistItem.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (isActivelyFiltering) {
                                "${displayedSongs.size} of ${sortedSongs.size} tracks"
                            } else {
                                "${sortedSongs.size} tracks"
                            },
                            fontSize = 12.sp,
                            color = if (isActivelyFiltering) accent else Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                isSearchFieldVisible = !isSearchFieldVisible
                                if (!isSearchFieldVisible) searchQuery = ""
                            }
                            .clip(CircleShape)
                            .background(if (isSearchFieldVisible || searchQuery.isNotEmpty()) accent.copy(alpha = 0.22f) else cardBg)
                            .border(
                                1.2.dp,
                                if (isSearchFieldVisible || searchQuery.isNotEmpty()) accentBorderBrush else glassBorderBrush,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔍", fontSize = 14.sp)
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick { onOpenAddSongsDialog() }
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AddTrackActionVector(tint = accent, modifier = Modifier.size(17.dp))
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = { manager.cycleNextArtistInnerViewMode() },
                                onLongClick = onOpenGridSizeDialog
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = manager.artistInnerViewMode, tint = accent, modifier = Modifier.size(15.dp))
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .bounceClick { showSortMenu = true }
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accent, modifier = Modifier.size(17.dp))
                        }

                        GlassmorphicDropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            manager = manager
                        ) {
                            listOf(
                                Pair("A to Z", SongSortOrder.A_TO_Z),
                                Pair("Z to A", SongSortOrder.Z_TO_A),
                                Pair("Duration", SongSortOrder.DURATION),
                                Pair("File Size", SongSortOrder.FILE_SIZE),
                                Pair("Newest First", SongSortOrder.NEWEST),
                                Pair("Most Played", SongSortOrder.MOST_PLAYED)
                            ).forEach { (label, order) ->
                                GlassDropdownMenuItem(
                                    text = label,
                                    isSelected = manager.artistInnerSortOrder == order,
                                    manager = manager,
                                    onClick = {
                                        manager.setPersistentArtistInnerSort(order)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick {
                                if (displayedSongs.isNotEmpty()) {
                                    manager.playShuffled(displayedSongs, artistItem.name)
                                }
                            }
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        ShuffleActionVector(tint = accent, modifier = Modifier.size(19.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchFieldVisible,
                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(130))
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search in ${artistItem.name}...", color = Color(0xFF64748B), fontSize = 13.5.sp) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    shape = ArtistCardShape16,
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
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = Color(0xFF64748B),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        searchQuery = ""
                                    }
                                    .padding(8.dp)
                            )
                        }
                    },
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displayedSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isActivelyFiltering) {
                            "No tracks match \"${searchQuery.trim()}\"."
                        } else {
                            "No tracks available for this artist."
                        },
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                AnimatedContent(
                    targetState = manager.artistInnerViewMode,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "artistDetailViewModeMorph"
                ) { viewMode ->
                    when (viewMode) {
                        GridViewMode.LIST -> {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(bottom = 120.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "universal_song_row" }
                                ) { song ->
                                    UniversalSongRow(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_2 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "artist_inner_card_2" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_3 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "artist_inner_card_3" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_4 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "artist_inner_card_4" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.HERO_GRID -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "artist_inner_card_hero" }
                                ) { song ->
                                    HeroAlbumCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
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

        if (displayedSongs.isNotEmpty()) {
            if (manager.artistInnerViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], manager.artistInnerSortOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], manager.artistInnerSortOrder)
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 ARTIST ADD SONGS DIALOG (AnimatedSheetContainer + Off-Thread Search)
// =========================================================================

@UnstableApi
@Composable
fun ArtistAddSongsDialog(
    artistName: String,
    manager: MusicManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val accent = manager.accentColor

    val currentArtistSongs = manager.parsedArtistsList
        .find { it.name.equals(artistName, ignoreCase = true) }
        ?.songs ?: persistentListOf()
    val justAddedIds = remember(artistName) { mutableStateMapOf<Long, Boolean>() }
    val currentSongIdSet = remember(currentArtistSongs, justAddedIds.size) {
        HashSet<Long>(currentArtistSongs.size + justAddedIds.size).apply {
            currentArtistSongs.forEach { add(it.id) }
            addAll(justAddedIds.keys)
        }
    }

    var addSongSearch by remember { mutableStateOf("") }
    val candidates: ImmutableList<Song> by produceState<ImmutableList<Song>>(
        initialValue = persistentListOf(),
        addSongSearch,
        currentSongIdSet,
        manager.libraryVersion
    ) {
        val q = addSongSearch.trim()
        val snapshot = manager.allSongs.toList()
        if (q.isNotEmpty()) delay(60L)
        value = withContext(Dispatchers.Default) {
            snapshot.filter {
                !currentSongIdSet.contains(it.id) &&
                    (q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true))
            }.toImmutableList()
        }
    }

    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .imePadding()
                .navigationBarsPadding()
                .clip(ArtistSheetShape28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, ArtistSheetShape28)
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Add Songs to $artistName", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = textColor)
                    Button(
                        onClick = dismissSheet,
                        shape = ArtistBtnShape8,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.pressScale()
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = addSongSearch,
                    onValueChange = { addSongSearch = it },
                    placeholder = { Text("Search songs to add...", color = Color(0xFF64748B)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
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
                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        items = candidates,
                        key = { it.id },
                        contentType = { "add_song_candidate_row" }
                    ) { song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ArtistRowShape12)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, ArtistRowShape12)
                                .clickable {
                                    justAddedIds[song.id] = true
                                    ArtistDataManager.addSongToArtist(artistName, song.id)
                                    manager.refreshArtistsInBackground()
                                    Toast.makeText(context, "Added ${song.title}", Toast.LENGTH_SHORT).show()
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text("${formatFileSize(song.size)} • ${song.artist}", color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                            Text("+ Add", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 CREATE ARTIST DIALOG (AnimatedSheetContainer + O(1) Selection)
// =========================================================================

@UnstableApi
@Composable
fun CreateArtistDialog(
    manager: MusicManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val accentColor = manager.accentColor
    val accentBorderBrush = remember(accentColor) { Brush.linearGradient(listOf(accentColor, accentColor)) }

    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    var artistName by remember { mutableStateOf("") }
    var searchSongQuery by remember { mutableStateOf("") }
    val selectedSongMap = remember { mutableStateMapOf<Long, Song>() }

    val filteredSongs: ImmutableList<Song> by produceState<ImmutableList<Song>>(
        initialValue = persistentListOf(),
        searchSongQuery,
        manager.libraryVersion
    ) {
        val q = searchSongQuery.trim()
        val snapshot = manager.allSongs.toList()
        if (q.isNotEmpty()) delay(60L)
        value = withContext(Dispatchers.Default) {
            if (q.isEmpty()) snapshot.toImmutableList()
            else snapshot.filter {
                it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
            }.toImmutableList()
        }
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .imePadding()
                .navigationBarsPadding()
                .clip(ArtistSheetShape28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, ArtistSheetShape28)
                .padding(22.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Text("Create New Artist", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = artistName,
                    onValueChange = { artistName = it },
                    label = { Text("Artist Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accentColor,
                        focusedLabelColor = accentColor,
                        unfocusedLabelColor = Color(0xFF64748B)
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text("Add Songs (${selectedSongMap.size} selected):", color = Color(0xFF64748B), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = searchSongQuery,
                    onValueChange = { searchSongQuery = it },
                    placeholder = { Text("Search songs to add...", color = Color(0xFF64748B)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accentColor
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        items = filteredSongs,
                        key = { it.id },
                        contentType = { "dialog_song_row" }
                    ) { song ->
                        val isPicked = song.id in selectedSongMap
                        val rowBg = if (isPicked) accentColor.copy(alpha = 0.15f) else cardBg
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ArtistRowShape12)
                                .background(rowBg)
                                .border(
                                    width = 1.2.dp,
                                    brush = if (isPicked) accentBorderBrush else glassBorderBrush,
                                    shape = ArtistRowShape12
                                )
                                .clickable {
                                    if (isPicked) selectedSongMap.remove(song.id)
                                    else selectedSongMap[song.id] = song
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text("${formatFileSize(song.size)} • ${song.artist}", color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                            Text(if (isPicked) "✓ Added" else "+ Add", color = if (isPicked) accentColor else Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        val name = artistName.trim()
                        if (name.isNotBlank()) {
                            ArtistDataManager.createNewArtist(name, selectedSongMap.values.toList())
                            manager.refreshArtistsInBackground()
                            Toast.makeText(context, "Artist created!", Toast.LENGTH_SHORT).show()
                            dismissSheet()
                        } else {
                            Toast.makeText(context, "Please enter an artist name", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    shape = ArtistRowShape12,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text("Save Artist", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =========================================================================
// 📌 ARTIST FAVORITES INTEGRATION
// =========================================================================

@UnstableApi
fun addArtistToFavouritePlaylists(context: Context, manager: MusicManager, artist: ArtistItem) {
    val existingIndex = manager.customPlaylists.indexOfFirst { it.name.equals(artist.name, ignoreCase = true) }
    if (existingIndex != -1) {
        val existing = manager.customPlaylists[existingIndex]
        val mutableIds = existing.songIds.toMutableList()
        val existingSet = existing.songIds.toHashSet()
        artist.songs.forEach { s ->
            if (existingSet.add(s.id)) mutableIds.add(s.id)
        }
        manager.customPlaylists[existingIndex] = existing.copy(songIds = mutableIds.toImmutableList())
        manager.savePlaylists()
        Toast.makeText(context, "'${artist.name}' playlist updated!", Toast.LENGTH_SHORT).show()
    } else {
        val newPl = Playlist(
            id = "artist_${System.currentTimeMillis()}",
            name = artist.name,
            songIds = artist.songs.map { it.id }.toImmutableList(),
            icon = "🎙️",
            iconColorHex = manager.accentColor.toArgb().toLong()
        )
        manager.customPlaylists.add(newPl)
        manager.savePlaylists()
        Toast.makeText(context, "Added '${artist.name}' to Favourite Playlists!", Toast.LENGTH_SHORT).show()
    }
}
