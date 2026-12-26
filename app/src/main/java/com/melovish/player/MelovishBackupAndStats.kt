package com.melovish.player

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// =========================================================================
// 📌 LISTENING TIME & DAILY STREAK TRACKER (PLAYBACK-DRIVEN, ZERO IDLE DRAIN)
// =========================================================================

@UnstableApi
object ListeningStatsManager {
    private const val PREFS_NAME = "melovish_listening_stats_v1"
    private const val KEY_ALL_TIME_SEC = "all_time_sec"
    private const val KEY_STREAK_DAYS = "current_streak_days"
    private const val KEY_BEST_STREAK_DAYS = "best_streak_days"
    private const val KEY_LAST_ACTIVE_DAY = "last_active_day"
    private const val KEY_DAILY_BUCKETS = "daily_buckets_json"

    private val dayFormatter = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    private var tickerJob: Job? = null
    private val dailyBuckets = LinkedHashMap<String, Long>()
    private var lastActiveDayKey: String = ""
    private var pendingDirtySeconds: Int = 0

    // Synchronized backing values (never read Compose snapshots from IO threads)
    private var backingAllTimeSec: Long = 0L
    private var backingCurrentStreak: Int = 0
    private var backingBestStreak: Int = 0

    // Cached calendar day boundaries (refreshed only on midnight rollover)
    private var nextMidnightMillis: Long = 0L
    private var cachedTodayKey: String = ""
    private var cachedYesterdayKey: String = ""
    private var cachedLast7Keys: Set<String> = emptySet()

    var todayListeningSec by mutableLongStateOf(0L)
        private set
    var weekListeningSec by mutableLongStateOf(0L)
        private set
    var allTimeListeningSec by mutableLongStateOf(0L)
        private set
    var currentStreakDays by mutableIntStateOf(0)
        private set
    var bestStreakDays by mutableIntStateOf(0)
        private set

    fun ensureStarted(context: Context) {
        val appCtx = context.applicationContext
        if (appContext == null) {
            appContext = appCtx
        }
        MelovishExtendedStatsEngine.init(appCtx)

        synchronized(this) {
            if (prefs == null) {
                val p = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs = p
                loadFromPrefs(p)
            }
        }
        if (MusicManager.activeInstance?.isPlaying == true) {
            startTickerIfNeeded()
        }
    }

    fun onPlaybackStateChanged(isPlaying: Boolean) {
        if (isPlaying) {
            startTickerIfNeeded()
        } else {
            stopTickerAndFlush()
        }
    }

    @Synchronized
    fun flushNow() {
        flushPendingIfDirty()
    }

    @Synchronized
    private fun startTickerIfNeeded() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                val active = MusicManager.activeInstance
                if (active != null && active.isPlaying) {
                    recordListeningSecond()
                    appContext?.let { MelovishExtendedStatsEngine.recordSecondTick(it) }
                } else {
                    flushPendingIfDirty()
                    break
                }
            }
            synchronized(this@ListeningStatsManager) {
                if (tickerJob?.isActive != true) {
                    tickerJob = null
                }
            }
        }
    }

    @Synchronized
    private fun stopTickerAndFlush() {
        tickerJob?.cancel()
        tickerJob = null
        if (pendingDirtySeconds > 0) {
            scope.launch {
                flushPendingIfDirty()
            }
        } else {
            MelovishExtendedStatsEngine.flushNow()
        }
    }

    @Synchronized
    private fun flushPendingIfDirty() {
        if (pendingDirtySeconds > 0) {
            persistNow()
        }
        MelovishExtendedStatsEngine.flushNow()
    }

    @Synchronized
    private fun ensureDayCacheFresh() {
        val nowMs = System.currentTimeMillis()
        if (nowMs < nextMidnightMillis && cachedTodayKey.isNotEmpty()) return

        val fmt = dayFormatter.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        cachedTodayKey = fmt.format(cal.time)

        val keys = HashSet<String>(7)
        keys.add(cachedTodayKey)
        cal.add(Calendar.DAY_OF_YEAR, -1)
        cachedYesterdayKey = fmt.format(cal.time)
        keys.add(cachedYesterdayKey)
        for (i in 2 until 7) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
            keys.add(fmt.format(cal.time))
        }
        cachedLast7Keys = keys

        val nextMid = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, 1)
        }
        nextMidnightMillis = nextMid.timeInMillis
    }

    private fun publishUiStats(
        todaySec: Long,
        weekSec: Long,
        allTimeSec: Long,
        curStreak: Int,
        bestStreak: Int
    ) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            todayListeningSec = todaySec
            weekListeningSec = weekSec
            allTimeListeningSec = allTimeSec
            currentStreakDays = curStreak
            bestStreakDays = bestStreak
        } else {
            mainHandler.post {
                todayListeningSec = todaySec
                weekListeningSec = weekSec
                allTimeListeningSec = allTimeSec
                currentStreakDays = curStreak
                bestStreakDays = bestStreak
            }
        }
    }

    @Synchronized
    private fun loadFromPrefs(p: SharedPreferences) {
        ensureDayCacheFresh()
        backingAllTimeSec = p.getLong(KEY_ALL_TIME_SEC, 0L).coerceAtLeast(0L)
        backingCurrentStreak = p.getInt(KEY_STREAK_DAYS, 0).coerceAtLeast(0)
        backingBestStreak = p.getInt(KEY_BEST_STREAK_DAYS, 0).coerceAtLeast(0)
        lastActiveDayKey = p.getString(KEY_LAST_ACTIVE_DAY, "") ?: ""

        dailyBuckets.clear()
        val rawBuckets = p.getString(KEY_DAILY_BUCKETS, null)
        if (!rawBuckets.isNullOrBlank()) {
            try {
                val obj = JSONObject(rawBuckets)
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    dailyBuckets[k] = obj.optLong(k, 0L).coerceAtLeast(0L)
                }
            } catch (_: Exception) {}
        }

        // Reset current streak to 0 if user missed yesterday and hasn't listened today
        if (lastActiveDayKey.isNotBlank() &&
            lastActiveDayKey != cachedTodayKey &&
            lastActiveDayKey != cachedYesterdayKey
        ) {
            backingCurrentStreak = 0
        }

        recomputeDerivedStats()
    }

    @Synchronized
    private fun recordListeningSecond() {
        ensureDayCacheFresh()
        val today = cachedTodayKey
        val yesterday = cachedYesterdayKey

        if (lastActiveDayKey != today) {
            backingCurrentStreak = when (lastActiveDayKey) {
                yesterday -> backingCurrentStreak + 1
                "" -> 1
                else -> 1
            }
            if (backingCurrentStreak > backingBestStreak) {
                backingBestStreak = backingCurrentStreak
            }
            lastActiveDayKey = today
        }

        dailyBuckets[today] = (dailyBuckets[today] ?: 0L) + 1L
        backingAllTimeSec += 1L
        pendingDirtySeconds++

        // Prune buckets older than 14 days
        if (dailyBuckets.size > 20) {
            val sortedKeys = dailyBuckets.keys.sorted()
            val toRemove = sortedKeys.take((dailyBuckets.size - 14).coerceAtLeast(0))
            toRemove.forEach { dailyBuckets.remove(it) }
        }

        recomputeDerivedStats()

        if (pendingDirtySeconds >= 15) {
            persistNow()
        }
    }

    @Synchronized
    private fun recomputeDerivedStats() {
        ensureDayCacheFresh()
        val tSec = dailyBuckets[cachedTodayKey] ?: 0L
        var wSec = 0L
        for (k in cachedLast7Keys) {
            wSec += dailyBuckets[k] ?: 0L
        }
        publishUiStats(
            todaySec = tSec,
            weekSec = wSec,
            allTimeSec = backingAllTimeSec,
            curStreak = backingCurrentStreak,
            bestStreak = backingBestStreak
        )
    }

    @Synchronized
    private fun persistNow() {
        pendingDirtySeconds = 0
        val p = prefs ?: return
        val bucketsObj = JSONObject()
        dailyBuckets.forEach { (k, v) -> bucketsObj.put(k, v) }
        p.edit()
            .putLong(KEY_ALL_TIME_SEC, backingAllTimeSec)
            .putInt(KEY_STREAK_DAYS, backingCurrentStreak)
            .putInt(KEY_BEST_STREAK_DAYS, backingBestStreak)
            .putString(KEY_LAST_ACTIVE_DAY, lastActiveDayKey)
            .putString(KEY_DAILY_BUCKETS, bucketsObj.toString())
            .commit()
    }

    @Synchronized
    fun exportToJson(): JSONObject {
        val bucketsObj = JSONObject()
        dailyBuckets.forEach { (k, v) -> bucketsObj.put(k, v) }
        return JSONObject().apply {
            put(KEY_ALL_TIME_SEC, backingAllTimeSec)
            put(KEY_STREAK_DAYS, backingCurrentStreak)
            put(KEY_BEST_STREAK_DAYS, backingBestStreak)
            put(KEY_LAST_ACTIVE_DAY, lastActiveDayKey)
            put(KEY_DAILY_BUCKETS, bucketsObj)
        }
    }

    @Synchronized
    fun importFromJson(obj: JSONObject) {
        backingAllTimeSec = obj.optLong(KEY_ALL_TIME_SEC, backingAllTimeSec).coerceAtLeast(0L)
        backingCurrentStreak = obj.optInt(KEY_STREAK_DAYS, backingCurrentStreak).coerceAtLeast(0)
        backingBestStreak = obj.optInt(KEY_BEST_STREAK_DAYS, backingBestStreak).coerceAtLeast(backingCurrentStreak)
        lastActiveDayKey = obj.optString(KEY_LAST_ACTIVE_DAY, lastActiveDayKey)

        val bucketsObj = obj.optJSONObject(KEY_DAILY_BUCKETS)
        if (bucketsObj != null) {
            dailyBuckets.clear()
            val keys = bucketsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                dailyBuckets[k] = bucketsObj.optLong(k, 0L).coerceAtLeast(0L)
            }
        }
        recomputeDerivedStats()
        persistNow()
    }

    fun formatDuration(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val mins = (safe % 3600L) / 60L
        return when {
            hours > 0L -> "${hours}h${mins}m"
            mins > 0L -> "${mins}m"
            safe > 0L -> "${safe}s"
            else -> "0m"
        }
    }
}

