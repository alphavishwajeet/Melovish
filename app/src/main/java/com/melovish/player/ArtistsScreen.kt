package com.melovish.player

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

// =========================================================================
// 📌 THREAD-SAFE ARTIST CUSTOMIZATION, RULES & PERSISTENCE ENGINE
// =========================================================================

object ArtistDataManager {
    private const val PREFS_NAME = "melovish_artists_prefs_v12"
    private var prefs: SharedPreferences? = null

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

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
        loadData()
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
    }

    fun saveData() {
        val p = prefs ?: return
        try {
            val aliasObj = JSONObject()
            artistAliases.forEach { (k, v) -> aliasObj.put(k, v) }

            val customArr = JSONArray()
            manuallyCreatedArtists.forEach { customArr.put(it) }

            val remObj = JSONObject()
            removedSongMap.forEach { (k, v) ->
                val arr = JSONArray()
                v.forEach { arr.put(it) }
                remObj.put(k, arr)
            }

            val movObj = JSONObject()
            movedSongMap.forEach { (k, v) ->
                val arr = JSONArray()
                v.forEach { arr.put(it) }
                movObj.put(k, arr)
            }

            val imgObj = JSONObject()
            customArtistImages.forEach { (k, v) -> imgObj.put(k, v) }

            val delimArr = JSONArray()
            splitDelimiters.forEach { delimArr.put(it) }

            val protArr = JSONArray()
            protectedArtists.forEach { protArr.put(it) }

            p.edit()
                .putStringSet("hidden_artists", hiddenArtists.toSet())
                .putStringSet("pinned_artists", pinnedArtists.toSet())
                .putString("artist_aliases", aliasObj.toString())
                .putString("custom_artists", customArr.toString())
                .putString("removed_songs_map", remObj.toString())
                .putString("moved_songs_map", movObj.toString())
                .putString("custom_artist_images", imgObj.toString())
                .putInt("rule_min_songs_for_artist", minSongsForArtist)
                .putBoolean("rule_group_into_others", groupSmallArtistsIntoOthers)
                .putString("rule_split_delimiters", delimArr.toString())
                .putString("rule_protected_artists", protArr.toString())
                .apply()

            refreshTrigger++
        } catch (e: Exception) {
            if (e is CancellationException) throw e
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

    fun setArtistCustomImage(context: Context, artistName: String, uri: Uri) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return
            val sanitized = artistName.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val targetFile = File(context.filesDir, "artist_$sanitized.jpg")
            val output = FileOutputStream(targetFile)
            input.copyTo(output)
            input.close()
            output.close()
            customArtistImages[artistName] = targetFile.absolutePath
            saveData()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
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
// 📌 REGEX-OPTIMIZED CANONICAL ARTIST PARSING ENGINE (With Phase 4 Rules)
// =========================================================================

object ArtistParsingEngine {
    private val promoWebsitesRegex = Regex(
        """(?i)\s*[\(\[\-–]\s*(?:pagalworld|ghantalele|djmaza|songsmp3|mp3mad|mirchifun|hungama|wynk|jiosaavn|gaana|pendujatt|mr-jatt|naasongs)[\w.\-]*\s*[\)\]]?"""
    )
    private val domainExtensionsRegex = Regex("""(?i)\b\w+\.(?:com|co|tv|pw|click|info|cool|in|org|net|xyz|me|club|top)\b""")
    private val htmlEntitiesRegex = Regex("""(?i)&?#\d+;?""")
    private val invalidCharPunctuation = Regex("""^[.,#\-_:;/\s\d]+$""")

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
        clean = clean.replace(Regex("""[\(\[\{\}\]\)]"""), "")
        clean = clean.trim()
        clean = clean.replace(Regex("""^[0-9.\-#\s]+"""), "").trim()
        return clean
    }

    fun parseAndGroupArtists(allSongs: List<Song>): List<ArtistItem> {
        val intermediateMap = LinkedHashMap<String, ArrayList<Song>>()
        val delimitersSnapshot = ArtistDataManager.splitDelimiters.toList()
        val protectedSnapshot = ArtistDataManager.protectedArtists.toList()
        val minThreshold = ArtistDataManager.minSongsForArtist.coerceIn(1, 20)
        val groupOthers = ArtistDataManager.groupSmallArtistsIntoOthers
        val dynamicSplitRegex = buildDynamicSplitRegex(delimitersSnapshot)

        for (song in allSongs) {
            val rawArtist = song.artist.trim()
            if (rawArtist.isEmpty() || rawArtist.contains("unknown", ignoreCase = true)) {
                intermediateMap.getOrPut("Unknown Artist") { ArrayList() }.add(song)
            } else {
                var remainingText = rawArtist
                var matched = false

                // 1. Protect whitelisted duo/band names BEFORE splitting
                for (prot in protectedSnapshot) {
                    if (prot.isNotBlank() && remainingText.contains(prot, ignoreCase = true)) {
                        intermediateMap.getOrPut(prot) { ArrayList() }.add(song)
                        remainingText = remainingText.replace(prot, " ", ignoreCase = true)
                        matched = true
                    }
                }

                // 2. Split remaining text using dynamic delimiters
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
            val words = name.lowercase(Locale.getDefault()).split(Regex("""\s+""")).filter { it.isNotBlank() }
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
        val aliasSnapshot = HashMap(ArtistDataManager.artistAliases)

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

        ArtistDataManager.manuallyCreatedArtists.forEach { customName ->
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

        val hiddenSet = ArtistDataManager.hiddenArtists.toHashSet()
        val pinnedSet = ArtistDataManager.pinnedArtists.toHashSet()
        val finalResult = ArrayList<ArtistItem>(userMergedMap.size)
        val songLookup = allSongs.associateBy { it.id }

        val othersBucketSongs = ArrayList<Song>()
        val othersBucketIds = HashSet<Long>()

        userMergedMap.forEach { (name, songs) ->
            if (!hiddenSet.contains(name)) {
                val distinctSongs = ArrayList(songs)

                ArtistDataManager.removedSongMap[name]?.let { removedIds ->
                    if (removedIds.isNotEmpty()) {
                        val remSet = removedIds.toHashSet()
                        distinctSongs.removeAll { remSet.contains(it.id) }
                    }
                }

                ArtistDataManager.movedSongMap[name]?.let { movedIds ->
                    if (movedIds.isNotEmpty()) {
                        val currentIds = distinctSongs.map { it.id }.toHashSet()
                        movedIds.forEach { mId ->
                            if (!currentIds.contains(mId)) {
                                songLookup[mId]?.let { distinctSongs.add(it) }
                            }
                        }
                    }
                }

                val isCustomCreated = ArtistDataManager.manuallyCreatedArtists.any { it.equals(name, ignoreCase = true) }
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

// =========================================================================
// 📌 PHASE 4: ARTIST RULES MANAGEMENT SCREEN (From Settings -> Content Manager)
// =========================================================================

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
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Reset", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Preview Banner
            item(key = "artist_rules_live_preview") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.2.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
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

            // 1. Minimum Tracks Threshold & "Others" Bucket
            item(key = "artist_rules_min_tracks") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Text("Minimum Tracks per Artist", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Prevent one-off collaborations from cluttering your Artists tab.", color = Color(0xFF64748B), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 5, 10).forEach { count ->
                            val isSel = ArtistDataManager.minSongsForArtist == count
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) accent else cardBg)
                                    .border(
                                        1.2.dp,
                                        if (isSel) Brush.linearGradient(listOf(accent, accent)) else glassBorderBrush,
                                        RoundedCornerShape(10.dp)
                                    )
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

                    if (ArtistDataManager.minSongsForArtist > 1) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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

            // 2. Editable Split Delimiters
            item(key = "artist_rules_delimiters") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Text("Artist Split Delimiters", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Symbols or words used to separate featured artists.", color = Color(0xFF64748B), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ArtistDataManager.splitDelimiters.toList(), key = { "del_$it" }) { delim ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.14f))
                                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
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
                                    modifier = Modifier.clickable {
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
                            shape = RoundedCornerShape(12.dp),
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("+ Add", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Protected Artist Whitelist (Never Split)
            item(key = "artist_rules_whitelist") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Text("Protected Artist Whitelist", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Duo or band names that should never be split at '&' or '-'.", color = Color(0xFF64748B), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ArtistDataManager.protectedArtists.toList(), key = { "prot_$it" }) { prot ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cardBg)
                                    .border(1.dp, glassBorderBrush, RoundedCornerShape(10.dp))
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
                                    modifier = Modifier.clickable {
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
                            shape = RoundedCornerShape(12.dp),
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(52.dp)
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
// 📌 ROOT ARTIST ACTION MODAL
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

    BackHandler(enabled = artistToMergeSource != null) {
        artistToMergeSource = null
    }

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
        if (uri != null && artistForCustomImage != null) {
            ArtistDataManager.setArtistCustomImage(context, artistForCustomImage!!.name, uri)
            manager.refreshArtistsInBackground()
            Toast.makeText(context, "Artist image updated!", Toast.LENGTH_SHORT).show()
        }
        artistForCustomImage = null
        onDismiss()
    }

    if (artistToMergeSource != null) {
        val src = artistToMergeSource!!
        var mergeSearchQuery by remember { mutableStateOf("") }
        val artistsList = manager.parsedArtistsList
        val targetCandidates = artistsList.filter { it.name != src.name && it.name.contains(mergeSearchQuery, ignoreCase = true) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(999f)
                .background(Color(0x77000000))
                .nestedScroll(modalScrollInterceptor)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    artistToMergeSource = null
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .imePadding()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(dialogSurface)
                    .border(1.5.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clickable(enabled = false) {}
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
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
                        onClick = { artistToMergeSource = null },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                        border = BorderStroke(1.2.dp, glassBorderBrush),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Back", color = textColor, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(999f)
            .background(Color(0x77000000))
            .nestedScroll(modalScrollInterceptor)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onDismiss()
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .padding(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(artist.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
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
                        .clip(RoundedCornerShape(12.dp))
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
                        .clip(RoundedCornerShape(12.dp))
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
                        .clip(RoundedCornerShape(12.dp))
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
                        .clip(RoundedCornerShape(12.dp))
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
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =========================================================================
// 📌 1:1 DYNAMIC SQUARE ARTIST CARD
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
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
    val firstSong = artist.songs.firstOrNull()
    var albumArtBitmap by remember(firstSong?.id, customImgPath) {
        mutableStateOf(if (customImgPath == null && firstSong != null) manager.getCachedAlbumArt(firstSong.id) else null)
    }

    LaunchedEffect(firstSong?.id, customImgPath) {
        if (customImgPath == null && firstSong != null && albumArtBitmap == null) {
            albumArtBitmap = manager.loadAlbumArtAsync(firstSong)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(cardBg)
            .border(
                width = if (artist.isPinned) 1.6.dp else 1.2.dp,
                brush = if (artist.isPinned) Brush.linearGradient(listOf(accentColor, accentColor)) else glassBorderBrush,
                shape = RoundedCornerShape(18.dp)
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
            if (!customImgPath.isNullOrBlank() && File(customImgPath).exists()) {
                AsyncImage(
                    model = File(customImgPath),
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (albumArtBitmap != null) {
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
                        bitmap = albumArtBitmap!!.asImageBitmap(),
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
// 📌 ARTISTS SCREEN (Symmetrical Cards + Option 1 Floating Fast Scroller)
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
    val coroutineScope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var isSearchFieldVisible by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val artistsList = manager.parsedArtistsList

    val sortedArtists: ImmutableList<ArtistItem> = remember(artistsList.size, artistsList.toList(), query, manager.artistsSortOrder, ArtistDataManager.refreshTrigger) {
        val filtered = if (query.isBlank()) artistsList
        else artistsList.filter { it.name.contains(query, ignoreCase = true) }

        fun specialRank(name: String): Int = when {
            name.equals("Others", ignoreCase = true) -> 1
            name.equals("Unknown Artist", ignoreCase = true) -> 2
            else -> 0
        }

        val comparator = when (manager.artistsSortOrder) {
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
        }

        val pinned = filtered.filter { it.isPinned }.sortedWith(comparator)
        val unpinned = filtered.filter { !it.isPinned }.sortedWith(comparator)
        (pinned + unpinned).toImmutableList()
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "Artists", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
                    Text("${sortedArtists.size} artists found", fontSize = 12.sp, color = Color(0xFF64748B))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isSearchFieldVisible || query.isNotEmpty()) accentColor.copy(alpha = 0.22f) else cardBg)
                            .border(
                                1.2.dp,
                                if (isSearchFieldVisible || query.isNotEmpty()) accentColor else Color.White.copy(alpha = 0.25f),
                                CircleShape
                            )
                            .clickable {
                                isSearchFieldVisible = !isSearchFieldVisible
                                if (!isSearchFieldVisible) query = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔍", fontSize = 16.sp)
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = { manager.cycleNextArtistsViewMode() },
                                onLongClick = onOpenGridSizeDialog
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = manager.artistsViewMode, tint = accentColor, modifier = Modifier.size(18.dp))
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape)
                                .clickable { showSortMenu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accentColor, modifier = Modifier.size(19.dp))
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
                                Pair("Fewest Tracks", ArtistSortOrder.FEWEST_TRACKS)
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

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = onOpenCreateArtist,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("+ New", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchFieldVisible,
                enter = expandVertically(animationSpec = spring(stiffness = 550f)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = spring(stiffness = 550f)) + fadeOut(tween(140))
            ) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search artists...", color = Color(0xFF64748B)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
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

            Spacer(modifier = Modifier.height(10.dp))

            if (sortedArtists.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No artists found.", color = Color(0xFF64748B))
                }
            } else {
                when (manager.artistsViewMode) {
                    GridViewMode.LIST -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = sortedArtists,
                                key = { it.name },
                                contentType = { "artist_list_row" }
                            ) { artist ->
                                val customImg = ArtistDataManager.customArtistImages[artist.name]
                                val firstSong = artist.songs.firstOrNull()
                                var albumArtBitmap by remember(firstSong?.id, customImg) {
                                    mutableStateOf(if (customImg == null && firstSong != null) manager.getCachedAlbumArt(firstSong.id) else null)
                                }

                                LaunchedEffect(firstSong?.id, customImg) {
                                    if (customImg == null && firstSong != null && albumArtBitmap == null) {
                                        albumArtBitmap = manager.loadAlbumArtAsync(firstSong)
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(cardBg)
                                        .border(
                                            width = if (artist.isPinned) 1.6.dp else 1.2.dp,
                                            brush = if (artist.isPinned) Brush.linearGradient(listOf(accentColor, accentColor)) else glassBorderBrush,
                                            shape = RoundedCornerShape(18.dp)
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
                                        if (!customImg.isNullOrBlank() && File(customImg).exists()) {
                                            AsyncImage(
                                                model = File(customImg),
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else if (albumArtBitmap != null && artist.name != "Others") {
                                            Image(
                                                bitmap = albumArtBitmap!!.asImageBitmap(),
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
                                        Text("${artist.songs.size} ${if (artist.songs.size == 1) "track" else "tracks"}", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Text("⋮", fontSize = 20.sp, color = textColor, modifier = Modifier.clickable { onArtistLongClick(artist) }.padding(4.dp))
                                }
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
                            contentPadding = PaddingValues(bottom = 120.dp),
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
                            contentPadding = PaddingValues(bottom = 120.dp),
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
                            contentPadding = PaddingValues(bottom = 120.dp),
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

        if (sortedArtists.isNotEmpty()) {
            if (manager.artistsViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = sortedArtists.size,
                    manager = manager,
                    topPadding = if (isSearchFieldVisible) 128.dp else 64.dp,
                    labelForIndex = { idx ->
                        artistFastScrollLabel(sortedArtists[idx], manager.artistsSortOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = sortedArtists.size,
                    manager = manager,
                    topPadding = if (isSearchFieldVisible) 128.dp else 64.dp,
                    labelForIndex = { idx ->
                        artistFastScrollLabel(sortedArtists[idx], manager.artistsSortOrder)
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 ARTIST DETAIL SCREEN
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
    val isSelectionMode = selectedSongIds.isNotEmpty()

    var showSortMenu by remember { mutableStateOf(false) }

    val currentSongs = remember(artistItem.name, manager.parsedArtistsList, ArtistDataManager.refreshTrigger) {
        val updatedGroup = manager.parsedArtistsList
        updatedGroup.find { it.name.equals(artistItem.name, ignoreCase = true) }?.songs ?: artistItem.songs
    }

    val sortedSongs: ImmutableList<Song> = remember(currentSongs, manager.artistInnerSortOrder) {
        when (manager.artistInnerSortOrder) {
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
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(artistItem.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${sortedSongs.size} tracks", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .clickable { onOpenAddSongsDialog() },
                        contentAlignment = Alignment.Center
                    ) {
                        AddTrackActionVector(tint = accent, modifier = Modifier.size(18.dp))
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = { manager.cycleNextArtistInnerViewMode() },
                                onLongClick = onOpenGridSizeDialog
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = manager.artistInnerViewMode, tint = accent, modifier = Modifier.size(16.dp))
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape)
                                .clickable { showSortMenu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accent, modifier = Modifier.size(18.dp))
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

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .clickable {
                                if (sortedSongs.isNotEmpty()) {
                                    manager.playShuffled(sortedSongs, artistItem.name)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ShuffleActionVector(tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (sortedSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No tracks available for this artist.", color = Color(0xFF64748B))
                }
            } else {
                when (manager.artistInnerViewMode) {
                    GridViewMode.LIST -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = sortedSongs,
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
                                        else onSongClick(song, sortedSongs)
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
                                items = sortedSongs,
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
                                        else onSongClick(song, sortedSongs)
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
                                items = sortedSongs,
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
                                        else onSongClick(song, sortedSongs)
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
                                items = sortedSongs,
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
                                        else onSongClick(song, sortedSongs)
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
                                items = sortedSongs,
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
                                        else onSongClick(song, sortedSongs)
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

        if (sortedSongs.isNotEmpty()) {
            if (manager.artistInnerViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = sortedSongs.size,
                    manager = manager,
                    topPadding = 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(sortedSongs[idx], manager.artistInnerSortOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = sortedSongs.size,
                    manager = manager,
                    topPadding = 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(sortedSongs[idx], manager.artistInnerSortOrder)
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 ARTIST ADD SONGS DIALOG (Hardware-Accelerated Fluid Keyboard Padding)
// =========================================================================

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

    val currentArtist = remember(artistName, manager.parsedArtistsList, ArtistDataManager.refreshTrigger) {
        val updatedGroup = manager.parsedArtistsList
        updatedGroup.find { it.name.equals(artistName, ignoreCase = true) }
    }
    val currentSongIdSet = remember(currentArtist) {
        currentArtist?.songs?.map { it.id }?.toHashSet() ?: hashSetOf()
    }

    var addSongSearch by remember { mutableStateOf("") }
    val candidates = remember(addSongSearch, currentSongIdSet, manager.allSongs.size) {
        val q = addSongSearch.trim()
        manager.allSongs.filter {
            !currentSongIdSet.contains(it.id) &&
            (q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true))
        }
    }

    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(999f)
            .background(Color(0x77000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onDismiss()
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .imePadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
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
                        onClick = onDismiss,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                .clickable {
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
// 📌 CREATE ARTIST DIALOG (Zero-Lag Hardware-Accelerated 120Hz Animation)
// =========================================================================

@Composable
fun CreateArtistDialog(
    manager: MusicManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val accentColor = manager.accentColor

    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    var artistName by remember { mutableStateOf("") }
    var searchSongQuery by remember { mutableStateOf("") }
    val selectedSongs = remember { mutableStateListOf<Song>() }

    val filteredSongs = remember(searchSongQuery, manager.allSongs.size) {
        val q = searchSongQuery.trim()
        if (q.isEmpty()) {
            manager.allSongs
        } else {
            manager.allSongs.filter {
                it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(999f)
            .background(Color(0x77000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onDismiss()
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .imePadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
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
                Text("Add Songs (${selectedSongs.size} selected):", color = Color(0xFF64748B), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                        val isPicked = selectedSongs.any { it.id == song.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isPicked) accentColor.copy(alpha = 0.15f) else cardBg)
                                .border(
                                    width = 1.2.dp,
                                    brush = if (isPicked) Brush.linearGradient(listOf(accentColor, accentColor)) else glassBorderBrush,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    if (isPicked) selectedSongs.removeAll { it.id == song.id }
                                    else selectedSongs.add(song)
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
                            ArtistDataManager.createNewArtist(name, selectedSongs)
                            manager.refreshArtistsInBackground()
                            Toast.makeText(context, "Artist created!", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        } else {
                            Toast.makeText(context, "Please enter an artist name", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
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

fun addArtistToFavouritePlaylists(context: Context, manager: MusicManager, artist: ArtistItem) {
    val existingIndex = manager.customPlaylists.indexOfFirst { it.name.equals(artist.name, ignoreCase = true) }
    if (existingIndex != -1) {
        val existing = manager.customPlaylists[existingIndex]
        val mutableIds = existing.songIds.toMutableList()
        artist.songs.forEach { s ->
            if (!mutableIds.contains(s.id)) mutableIds.add(s.id)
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
