package com.melovish.player

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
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

        if (prefs == null) {
            val p = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = p
            loadFromPrefs(p)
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
            .apply()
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
// 📌 FULL LOCAL JSON BACKUP & RESTORE ENGINE (MAX COVERAGE + PORTABLE MATCH)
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
    private const val SCHEMA_VERSION = 2
    private const val ARTISTS_PREFS_NAME = "melovish_artists_prefs_v12"

    fun defaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "Melovish_Backup_$stamp.json"
    }

    private fun extractFileName(path: String): String {
        if (path.isBlank()) return ""
        val idx = path.lastIndexOf(File.separatorChar)
        return if (idx >= 0 && idx < path.length - 1) path.substring(idx + 1) else path
    }

    private fun songSignatureToJson(song: Song): JSONObject {
        return JSONObject().apply {
            put("id", song.id)
            put("title", song.title)
            put("artist", song.artist)
            put("folderName", song.folderName)
            put("fileName", extractFileName(song.path))
            put("duration", song.duration)
        }
    }

    private fun discoverSharedPrefsNames(context: Context): List<String> {
        val dir = File(context.applicationInfo.dataDir, "shared_prefs")
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".xml") }
            ?.map { it.name.removeSuffix(".xml") }
            ?.sorted()
            ?: emptyList()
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
                    if (v == null) continue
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

    private fun importAllSharedPreferences(context: Context, prefsRoot: JSONObject): Int {
        var restoredFiles = 0
        val fileNames = prefsRoot.keys()
        while (fileNames.hasNext()) {
            val name = fileNames.next()
            val fileObj = prefsRoot.optJSONObject(name) ?: continue
            try {
                val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val editor = sp.edit()
                val keys = fileObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val typed = fileObj.optJSONObject(key) ?: continue
                    when (typed.optString("t")) {
                        "S" -> editor.putString(key, typed.optString("v", ""))
                        "B" -> editor.putBoolean(key, typed.optBoolean("v", false))
                        "I" -> editor.putInt(key, typed.optInt("v", 0))
                        "L" -> editor.putLong(key, typed.optLong("v", 0L))
                        "F" -> editor.putFloat(key, typed.optDouble("v", 0.0).toFloat())
                        "SS" -> {
                            val arr = typed.optJSONArray("v")
                            val set = LinkedHashSet<String>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    set.add(arr.optString(i, ""))
                                }
                            }
                            editor.putStringSet(key, set)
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
        val profileName: String,
        val profileEmail: String,
        val profileImagePath: String?,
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

            // Snapshot all Compose-backed state on Main before switching to IO serialization
            val snap = withContext(Dispatchers.Main.immediate) {
                PerDeviceEqManager.init(appCtx)
                MelovishMultiQueueManager.init(appCtx)
                ExportMainSnapshot(
                    songs = manager.allSongs.toList(),
                    playlists = manager.customPlaylists.toList(),
                    history = manager.historySongs.toList(),
                    profileName = manager.profileName,
                    profileEmail = manager.profileEmail,
                    profileImagePath = manager.profileImagePath,
                    audioEffectsJson = AudioEffectsManager.exportToJson(),
                    perDeviceEqJson = PerDeviceEqManager.exportToJson(),
                    multiQueueJson = MelovishMultiQueueManager.exportToJson()
                )
            }

            MelovishExtendedStatsEngine.init(appCtx)
            val extendedStatsObj = MelovishExtendedStatsEngine.exportToJson()
            val songById = snap.songs.associateBy { it.id }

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

            val playCountsArr = JSONArray()
            val favoritesArr = JSONArray()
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
            }

            val historyArr = JSONArray()
            snap.history.take(200).forEach { s ->
                historyArr.put(
                    songSignatureToJson(s).apply {
                        put("lastPlayed", s.lastPlayed)
                    }
                )
            }

            val allPrefsObj = exportAllSharedPreferences(appCtx)

            val root = JSONObject().apply {
                put("app", BACKUP_APP_ID)
                put("schemaVersion", SCHEMA_VERSION)
                put("exportedAtMillis", System.currentTimeMillis())
                put("profile", JSONObject().apply {
                    put("name", snap.profileName)
                    put("email", snap.profileEmail)
                    put("imagePath", snap.profileImagePath ?: "")
                })
                put("listeningStats", ListeningStatsManager.exportToJson())
                put("extendedListeningStats", extendedStatsObj)
                put("audioEffects", snap.audioEffectsJson)
                put("perDeviceAutoEq", snap.perDeviceEqJson)
                put("multiQueues", snap.multiQueueJson)
                put("portablePlaylists", playlistsArr)
                put("portablePlayCounts", playCountsArr)
                put("portableFavorites", favoritesArr)
                put("portableHistory", historyArr)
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

            // 1. Snapshot current library safely on Main before matching portable songs on IO
            val songsSnapshot = withContext(Dispatchers.Main.immediate) {
                manager.allSongs.toList()
            }

            // 2. Restore all SharedPreferences files (themes, glass, artist rules, folder colors, sort/view modes, etc.)
            val allPrefsObj = root.optJSONObject("allSharedPreferences")
            val restoredPrefsCount = if (allPrefsObj != null) {
                importAllSharedPreferences(appCtx, allPrefsObj)
            } else {
                0
            }

            // 3. Restore Listening Stats, Extended Stats & Streak
            val statsObj = root.optJSONObject("listeningStats")
            if (statsObj != null) {
                ListeningStatsManager.importFromJson(statsObj)
            }
            val extendedStatsObj = root.optJSONObject("extendedListeningStats")
            if (extendedStatsObj != null) {
                MelovishExtendedStatsEngine.importFromJson(appCtx, extendedStatsObj)
            }

            // 4. Build portable song lookup for cross-device matching
            val byId = songsSnapshot.associateBy { it.id }
            val byFileAndDur = songsSnapshot.associateBy {
                "${extractFileName(it.path).lowercase(Locale.ENGLISH)}::${it.duration / 1000L}"
            }
            val byTitleAndArtist = songsSnapshot.associateBy {
                "${it.title.trim().lowercase(Locale.ENGLISH)}::${it.artist.trim().lowercase(Locale.ENGLISH)}"
            }

            fun resolveSongId(trackObj: JSONObject): Long? {
                val id = trackObj.optLong("id", -1L)
                if (id > 0L && byId.containsKey(id)) return id

                val fName = trackObj.optString("fileName", "").lowercase(Locale.ENGLISH)
                val durSec = trackObj.optLong("duration", 0L) / 1000L
                if (fName.isNotBlank()) {
                    byFileAndDur["$fName::$durSec"]?.let { return it.id }
                }

                val t = trackObj.optString("title", "").trim().lowercase(Locale.ENGLISH)
                val a = trackObj.optString("artist", "").trim().lowercase(Locale.ENGLISH)
                if (t.isNotBlank()) {
                    byTitleAndArtist["$t::$a"]?.let { return it.id }
                }
                return if (id > 0L) id else null
            }

            // 5. Restore portable Playlists (preserving pinned folders)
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
                            val resolved = resolveSongId(tObj)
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

            // 6. Restore portable Play Counts, Favorites & History into MusicManager prefs
            val prefsEditor = manager.prefs.edit()
            val restoredFavoriteIds = HashSet<Long>()
            var restoredPlayCountEntries = 0

            val playCountsArr = root.optJSONArray("portablePlayCounts")
            if (playCountsArr != null) {
                for (i in 0 until playCountsArr.length()) {
                    val item = playCountsArr.optJSONObject(i) ?: continue
                    val resolvedId = resolveSongId(item) ?: continue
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
                    val resolvedId = resolveSongId(item) ?: continue
                    prefsEditor.putBoolean("fav_$resolvedId", true)
                    restoredFavoriteIds.add(resolvedId)
                }
            }

            val historyArr = root.optJSONArray("portableHistory")
            if (historyArr != null) {
                val baseTs = System.currentTimeMillis()
                for (i in 0 until historyArr.length()) {
                    val item = historyArr.optJSONObject(i) ?: continue
                    val resolvedId = resolveSongId(item) ?: continue
                    val savedTs = item.optLong("lastPlayed", 0L)
                    val effectiveTs = if (savedTs > 0L) savedTs else (baseTs - (i * 1000L))
                    prefsEditor.putLong("last_played_$resolvedId", effectiveTs)
                }
            }
            prefsEditor.commit()

            val fxObj = root.optJSONObject("audioEffects")
            val profileObj = root.optJSONObject("profile")
            val restoredProfileName = profileObj?.optString("name", "") ?: ""
            val restoredProfileEmail = profileObj?.optString("email", "") ?: ""
            val perDeviceEqObj = root.optJSONObject("perDeviceAutoEq")
            val multiQueueObj = root.optJSONObject("multiQueues")
            val restoredMasterEqEnabled = manager.prefs.getBoolean("eq_enabled", true)

            withContext(Dispatchers.Main) {
                if (fxObj != null) {
                    AudioEffectsManager.importFromJson(
                        obj = fxObj,
                        masterEqEnabled = restoredMasterEqEnabled
                    )
                }
                if (perDeviceEqObj != null) {
                    PerDeviceEqManager.importFromJson(appCtx, perDeviceEqObj)
                }
                if (multiQueueObj != null) {
                    MelovishMultiQueueManager.importFromJson(appCtx, multiQueueObj)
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
                if (restoredProfileName.isNotBlank()) {
                    manager.savePermanentProfile(restoredProfileName, restoredProfileEmail, null)
                }
                reloadArtistDataManagerOnMain(appCtx)
                manager.refreshArtistsInBackground()
                manager.scanStorage()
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