// =========================================================================
// 📌 FULL LOCAL JSON BACKUP & RESTORE ENGINE (SCHEMA v3 — INSTANT LIVE CLONE)
// =========================================================================

@Immutable
data class BackupSummary(
    val playlistsCount: Int,
    val prefsFilesCount: Int,
    val playCountEntries: Int,
    val includesAudioEffects: Boolean,
    val includesListeningStats: Boolean
)

@UnstableApi
object MelovishBackupManager {

    private const val BACKUP_APP_ID = "Melovish"
    private const val SCHEMA_VERSION = 3
    private const val ARTISTS_PREFS_NAME = "melovish_artists_prefs_v12"

    // Safe memory limits for embedded Base64 assets inside JSON
    private const val MAX_PROFILE_IMAGE_BYTES = 4 * 1024 * 1024
    private const val MAX_SINGLE_ARTIST_IMAGE_BYTES = 2 * 1024 * 1024
    private const val MAX_TOTAL_ARTIST_IMAGES_BYTES = 18 * 1024 * 1024
    private const val MAX_SINGLE_LRC_BYTES = 256 * 1024
    private const val MAX_TOTAL_LRC_BYTES = 6 * 1024 * 1024
    private const val MAX_LRC_FILES = 600

    private val SINGLE_SONG_ID_KEYS = setOf(
        "songId", "currentSongId", "activeSongId", "trackId", "lastSongId"
    )
    private val SONG_ID_ARRAY_KEYS = setOf(
        "songIds", "trackIds", "queueSongIds", "queueIds", "recentSongIds"
    )
    private val REMAPPABLE_SONG_PREFIXES = listOf(
        "last_pos_",
        "custom_lyrics_",
        "custom_title_",
        "custom_artist_",
        "custom_album_",
        "custom_date_"
    )

    fun defaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "Melovish_Backup_$stamp.json"
    }

    private fun extractFileName(path: String): String {
        if (path.isBlank()) return ""
        val idx = path.lastIndexOf(File.separatorChar)
        return if (idx >= 0 && idx < path.length - 1) path.substring(idx + 1) else path
    }

    private fun sanitizeFileName(raw: String, fallback: String): String {
        val clean = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
        return if (clean.isBlank() || clean == "." || clean == "..") fallback else clean
    }

    private fun songSignatureToJson(song: Song): JSONObject {
        return JSONObject().apply {
            put("id", song.id)
            put("title", song.title)
            put("artist", song.artist)
            put("album", song.album)
            put("folderName", song.folderName)
            put("fileName", extractFileName(song.path))
            put("duration", song.duration)
            put("size", song.size)
        }
    }

    private fun isSystemPrefsFile(name: String): Boolean {
        return name.startsWith("WebView", ignoreCase = true) ||
            name.startsWith("com.google.", ignoreCase = true) ||
            name.startsWith("androidx.", ignoreCase = true) ||
            name.startsWith("aw_", ignoreCase = true)
    }

    private fun discoverSharedPrefsNames(context: Context): List<String> {
        val dir = File(context.applicationInfo.dataDir, "shared_prefs")
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".xml") }
            ?.map { it.name.removeSuffix(".xml") }
            ?.filterNot { isSystemPrefsFile(it) }
            ?.sorted()
            ?: emptyList()
    }

    private fun isPerSongIdPrefKey(key: String, prefix: String): Boolean {
        if (!key.startsWith(prefix)) return false
        return key.substring(prefix.length).toLongOrNull() != null
    }

    private fun remapCommaSeparatedSongIds(
        rawCsv: String,
        oldIdToNewId: Map<Long, Long>,
        hasIdCatalog: Boolean
    ): String {
        if (rawCsv.isBlank()) return ""
        val out = ArrayList<String>()
        for (token in rawCsv.split(",")) {
            val trimmed = token.trim()
            val id = trimmed.toLongOrNull() ?: continue
            val mapped = oldIdToNewId[id]
            if (mapped != null) {
                out.add(mapped.toString())
            } else if (!hasIdCatalog) {
                out.add(id.toString())
            }
        }
        return out.joinToString(",")
    }

    private fun exportAllSharedPreferences(context: Context): JSONObject {
        val root = JSONObject()
        val names = discoverSharedPrefsNames(context)
        for (name in names) {
            try {
                val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val entries = sp.all
                if (entries.isEmpty()) continue
                val fileObj = JSONObject()
                for ((k, v) in entries) {
                    if (v == null || k == "cached_songs_catalog") continue
                    val typed = JSONObject()
                    when (v) {
                        is String -> {
                            typed.put("t", "S")
                            typed.put("v", v)
                        }
                        is Boolean -> {
                            typed.put("t", "B")
                            typed.put("v", v)
                        }
                        is Int -> {
                            typed.put("t", "I")
                            typed.put("v", v)
                        }
                        is Long -> {
                            typed.put("t", "L")
                            typed.put("v", v)
                        }
                        is Float -> {
                            typed.put("t", "F")
                            typed.put("v", v.toDouble())
                        }
                        is Set<*> -> {
                            val arr = JSONArray()
                            v.filterIsInstance<String>().forEach { arr.put(it) }
                            typed.put("t", "SS")
                            typed.put("v", arr)
                        }
                        else -> continue
                    }
                    fileObj.put(k, typed)
                }
                if (fileObj.length() > 0) {
                    root.put(name, fileObj)
                }
            } catch (_: Exception) {}
        }
        return root
    }

    private fun remapSongIdSetStrings(
        rawValues: Collection<String>,
        oldIdToNewId: Map<Long, Long>,
        hasIdCatalog: Boolean
    ): LinkedHashSet<String> {
        val out = LinkedHashSet<String>()
        for (item in rawValues) {
            val parsed = item.toLongOrNull()
            if (parsed != null && parsed > 0L) {
                val mapped = oldIdToNewId[parsed]
                if (mapped != null) {
                    out.add(mapped.toString())
                } else if (!hasIdCatalog) {
                    out.add(item)
                }
            } else {
                out.add(item)
            }
        }
        return out
    }

    private fun remapSongIdJsonArrayString(
        rawJson: String,
        oldIdToNewId: Map<Long, Long>,
        hasIdCatalog: Boolean
    ): String {
        return try {
            val trimmed = rawJson.trim()
            if (!trimmed.startsWith("[")) return rawJson
            val arr = JSONArray(trimmed)
            val out = JSONArray()
            val seen = HashSet<Long>()
            for (i in 0 until arr.length()) {
                val rawId = arr.optLong(i, -1L)
                if (rawId > 0L) {
                    val mapped = oldIdToNewId[rawId]
                    if (mapped != null) {
                        if (seen.add(mapped)) out.put(mapped)
                    } else if (!hasIdCatalog) {
                        if (seen.add(rawId)) out.put(rawId)
                    }
                }
            }
            out.toString()
        } catch (_: Exception) {
            rawJson
        }
    }

    private fun importAllSharedPreferences(
        context: Context,
        prefsRoot: JSONObject,
        skipRawPlayCounts: Boolean,
        skipRawFavorites: Boolean,
        skipRawHistory: Boolean,
        skipRawPlaylists: Boolean,
        oldIdToNewId: Map<Long, Long>,
        hasIdCatalog: Boolean
    ): Int {
        var restoredFiles = 0
        val fileNames = prefsRoot.keys()
        while (fileNames.hasNext()) {
            val name = fileNames.next()
            if (isSystemPrefsFile(name)) continue
            val fileObj = prefsRoot.optJSONObject(name) ?: continue
            try {
                val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val editor = sp.edit()
                val keys = fileObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    // Never overwrite the new device's MediaStore catalog cache or broken local cover paths
                    if (key == "cached_songs_catalog" || isPerSongIdPrefKey(key, "custom_cover_")) continue
                    // Prevent cross-device MediaStore ID collisions when portable signature arrays are present
                    if (skipRawPlayCounts && isPerSongIdPrefKey(key, "play_count_")) continue
                    if (skipRawFavorites && isPerSongIdPrefKey(key, "fav_")) continue
                    if (skipRawHistory && isPerSongIdPrefKey(key, "last_played_")) continue
                    if (skipRawPlaylists && key == "custom_playlists") continue

                    val typed = fileObj.optJSONObject(key) ?: continue

                    // Remap per-song-ID preference keys (lyrics, positions, custom tag overrides)
                    var targetKey = key
                    var skipUnmatchedKey = false
                    for (prefix in REMAPPABLE_SONG_PREFIXES) {
                        if (isPerSongIdPrefKey(key, prefix)) {
                            val oldId = key.substring(prefix.length).toLongOrNull()
                            if (oldId != null && oldId > 0L) {
                                val mapped = oldIdToNewId[oldId]
                                if (mapped != null) {
                                    targetKey = "$prefix$mapped"
                                } else if (hasIdCatalog) {
                                    skipUnmatchedKey = true
                                }
                            }
                            break
                        }
                    }
                    if (skipUnmatchedKey) continue

                    val keyLower = key.lowercase(Locale.ENGLISH)
                    val isSongIdCollectionKey =
                        (keyLower.contains("hidden") && (keyLower.contains("audio") || keyLower.contains("song"))) ||
                            (keyLower.contains("blacklist") && (keyLower.contains("song") || keyLower.contains("audio") || keyLower.contains("id")))

                    when (typed.optString("t")) {
                        "S" -> {
                            val rawStr = typed.optString("v", "")
                            val finalStr = when {
                                key == "last_queue_song_ids" || key == "last_original_queue_song_ids" ->
                                    remapCommaSeparatedSongIds(rawStr, oldIdToNewId, hasIdCatalog)
                                isSongIdCollectionKey && (oldIdToNewId.isNotEmpty() || hasIdCatalog) ->
                                    remapSongIdJsonArrayString(rawStr, oldIdToNewId, hasIdCatalog)
                                else -> rawStr
                            }
                            editor.putString(targetKey, finalStr)
                        }
                        "B" -> editor.putBoolean(targetKey, typed.optBoolean("v", false))
                        "I" -> editor.putInt(targetKey, typed.optInt("v", 0))
                        "L" -> {
                            val rawLong = typed.optLong("v", 0L)
                            val finalLong = if (key == "last_active_song_id" && rawLong > 0L) {
                                oldIdToNewId[rawLong] ?: if (hasIdCatalog) -1L else rawLong
                            } else {
                                rawLong
                            }
                            editor.putLong(targetKey, finalLong)
                        }
                        "F" -> editor.putFloat(targetKey, typed.optDouble("v", 0.0).toFloat())
                        "SS" -> {
                            val arr = typed.optJSONArray("v")
                            val rawList = ArrayList<String>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    rawList.add(arr.optString(i, ""))
                                }
                            }
                            val finalSet = if (isSongIdCollectionKey && (oldIdToNewId.isNotEmpty() || hasIdCatalog)) {
                                remapSongIdSetStrings(rawList, oldIdToNewId, hasIdCatalog)
                            } else {
                                LinkedHashSet(rawList)
                            }
                            editor.putStringSet(targetKey, finalSet)
                        }
                    }
                }
                editor.commit()
                restoredFiles++
            } catch (_: Exception) {}
        }
        return restoredFiles
    }

    /**
     * Cross-device portable song matcher (8-tier accuracy, zero MediaStore ID collision risk).
     */
    private class CrossDeviceSongMatcher(songs: List<Song>) {
        private val byId = HashMap<Long, Song>(songs.size)
        private val byFileAndSize = HashMap<String, Song>(songs.size)
        private val byFileAndDurSec = HashMap<String, Song>(songs.size)
        private val byFolderAndFile = HashMap<String, Song>(songs.size)
        private val byUniqueFileName = HashMap<String, Song?>()
        private val byTitleArtistDurSec = HashMap<String, Song>(songs.size)
        private val byTitleArtist = HashMap<String, Song>(songs.size)
        private val byTitleDurSec = HashMap<String, Song>(songs.size)

        init {
            for (s in songs) {
                byId[s.id] = s
                val fName = extractFileName(s.path).trim().lowercase(Locale.ENGLISH)
                val folder = s.folderName.trim().lowercase(Locale.ENGLISH)
                val title = s.title.trim().lowercase(Locale.ENGLISH)
                val artist = s.artist.trim().lowercase(Locale.ENGLISH)
                val durSec = s.duration / 1000L

                if (fName.isNotEmpty()) {
                    if (s.size > 0L) {
                        byFileAndSize.putIfAbsent("$fName::${s.size}", s)
                    }
                    byFileAndDurSec.putIfAbsent("$fName::$durSec", s)
                    if (folder.isNotEmpty()) {
                        byFolderAndFile.putIfAbsent("$folder::$fName", s)
                    }
                    if (!byUniqueFileName.containsKey(fName)) {
                        byUniqueFileName[fName] = s
                    } else {
                        byUniqueFileName[fName] = null // Ambiguous filename
                    }
                }

                if (title.isNotEmpty()) {
                    if (artist.isNotEmpty()) {
                        byTitleArtistDurSec.putIfAbsent("$title::$artist::$durSec", s)
                        byTitleArtist.putIfAbsent("$title::$artist", s)
                    }
                    byTitleDurSec.putIfAbsent("$title::$durSec", s)
                }
            }
        }

        fun resolveSong(trackObj: JSONObject): Song? {
            val oldId = trackObj.optLong("id", -1L)
            val fName = trackObj.optString("fileName", "").trim().lowercase(Locale.ENGLISH)
            val folder = trackObj.optString("folderName", "").trim().lowercase(Locale.ENGLISH)
            val title = trackObj.optString("title", "").trim().lowercase(Locale.ENGLISH)
            val artist = trackObj.optString("artist", "").trim().lowercase(Locale.ENGLISH)
            val durMs = trackObj.optLong("duration", 0L)
            val durSec = durMs / 1000L
            val sizeBytes = trackObj.optLong("size", 0L)
            val hasMetadata = fName.isNotEmpty() || title.isNotEmpty()

            // Tier 1: Same-device fast path — ONLY accept oldId if metadata agrees (prevents new-phone collisions)
            if (oldId > 0L) {
                val candidate = byId[oldId]
                if (candidate != null) {
                    if (!hasMetadata) return candidate
                    val candFile = extractFileName(candidate.path).trim().lowercase(Locale.ENGLISH)
                    val candTitle = candidate.title.trim().lowercase(Locale.ENGLISH)
                    val fileMatches = fName.isNotEmpty() && candFile == fName
                    val titleMatches = title.isNotEmpty() && candTitle == title
                    val sizeMatches = sizeBytes > 0L && candidate.size == sizeBytes
                    if (fileMatches || titleMatches || sizeMatches) {
                        return candidate
                    }
                }
            }

            // Tier 2: Exact fileName + exact file size (immune to folder moves & MediaStore rounding)
            if (fName.isNotEmpty() && sizeBytes > 0L) {
                byFileAndSize["$fName::$sizeBytes"]?.let { return it }
            }

            // Tier 3: Exact fileName + duration within ±2 seconds
            if (fName.isNotEmpty() && durMs > 0L) {
                for (delta in longArrayOf(0L, -1L, 1L, -2L, 2L)) {
                    byFileAndDurSec["$fName::${durSec + delta}"]?.let { return it }
                }
            }

            // Tier 4: Exact folderName + fileName
            if (folder.isNotEmpty() && fName.isNotEmpty()) {
                byFolderAndFile["$folder::$fName"]?.let { return it }
            }

            // Tier 5: Unique fileName across entire library
            if (fName.isNotEmpty()) {
                byUniqueFileName[fName]?.let { return it }
            }

            // Tier 6: Title + Artist + duration (±2 seconds)
            if (title.isNotEmpty() && artist.isNotEmpty() && durMs > 0L) {
                for (delta in longArrayOf(0L, -1L, 1L, -2L, 2L)) {
                    byTitleArtistDurSec["$title::$artist::${durSec + delta}"]?.let { return it }
                }
            }

            // Tier 7: Title + Artist
            if (title.isNotEmpty() && artist.isNotEmpty()) {
                byTitleArtist["$title::$artist"]?.let { return it }
            }

            // Tier 8: Title + duration (±2 seconds) — catches Unknown vs tagged artist variations
            if (title.isNotEmpty() && durMs > 0L) {
                for (delta in longArrayOf(0L, -1L, 1L, -2L, 2L)) {
                    byTitleDurSec["$title::${durSec + delta}"]?.let { return it }
                }
            }

            return null
        }

        fun resolveSongId(trackObj: JSONObject): Long? = resolveSong(trackObj)?.id
    }

    /**
     * Recursively remaps old MediaStore song IDs inside Multi-Queue & Extended Stats JSON payloads
     * without touching timestamps, durations, or non-song-ID fields.
     */
    private fun remapSongIdsInJsonObject(
        source: JSONObject,
        oldIdToNewId: Map<Long, Long>,
        hasIdCatalog: Boolean,
        parentKeyLower: String = ""
    ): JSONObject {
        if (oldIdToNewId.isEmpty() && !hasIdCatalog) return source
        val result = JSONObject()
        val isTrackMapContainer =
            (parentKeyLower.contains("song") || parentKeyLower.contains("track")) &&
                !parentKeyLower.contains("day") &&
                !parentKeyLower.contains("date") &&
                !parentKeyLower.contains("month") &&
                !parentKeyLower.contains("year")

        val keys = source.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val value = source.opt(rawKey) ?: continue
            val keyLower = rawKey.lowercase(Locale.ENGLISH)

            var targetKey = rawKey
            if (isTrackMapContainer) {
                val numericKey = rawKey.toLongOrNull()
                if (numericKey != null && numericKey > 0L) {
                    val mappedKey = oldIdToNewId[numericKey]
                    if (mappedKey != null) {
                        targetKey = mappedKey.toString()
                    } else if (hasIdCatalog) {
                        continue
                    }
                }
            }

            when {
                rawKey in SINGLE_SONG_ID_KEYS || (rawKey == "id" && (source.has("title") || source.has("playCount") || source.has("seconds"))) -> {
                    val oldId = (value as? Number)?.toLong() ?: (value as? String)?.toLongOrNull() ?: -1L
                    if (oldId > 0L) {
                        val mapped = oldIdToNewId[oldId]
                        if (mapped != null) {
                            result.put(targetKey, if (value is String) mapped.toString() else mapped)
                        } else if (!hasIdCatalog) {
                            result.put(targetKey, value)
                        } else {
                            result.put(targetKey, -1L)
                        }
                    } else {
                        result.put(targetKey, value)
                    }
                }
                rawKey in SONG_ID_ARRAY_KEYS && value is JSONArray -> {
                    val remappedArr = JSONArray()
                    for (i in 0 until value.length()) {
                        val elem = value.opt(i)
                        val oldId = (elem as? Number)?.toLong() ?: (elem as? String)?.toLongOrNull() ?: -1L
                        if (oldId > 0L) {
                            val mapped = oldIdToNewId[oldId]
                            if (mapped != null) {
                                remappedArr.put(if (elem is String) mapped.toString() else mapped)
                            } else if (!hasIdCatalog) {
                                remappedArr.put(elem)
                            }
                        } else if (elem != null) {
                            remappedArr.put(elem)
                        }
                    }
                    result.put(targetKey, remappedArr)
                }
                value is JSONObject -> {
                    result.put(targetKey, remapSongIdsInJsonObject(value, oldIdToNewId, hasIdCatalog, keyLower))
                }
                value is JSONArray -> {
                    result.put(targetKey, remapSongIdsInJsonArray(value, oldIdToNewId, hasIdCatalog, keyLower))
                }
                else -> {
                    result.put(targetKey, value)
                }
            }
        }
        return result
    }

    private fun remapSongIdsInJsonArray(
        source: JSONArray,
        oldIdToNewId: Map<Long, Long>,
        hasIdCatalog: Boolean,
        parentKeyLower: String
    ): JSONArray {
        val out = JSONArray()
        for (i in 0 until source.length()) {
            when (val elem = source.opt(i)) {
                is JSONObject -> out.put(remapSongIdsInJsonObject(elem, oldIdToNewId, hasIdCatalog, parentKeyLower))
                is JSONArray -> out.put(remapSongIdsInJsonArray(elem, oldIdToNewId, hasIdCatalog, parentKeyLower))
                else -> if (elem != null) out.put(elem)
            }
        }
        return out
    }

    private fun encodeFileToBase64(file: File, maxBytes: Int): String? {
        return try {
            if (!file.exists() || !file.isFile) return null
            val len = file.length()
            if (len <= 0L || len > maxBytes.toLong()) return null
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun exportEmbeddedLrcFiles(appCtx: Context): JSONArray {
        val arr = JSONArray()
        try {
            val rootDir = appCtx.filesDir ?: return arr
            if (!rootDir.exists() || !rootDir.isDirectory) return arr
            val rootCanonical = rootDir.canonicalPath
            var totalBytes = 0L
            var count = 0

            val stack = ArrayDeque<File>()
            stack.add(rootDir)
            while (stack.isNotEmpty() && count < MAX_LRC_FILES && totalBytes < MAX_TOTAL_LRC_BYTES) {
                val current = stack.removeFirst()
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (child.isDirectory) {
                        stack.add(child)
                    } else if (child.isFile && child.name.endsWith(".lrc", ignoreCase = true)) {
                        val size = child.length()
                        if (size <= 0L || size > MAX_SINGLE_LRC_BYTES || totalBytes + size > MAX_TOTAL_LRC_BYTES) {
                            continue
                        }
                        try {
                            val childCanonical = child.canonicalPath
                            if (!childCanonical.startsWith(rootCanonical + File.separator)) continue
                            val relPath = childCanonical.removePrefix(rootCanonical + File.separator)
                            val content = child.readText(Charsets.UTF_8)
                            if (content.isNotBlank()) {
                                arr.put(
                                    JSONObject().apply {
                                        put("relPath", relPath)
                                        put("content", content)
                                    }
                                )
                                totalBytes += size
                                count++
                                if (count >= MAX_LRC_FILES) break
                            }
                        } catch (_: Exception) {}
                    }
                }
            }
        } catch (_: Exception) {}
        return arr
    }

    private fun importEmbeddedLrcFiles(
        appCtx: Context,
        lrcArr: JSONArray?,
        oldIdToNewId: Map<Long, Long>
    ) {
        if (lrcArr == null || lrcArr.length() == 0) return
        try {
            val rootDir = appCtx.filesDir ?: return
            val rootPrefix = rootDir.canonicalPath + File.separator

            for (i in 0 until lrcArr.length()) {
                val item = lrcArr.optJSONObject(i) ?: continue
                val relPath = item.optString("relPath", "").trim()
                val content = item.optString("content", "")
                if (relPath.isEmpty() || content.isEmpty() || relPath.contains("..")) continue

                try {
                    // Remap `<oldSongId>.lrc` filenames to `<newSongId>.lrc` on a new device
                    val fileName = relPath.substringAfterLast(File.separatorChar, relPath)
                    val parentRel = if (relPath.contains(File.separatorChar)) relPath.substringBeforeLast(File.separatorChar) else ""
                    val baseStem = fileName.removeSuffix(".lrc").removeSuffix(".LRC")
                    val stemId = baseStem.toLongOrNull()
                    val finalRelPath = if (stemId != null && oldIdToNewId.containsKey(stemId)) {
                        val mappedName = "${oldIdToNewId[stemId]}.lrc"
                        if (parentRel.isNotEmpty()) "$parentRel${File.separatorChar}$mappedName" else mappedName
                    } else {
                        relPath
                    }

                    val outFile = File(rootDir, finalRelPath)
                    if (!outFile.canonicalPath.startsWith(rootPrefix)) continue
                    outFile.parentFile?.mkdirs()
                    outFile.writeText(content, Charsets.UTF_8)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    /**
     * Reloads ArtistDataManager's in-memory Compose state directly from its SharedPreferences
     * after a backup restore, preventing stale memory state from overwriting restored rules.
     */
    private fun reloadArtistDataManagerOnMain(context: Context) {
        ArtistDataManager.init(context)
        val p = context.applicationContext.getSharedPreferences(ARTISTS_PREFS_NAME, Context.MODE_PRIVATE)

        ArtistDataManager.hiddenArtists.clear()
        ArtistDataManager.hiddenArtists.addAll(p.getStringSet("hidden_artists", emptySet()) ?: emptySet())

        ArtistDataManager.pinnedArtists.clear()
        ArtistDataManager.pinnedArtists.addAll(p.getStringSet("pinned_artists", emptySet()) ?: emptySet())

        ArtistDataManager.artistAliases.clear()
        p.getString("artist_aliases", null)?.let { json ->
            try {
                val obj = JSONObject(json)
                obj.keys().forEach { ArtistDataManager.artistAliases[it] = obj.getString(it) }
            } catch (_: Exception) {}
        }

        ArtistDataManager.manuallyCreatedArtists.clear()
        p.getString("custom_artists", null)?.let { json ->
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) ArtistDataManager.manuallyCreatedArtists.add(arr.getString(i))
            } catch (_: Exception) {}
        }

        ArtistDataManager.removedSongMap.clear()
        p.getString("removed_songs_map", null)?.let { json ->
            try {
                val obj = JSONObject(json)
                obj.keys().forEach { key ->
                    val arr = obj.getJSONArray(key)
                    val list = mutableListOf<Long>()
                    for (i in 0 until arr.length()) list.add(arr.getLong(i))
                    ArtistDataManager.removedSongMap[key] = list
                }
            } catch (_: Exception) {}
        }

        ArtistDataManager.movedSongMap.clear()
        p.getString("moved_songs_map", null)?.let { json ->
            try {
                val obj = JSONObject(json)
                obj.keys().forEach { key ->
                    val arr = obj.getJSONArray(key)
                    val list = mutableListOf<Long>()
                    for (i in 0 until arr.length()) list.add(arr.getLong(i))
                    ArtistDataManager.movedSongMap[key] = list
                }
            } catch (_: Exception) {}
        }

        ArtistDataManager.customArtistImages.clear()
        p.getString("custom_artist_images", null)?.let { json ->
            try {
                val obj = JSONObject(json)
                obj.keys().forEach { ArtistDataManager.customArtistImages[it] = obj.getString(it) }
            } catch (_: Exception) {}
        }

        ArtistDataManager.minSongsForArtist = p.getInt("rule_min_songs_for_artist", 1).coerceIn(1, 20)
        ArtistDataManager.groupSmallArtistsIntoOthers = p.getBoolean("rule_group_into_others", true)

        ArtistDataManager.splitDelimiters.clear()
        p.getString("rule_split_delimiters", null)?.let { json ->
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val d = arr.getString(i)
                    if (d.isNotBlank()) ArtistDataManager.splitDelimiters.add(d)
                }
            } catch (_: Exception) {}
        }
        if (ArtistDataManager.splitDelimiters.isEmpty()) {
            ArtistDataManager.splitDelimiters.addAll(ArtistDataManager.DEFAULT_DELIMITERS)
        }

        ArtistDataManager.protectedArtists.clear()
        val protJson = p.getString("rule_protected_artists", null)
        if (protJson != null) {
            try {
                val arr = JSONArray(protJson)
                for (i in 0 until arr.length()) {
                    val name = arr.getString(i)
                    if (name.isNotBlank()) ArtistDataManager.protectedArtists.add(name)
                }
            } catch (_: Exception) {}
        } else {
            ArtistDataManager.protectedArtists.addAll(ArtistDataManager.DEFAULT_PROTECTED_ARTISTS)
        }

        ArtistDataManager.refreshTrigger++
    }

    private data class ExportMainSnapshot(
        val songs: List<Song>,
        val playlists: List<Playlist>,
        val history: List<Song>,
        val currentSong: Song?,
        val currentPositionMs: Long,
        val playbackQueue: List<Song>,
        val currentSectionName: String,
        val isShuffleOn: Boolean,
        val repeatModeState: Int,
        val playbackSpeed: Float,
        val shuffleBlacklistedSongIds: Set<Long>,
        val profileName: String,
        val profileEmail: String,
        val profileImagePath: String?,
        val artistRemovedSongMap: Map<String, List<Long>>,
        val artistMovedSongMap: Map<String, List<Long>>,
        val customArtistImages: Map<String, String>,
        val audioEffectsJson: JSONObject,
        val perDeviceEqJson: JSONObject,
        val multiQueueJson: JSONObject
    )

    suspend fun exportFullBackup(
        context: Context,
        manager: MusicManager,
        targetUri: Uri
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext

            // Ensure stats engines are loaded from disk & flushed before exporting
            ListeningStatsManager.ensureStarted(appCtx)
            ListeningStatsManager.flushNow()

            // Snapshot all Compose-backed state on Main before switching to IO serialization
            val snap = withContext(Dispatchers.Main.immediate) {
                ArtistDataManager.init(appCtx)
                PerDeviceEqManager.init(appCtx)
                MelovishMultiQueueManager.init(appCtx)
                val fullCatalog = if (manager.rawStorageSongs.isNotEmpty()) {
                    manager.rawStorageSongs.toList()
                } else {
                    manager.allSongs.toList()
                }
                ExportMainSnapshot(
                    songs = fullCatalog,
                    playlists = manager.customPlaylists.toList(),
                    history = manager.historySongs.toList(),
                    currentSong = manager.currentSong,
                    currentPositionMs = manager.currentPosition.coerceAtLeast(0L),
                    playbackQueue = manager.playbackQueue.toList(),
                    currentSectionName = manager.currentSectionName,
                    isShuffleOn = manager.isShuffleOn,
                    repeatModeState = manager.repeatModeState,
                    playbackSpeed = manager.playbackSpeed,
                    shuffleBlacklistedSongIds = manager.shuffleBlacklistedSongIds.toSet(),
                    profileName = manager.profileName,
                    profileEmail = manager.profileEmail,
                    profileImagePath = manager.profileImagePath,
                    artistRemovedSongMap = ArtistDataManager.removedSongMap.mapValues { it.value.toList() },
                    artistMovedSongMap = ArtistDataManager.movedSongMap.mapValues { it.value.toList() },
                    customArtistImages = ArtistDataManager.customArtistImages.toMap(),
                    audioEffectsJson = AudioEffectsManager.exportToJson(),
                    perDeviceEqJson = PerDeviceEqManager.exportToJson(),
                    multiQueueJson = MelovishMultiQueueManager.exportToJson()
                )
            }

            MelovishExtendedStatsEngine.init(appCtx)
            val extendedStatsObj = MelovishExtendedStatsEngine.exportToJson()
            val songById = snap.songs.associateBy { it.id }

            // 1. Portable ID catalog (enables 100% accurate remapping of Multi-Queues, Extended Stats, Hidden, Lyrics & Blacklisted tracks)
            val idCatalogArr = JSONArray()
            for (song in snap.songs) {
                idCatalogArr.put(songSignatureToJson(song))
            }

            // 2. Portable Playlists
            val playlistsArr = JSONArray()
            for (pl in snap.playlists) {
                val tracksArr = JSONArray()
                for (sid in pl.songIds) {
                    val s = songById[sid]
                    if (s != null) {
                        tracksArr.put(songSignatureToJson(s))
                    } else {
                        tracksArr.put(JSONObject().put("id", sid))
                    }
                }
                playlistsArr.put(
                    JSONObject().apply {
                        put("id", pl.id)
                        put("name", pl.name)
                        put("isFolderPinned", pl.isFolderPinned)
                        put("folderName", pl.folderName ?: "")
                        put("icon", pl.icon)
                        put("iconColorHex", pl.iconColorHex)
                        put("tracks", tracksArr)
                    }
                )
            }

            // 3. Portable Play Counts, Favorites & Full Recently Played History
            val playCountsArr = JSONArray()
            val favoritesArr = JSONArray()
            val historyMerged = LinkedHashMap<Long, Pair<Song, Long>>()

            for (song in snap.songs) {
                if (song.playCount > 0) {
                    playCountsArr.put(
                        songSignatureToJson(song).apply {
                            put("playCount", song.playCount)
                        }
                    )
                }
                if (song.isFavorite) {
                    favoritesArr.put(songSignatureToJson(song))
                }
                if (song.lastPlayed > 0L) {
                    historyMerged[song.id] = song to song.lastPlayed
                }
            }
            snap.history.forEachIndexed { idx, s ->
                val existingTs = historyMerged[s.id]?.second ?: 0L
                val effectiveTs = maxOf(existingTs, s.lastPlayed).let {
                    if (it > 0L) it else (System.currentTimeMillis() - (idx * 1000L))
                }
                historyMerged[s.id] = s to effectiveTs
            }
            val historyArr = JSONArray()
            historyMerged.values
                .sortedByDescending { it.second }
                .take(500)
                .forEach { (s, ts) ->
                    historyArr.put(
                        songSignatureToJson(s).apply {
                            put("lastPlayed", ts)
                        }
                    )
                }

            // 4. Portable Exact Playback State (Track + Position + Active Queue + Mode)
            val playbackStateObj = JSONObject().apply {
                if (snap.currentSong != null) {
                    put("currentSong", songSignatureToJson(snap.currentSong))
                }
                put("currentPositionMs", snap.currentPositionMs)
                put("currentSectionName", snap.currentSectionName)
                put("isShuffleOn", snap.isShuffleOn)
                put("repeatModeState", snap.repeatModeState)
                put("playbackSpeed", snap.playbackSpeed.toDouble())
                val queueArr = JSONArray()
                snap.playbackQueue.take(2000).forEach { qSong ->
                    queueArr.put(songSignatureToJson(qSong))
                }
                put("queue", queueArr)
            }

            // 5. Portable Shuffle-Blacklisted Songs
            val shuffleBlacklistArr = JSONArray()
            for (sid in snap.shuffleBlacklistedSongIds) {
                val s = songById[sid]
                if (s != null) shuffleBlacklistArr.put(songSignatureToJson(s))
            }

            // 6. Portable Artist Removed / Moved Song Overrides
            val portableRemovedArtistsObj = JSONObject()
            for ((artistName, ids) in snap.artistRemovedSongMap) {
                val arr = JSONArray()
                for (sid in ids) {
                    val s = songById[sid]
                    if (s != null) arr.put(songSignatureToJson(s))
                }
                if (arr.length() > 0) portableRemovedArtistsObj.put(artistName, arr)
            }
            val portableMovedArtistsObj = JSONObject()
            for ((artistName, ids) in snap.artistMovedSongMap) {
                val arr = JSONArray()
                for (sid in ids) {
                    val s = songById[sid]
                    if (s != null) arr.put(songSignatureToJson(s))
                }
                if (arr.length() > 0) portableMovedArtistsObj.put(artistName, arr)
            }

            // 7. Embedded Profile Avatar (Base64)
            val profileObj = JSONObject().apply {
                put("name", snap.profileName)
                put("email", snap.profileEmail)
                put("imagePath", snap.profileImagePath ?: "")
                val avatarPath = snap.profileImagePath
                if (!avatarPath.isNullOrBlank()) {
                    val avatarFile = File(avatarPath)
                    val encoded = encodeFileToBase64(avatarFile, MAX_PROFILE_IMAGE_BYTES)
                    if (encoded != null) {
                        put("imageFileName", sanitizeFileName(avatarFile.name, "melovish_profile_avatar.jpg"))
                        put("imageBase64", encoded)
                    }
                }
            }

            // 8. Embedded Custom Artist Images (Base64)
            val embeddedArtistImagesObj = JSONObject()
            var totalArtistImgBytes = 0L
            for ((artistName, imgPath) in snap.customArtistImages) {
                if (imgPath.isBlank() || totalArtistImgBytes >= MAX_TOTAL_ARTIST_IMAGES_BYTES) continue
                val imgFile = File(imgPath)
                val len = if (imgFile.exists() && imgFile.isFile) imgFile.length() else 0L
                if (len <= 0L || len > MAX_SINGLE_ARTIST_IMAGE_BYTES || totalArtistImgBytes + len > MAX_TOTAL_ARTIST_IMAGES_BYTES) {
                    continue
                }
                val encoded = encodeFileToBase64(imgFile, MAX_SINGLE_ARTIST_IMAGE_BYTES)
                if (encoded != null) {
                    embeddedArtistImagesObj.put(
                        artistName,
                        JSONObject().apply {
                            put("fileName", sanitizeFileName(imgFile.name, "artist_${artistName.hashCode()}.jpg"))
                            put("base64", encoded)
                        }
                    )
                    totalArtistImgBytes += len
                }
            }

            // 9. Embedded Local Offline `.lrc` Lyrics Files
            val embeddedLrcArr = exportEmbeddedLrcFiles(appCtx)

            // 10. All SharedPreferences (Theme, Glass, Layout, Search History, Folder Colors, Sort/View Modes, Artist Rules, etc.)
            val allPrefsObj = exportAllSharedPreferences(appCtx)

            val root = JSONObject().apply {
                put("app", BACKUP_APP_ID)
                put("schemaVersion", SCHEMA_VERSION)
                put("exportedAtMillis", System.currentTimeMillis())
                put("profile", profileObj)
                put("listeningStats", ListeningStatsManager.exportToJson())
                put("extendedListeningStats", extendedStatsObj)
                put("audioEffects", snap.audioEffectsJson)
                put("perDeviceAutoEq", snap.perDeviceEqJson)
                put("multiQueues", snap.multiQueueJson)
                put("portableSongCatalog", idCatalogArr)
                put("portablePlaybackState", playbackStateObj)
                put("portablePlaylists", playlistsArr)
                put("portablePlayCounts", playCountsArr)
                put("portableFavorites", favoritesArr)
                put("portableHistory", historyArr)
                put("portableShuffleBlacklistSongs", shuffleBlacklistArr)
                put("portableArtistRemovedSongs", portableRemovedArtistsObj)
                put("portableArtistMovedSongs", portableMovedArtistsObj)
                put("embeddedArtistImages", embeddedArtistImagesObj)
                put("embeddedLrcFiles", embeddedLrcArr)
                put("allSharedPreferences", allPrefsObj)
            }

            val outputStream = try {
                appCtx.contentResolver.openOutputStream(targetUri, "wt")
            } catch (_: Exception) {
                appCtx.contentResolver.openOutputStream(targetUri)
            } ?: return@withContext Result.failure(IllegalStateException("Could not open output file."))

            outputStream.use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { writer ->
                    writer.write(root.toString(2))
                    writer.flush()
                }
            }

            Result.success(
                BackupSummary(
                    playlistsCount = snap.playlists.size,
                    prefsFilesCount = allPrefsObj.length(),
                    playCountEntries = playCountsArr.length(),
                    includesAudioEffects = true,
                    includesListeningStats = true
                )
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    suspend fun importFullBackup(
        context: Context,
        manager: MusicManager,
        sourceUri: Uri
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext
            val rawJson = appCtx.contentResolver.openInputStream(sourceUri)?.use { ins ->
                BufferedReader(InputStreamReader(ins, Charsets.UTF_8)).readText()
            } ?: return@withContext Result.failure(IllegalStateException("Could not read backup file."))

            val root = JSONObject(rawJson)
            if (root.optString("app") != BACKUP_APP_ID) {
                return@withContext Result.failure(IllegalArgumentException("Not a valid Melovish backup file."))
            }

            // Ensure ListeningStatsManager prefs are initialized even on a fresh install before first play
            ListeningStatsManager.ensureStarted(appCtx)

            // 1. Snapshot full device library (including currently hidden tracks so hidden/blacklist remapping works)
            val songsSnapshot = withContext(Dispatchers.Main.immediate) {
                if (manager.rawStorageSongs.isNotEmpty()) manager.rawStorageSongs.toList()
                else manager.allSongs.toList()
            }
            val matcher = CrossDeviceSongMatcher(songsSnapshot)

            // 2. Build oldId -> newId map across the entire backup catalog (plus portable arrays for v2 compatibility)
            val oldIdToNewId = HashMap<Long, Long>()
            val catalogArr = root.optJSONArray("portableSongCatalog")
            val hasIdCatalog = catalogArr != null && catalogArr.length() > 0

            fun registerMappingFromSignature(sigObj: JSONObject) {
                val oldId = sigObj.optLong("id", -1L)
                if (oldId <= 0L || oldIdToNewId.containsKey(oldId)) return
                val resolved = matcher.resolveSongId(sigObj)
                if (resolved != null) {
                    oldIdToNewId[oldId] = resolved
                }
            }

            if (catalogArr != null) {
                for (i in 0 until catalogArr.length()) {
                    catalogArr.optJSONObject(i)?.let { registerMappingFromSignature(it) }
                }
            }
            listOf("portablePlayCounts", "portableFavorites", "portableHistory", "portableShuffleBlacklistSongs").forEach { key ->
                val arr = root.optJSONArray(key)
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { registerMappingFromSignature(it) }
                    }
                }
            }
            root.optJSONArray("portablePlaylists")?.let { pls ->
                for (i in 0 until pls.length()) {
                    val tracks = pls.optJSONObject(i)?.optJSONArray("tracks") ?: continue
                    for (j in 0 until tracks.length()) {
                        tracks.optJSONObject(j)?.let { registerMappingFromSignature(it) }
                    }
                }
            }

            // 3. Restore all SharedPreferences (skipping stale/raw per-song keys & remapping IDs cleanly)
            val hasPortablePlayCounts = root.optJSONArray("portablePlayCounts") != null
            val hasPortableFavorites = root.optJSONArray("portableFavorites") != null
            val hasPortableHistory = root.optJSONArray("portableHistory") != null
            val hasPortablePlaylists = root.optJSONArray("portablePlaylists") != null
            val allPrefsObj = root.optJSONObject("allSharedPreferences")
            val restoredPrefsCount = if (allPrefsObj != null) {
                importAllSharedPreferences(
                    context = appCtx,
                    prefsRoot = allPrefsObj,
                    skipRawPlayCounts = hasPortablePlayCounts,
                    skipRawFavorites = hasPortableFavorites,
                    skipRawHistory = hasPortableHistory,
                    skipRawPlaylists = hasPortablePlaylists,
                    oldIdToNewId = oldIdToNewId,
                    hasIdCatalog = hasIdCatalog
                )
            } else {
                0
            }

            // 4. Restore Listening Stats, Streak, and ID-Remapped Extended Listening Stats
            val statsObj = root.optJSONObject("listeningStats")
            if (statsObj != null) {
                ListeningStatsManager.importFromJson(statsObj)
            }
            val rawExtendedStatsObj = root.optJSONObject("extendedListeningStats")
            if (rawExtendedStatsObj != null) {
                val remappedExtended = remapSongIdsInJsonObject(rawExtendedStatsObj, oldIdToNewId, hasIdCatalog)
                MelovishExtendedStatsEngine.importFromJson(appCtx, remappedExtended)
            }

            // 5. Restore portable Playlists (preserving pinned folders, icons & colours)
            val restoredPlaylists = mutableListOf<Playlist>()
            val playlistsArr = root.optJSONArray("portablePlaylists")
            if (playlistsArr != null) {
                for (i in 0 until playlistsArr.length()) {
                    val plObj = playlistsArr.optJSONObject(i) ?: continue
                    val tracksArr = plObj.optJSONArray("tracks")
                    val resolvedIds = ArrayList<Long>()
                    val seen = HashSet<Long>()
                    if (tracksArr != null) {
                        for (j in 0 until tracksArr.length()) {
                            val tObj = tracksArr.optJSONObject(j) ?: continue
                            val resolved = matcher.resolveSongId(tObj)
                            if (resolved != null && seen.add(resolved)) {
                                resolvedIds.add(resolved)
                            }
                        }
                    }
                    val folderName = plObj.optString("folderName", "").takeIf { it.isNotBlank() }
                    restoredPlaylists.add(
                        Playlist(
                            id = plObj.optString("id", "restored_${System.currentTimeMillis()}_$i"),
                            name = plObj.optString("name", "Playlist ${i + 1}"),
                            songIds = resolvedIds.toImmutableList(),
                            isFolderPinned = plObj.optBoolean("isFolderPinned", false),
                            folderName = folderName,
                            icon = plObj.optString("icon", "🎵"),
                            iconColorHex = plObj.optLong("iconColorHex", 0xFF38BDF8L)
                        )
                    )
                }
            }

            // 6. Restore portable Play Counts, Favorites & Recently Played History into MusicManager prefs
            val prefsEditor = manager.prefs.edit()
            val restoredFavoriteIds = HashSet<Long>()
            var restoredPlayCountEntries = 0

            val playCountsArr = root.optJSONArray("portablePlayCounts")
            if (playCountsArr != null) {
                for (i in 0 until playCountsArr.length()) {
                    val item = playCountsArr.optJSONObject(i) ?: continue
                    val resolvedId = matcher.resolveSongId(item) ?: continue
                    val count = item.optInt("playCount", 0)
                    if (count > 0) {
                        val existing = manager.prefs.getInt("play_count_$resolvedId", 0)
                        prefsEditor.putInt("play_count_$resolvedId", maxOf(existing, count))
                        restoredPlayCountEntries++
                    }
                }
            }

            val favoritesArr = root.optJSONArray("portableFavorites")
            if (favoritesArr != null) {
                for (i in 0 until favoritesArr.length()) {
                    val item = favoritesArr.optJSONObject(i) ?: continue
                    val resolvedId = matcher.resolveSongId(item) ?: continue
                    prefsEditor.putBoolean("fav_$resolvedId", true)
                    restoredFavoriteIds.add(resolvedId)
                }
            }

            val historyArr = root.optJSONArray("portableHistory")
            if (historyArr != null) {
                val baseTs = System.currentTimeMillis()
                for (i in 0 until historyArr.length()) {
                    val item = historyArr.optJSONObject(i) ?: continue
                    val resolvedId = matcher.resolveSongId(item) ?: continue
                    val savedTs = item.optLong("lastPlayed", 0L)
                    val effectiveTs = if (savedTs > 0L) savedTs else (baseTs - (i * 1000L))
                    val existingTs = manager.prefs.getLong("last_played_$resolvedId", 0L)
                    prefsEditor.putLong("last_played_$resolvedId", maxOf(existingTs, effectiveTs))
                }
            }
            prefsEditor.commit()

            // 7. Remap Artist Removed / Moved Song Maps & Restore Embedded Custom Artist Images
            val artistPrefs = appCtx.getSharedPreferences(ARTISTS_PREFS_NAME, Context.MODE_PRIVATE)
            val artistEditor = artistPrefs.edit()
            var artistPrefsDirty = false

            root.optJSONObject("portableArtistRemovedSongs")?.let { removedObj ->
                val outMap = JSONObject()
                val keys = removedObj.keys()
                while (keys.hasNext()) {
                    val artistName = keys.next()
                    val sigArr = removedObj.optJSONArray(artistName) ?: continue
                    val idArr = JSONArray()
                    val seen = HashSet<Long>()
                    for (i in 0 until sigArr.length()) {
                        val resolved = sigArr.optJSONObject(i)?.let { matcher.resolveSongId(it) }
                        if (resolved != null && seen.add(resolved)) idArr.put(resolved)
                    }
                    if (idArr.length() > 0) outMap.put(artistName, idArr)
                }
                artistEditor.putString("removed_songs_map", outMap.toString())
                artistPrefsDirty = true
            }

            root.optJSONObject("portableArtistMovedSongs")?.let { movedObj ->
                val outMap = JSONObject()
                val keys = movedObj.keys()
                while (keys.hasNext()) {
                    val artistName = keys.next()
                    val sigArr = movedObj.optJSONArray(artistName) ?: continue
                    val idArr = JSONArray()
                    val seen = HashSet<Long>()
                    for (i in 0 until sigArr.length()) {
                        val resolved = sigArr.optJSONObject(i)?.let { matcher.resolveSongId(it) }
                        if (resolved != null && seen.add(resolved)) idArr.put(resolved)
                    }
                    if (idArr.length() > 0) outMap.put(artistName, idArr)
                }
                artistEditor.putString("moved_songs_map", outMap.toString())
                artistPrefsDirty = true
            }

            root.optJSONObject("embeddedArtistImages")?.let { imgsObj ->
                if (imgsObj.length() > 0) {
                    val artistImgDir = File(appCtx.filesDir, "artist_images").apply { mkdirs() }
                    val restoredImgMap = JSONObject()
                    artistPrefs.getString("custom_artist_images", null)?.let { existingJson ->
                        try {
                            val existing = JSONObject(existingJson)
                            existing.keys().forEach { k ->
                                val p = existing.optString(k, "")
                                if (p.isNotBlank() && File(p).exists()) {
                                    restoredImgMap.put(k, p)
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    val keys = imgsObj.keys()
                    while (keys.hasNext()) {
                        val artistName = keys.next()
                        val entry = imgsObj.optJSONObject(artistName) ?: continue
                        val b64 = entry.optString("base64", "")
                        if (b64.isBlank()) continue
                        try {
                            val fName = sanitizeFileName(
                                entry.optString("fileName", ""),
                                "artist_${artistName.hashCode()}.jpg"
                            )
                            val targetFile = File(artistImgDir, fName)
                            val decoded = Base64.decode(b64, Base64.DEFAULT)
                            if (decoded.isNotEmpty()) {
                                targetFile.writeBytes(decoded)
                                restoredImgMap.put(artistName, targetFile.absolutePath)
                            }
                        } catch (_: Exception) {}
                    }
                    artistEditor.putString("custom_artist_images", restoredImgMap.toString())
                    artistPrefsDirty = true
                }
            }
            if (artistPrefsDirty) {
                artistEditor.commit()
            }

            // 8. Restore Embedded Profile Avatar & Offline `.lrc` Lyrics Files
            val profileObj = root.optJSONObject("profile")
            val restoredProfileName = profileObj?.optString("name", "") ?: ""
            val restoredProfileEmail = profileObj?.optString("email", "") ?: ""
            var restoredAvatarPath: String? = null
            if (profileObj != null) {
                val avatarB64 = profileObj.optString("imageBase64", "")
                if (avatarB64.isNotBlank()) {
                    try {
                        val fName = sanitizeFileName(
                            profileObj.optString("imageFileName", ""),
                            "melovish_profile_avatar.jpg"
                        )
                        val avatarFile = File(appCtx.filesDir, fName)
                        val bytes = Base64.decode(avatarB64, Base64.DEFAULT)
                        if (bytes.isNotEmpty()) {
                            avatarFile.writeBytes(bytes)
                            restoredAvatarPath = avatarFile.absolutePath
                        }
                    } catch (_: Exception) {}
                } else {
                    val existingPath = profileObj.optString("imagePath", "")
                    if (existingPath.isNotBlank() && File(existingPath).exists()) {
                        restoredAvatarPath = existingPath
                    }
                }
            }

            importEmbeddedLrcFiles(appCtx, root.optJSONArray("embeddedLrcFiles"), oldIdToNewId)

            // 9. Resolve Portable Shuffle-Blacklisted Song IDs & Exact Playback State
            val resolvedBlacklistSongIds = HashSet<Long>()
            root.optJSONArray("portableShuffleBlacklistSongs")?.let { blArr ->
                for (i in 0 until blArr.length()) {
                    blArr.optJSONObject(i)?.let { sig ->
                        matcher.resolveSongId(sig)?.let { resolvedBlacklistSongIds.add(it) }
                    }
                }
            }

            val playbackObj = root.optJSONObject("portablePlaybackState")
            val resolvedCurrentSong = playbackObj?.optJSONObject("currentSong")?.let { matcher.resolveSong(it) }
            val restoredPositionMs = playbackObj?.optLong("currentPositionMs", 0L)?.coerceAtLeast(0L) ?: 0L
            val restoredSectionName = playbackObj?.optString("currentSectionName", "All Songs") ?: "All Songs"
            val restoredShuffleOn = playbackObj?.optBoolean("isShuffleOn", false) ?: false
            val restoredRepeatMode = playbackObj?.optInt("repeatModeState", -1) ?: -1
            val restoredSpeed = playbackObj?.optDouble("playbackSpeed", 1.0)?.toFloat() ?: 1.0f
            val resolvedActiveQueue = ArrayList<Song>()
            playbackObj?.optJSONArray("queue")?.let { qArr ->
                val seenQ = HashSet<Long>()
                for (i in 0 until qArr.length()) {
                    val s = qArr.optJSONObject(i)?.let { matcher.resolveSong(it) }
                    if (s != null && seenQ.add(s.id)) {
                        resolvedActiveQueue.add(s)
                    }
                }
            }

            // 10. Remap Multi-Queues JSON before Main-thread import
            val fxObj = root.optJSONObject("audioEffects")
            val perDeviceEqObj = root.optJSONObject("perDeviceAutoEq")
            val rawMultiQueueObj = root.optJSONObject("multiQueues")
            val remappedMultiQueueObj = rawMultiQueueObj?.let {
                remapSongIdsInJsonObject(it, oldIdToNewId, hasIdCatalog)
            }
            val restoredMasterEqEnabled = manager.prefs.getBoolean("eq_enabled", true)

            withContext(Dispatchers.Main) {
                // Live-reload EVERY setting (theme, glass, accent, layout, sort/view modes, folder colors, EQ, hidden lists)
                manager.reloadAllSettingsFromPrefs(triggerScan = false)

                if (fxObj != null) {
                    AudioEffectsManager.importFromJson(
                        obj = fxObj,
                        masterEqEnabled = restoredMasterEqEnabled
                    )
                }
                if (perDeviceEqObj != null) {
                    PerDeviceEqManager.importFromJson(appCtx, perDeviceEqObj)
                }
                if (remappedMultiQueueObj != null) {
                    MelovishMultiQueueManager.importFromJson(appCtx, remappedMultiQueueObj)
                }

                restoredFavoriteIds.forEach { manager.favoriteSongIdsMap[it] = true }

                if (restoredPlaylists.isNotEmpty()) {
                    manager.customPlaylists.clear()
                    manager.customPlaylists.addAll(restoredPlaylists)
                    restoredPlaylists.find { it.name == "Favorites" }?.songIds?.forEach {
                        manager.favoriteSongIdsMap[it] = true
                    }
                    manager.savePlaylists()
                }

                for (blId in resolvedBlacklistSongIds) {
                    if (blId !in manager.shuffleBlacklistedSongIds) {
                        manager.toggleShuffleBlacklistSong(blId)
                    }
                }

                if (restoredProfileName.isNotBlank() || restoredAvatarPath != null) {
                    manager.savePermanentProfileFromPath(
                        restoredProfileName.ifBlank { manager.profileName },
                        restoredProfileEmail.ifBlank { manager.profileEmail },
                        restoredAvatarPath
                    )
                }

                reloadArtistDataManagerOnMain(appCtx)
                manager.refreshArtistsInBackground()
                manager.scanStorage(forceRefresh = true)

                // Silently stage exact active track, queue, timestamp, speed & repeat mode (zero audio blip, zero fake +1 playCount)
                if (resolvedCurrentSong != null) {
                    val queueToLoad = if (resolvedActiveQueue.isNotEmpty()) {
                        if (resolvedActiveQueue.any { it.id == resolvedCurrentSong.id }) {
                            resolvedActiveQueue
                        } else {
                            listOf(resolvedCurrentSong) + resolvedActiveQueue
                        }
                    } else {
                        listOf(resolvedCurrentSong)
                    }
                    val safePos = restoredPositionMs.coerceIn(
                        0L,
                        (resolvedCurrentSong.duration - 500L).coerceAtLeast(0L)
                    )
                    manager.playSong(
                        song = resolvedCurrentSong,
                        queue = queueToLoad,
                        section = restoredSectionName.ifBlank { "All Songs" },
                        initialPositionMs = safePos,
                        preserveShuffleState = true,
                        isAlreadyShuffled = restoredShuffleOn,
                        autoPlay = false,
                        recordPlay = false
                    )
                    if (restoredSpeed in 0.25f..3.0f && abs(restoredSpeed - 1.0f) > 0.01f) {
                        manager.setMagneticSpeed(restoredSpeed)
                    }
                    if (restoredRepeatMode in 0..2) {
                        repeat(3) {
                            if (manager.repeatModeState != restoredRepeatMode) {
                                manager.toggleRepeat()
                            }
                        }
                    }
                }

                MelovishWidgetStore.syncFromManager(appCtx, manager)
            }

            Result.success(
                BackupSummary(
                    playlistsCount = restoredPlaylists.size,
                    prefsFilesCount = restoredPrefsCount,
                    playCountEntries = restoredPlayCountEntries,
                    includesAudioEffects = fxObj != null,
                    includesListeningStats = statsObj != null
                )
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }
}
