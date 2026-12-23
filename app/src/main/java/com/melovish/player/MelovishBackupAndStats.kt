package com.melovish.player

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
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
// 📌 LISTENING TIME & DAILY STREAK TRACKER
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

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    private var tickerJob: Job? = null
    private val dailyBuckets = LinkedHashMap<String, Long>()
    private var lastActiveDayKey: String = ""
    private var pendingDirtySeconds: Int = 0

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
        if (tickerJob?.isActive != true) {
            tickerJob = scope.launch {
                while (isActive) {
                    delay(1000L)
                    val active = MusicManager.activeInstance
                    if (active != null && active.isPlaying) {
                        recordListeningSecond()
                        appContext?.let { MelovishExtendedStatsEngine.recordSecondTick(it) }
                    } else if (pendingDirtySeconds > 0) {
                        persistNow()
                        MelovishExtendedStatsEngine.flushNow()
                    }
                }
            }
        }
    }

    private fun todayKey(): String = dayFormatter.get()?.format(Date()) ?: "2026-01-01"

    private fun yesterdayKey(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return dayFormatter.get()?.format(cal.time) ?: ""
    }

    private fun last7DayKeys(): Set<String> {
        val fmt = dayFormatter.get() ?: return emptySet()
        val cal = Calendar.getInstance()
        val keys = HashSet<String>(7)
        for (i in 0 until 7) {
            keys.add(fmt.format(cal.time))
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return keys
    }

    @Synchronized
    private fun loadFromPrefs(p: SharedPreferences) {
        allTimeListeningSec = p.getLong(KEY_ALL_TIME_SEC, 0L).coerceAtLeast(0L)
        currentStreakDays = p.getInt(KEY_STREAK_DAYS, 0).coerceAtLeast(0)
        bestStreakDays = p.getInt(KEY_BEST_STREAK_DAYS, 0).coerceAtLeast(0)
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
        val today = todayKey()
        val yesterday = yesterdayKey()
        if (lastActiveDayKey.isNotBlank() && lastActiveDayKey != today && lastActiveDayKey != yesterday) {
            currentStreakDays = 0
        }

        recomputeDerivedStats()
    }

    @Synchronized
    private fun recordListeningSecond() {
        val today = todayKey()
        val yesterday = yesterdayKey()

        if (lastActiveDayKey != today) {
            currentStreakDays = when (lastActiveDayKey) {
                yesterday -> currentStreakDays + 1
                "" -> 1
                else -> 1
            }
            if (currentStreakDays > bestStreakDays) {
                bestStreakDays = currentStreakDays
            }
            lastActiveDayKey = today
        }

        val updatedToday = (dailyBuckets[today] ?: 0L) + 1L
        dailyBuckets[today] = updatedToday
        allTimeListeningSec += 1L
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
        val today = todayKey()
        val weekKeys = last7DayKeys()
        val tSec = dailyBuckets[today] ?: 0L
        var wSec = 0L
        for (k in weekKeys) {
            wSec += dailyBuckets[k] ?: 0L
        }
        todayListeningSec = tSec
        weekListeningSec = wSec
    }

    @Synchronized
    private fun persistNow() {
        pendingDirtySeconds = 0
        val p = prefs ?: return
        val bucketsObj = JSONObject()
        dailyBuckets.forEach { (k, v) -> bucketsObj.put(k, v) }
        p.edit()
            .putLong(KEY_ALL_TIME_SEC, allTimeListeningSec)
            .putInt(KEY_STREAK_DAYS, currentStreakDays)
            .putInt(KEY_BEST_STREAK_DAYS, bestStreakDays)
            .putString(KEY_LAST_ACTIVE_DAY, lastActiveDayKey)
            .putString(KEY_DAILY_BUCKETS, bucketsObj.toString())
            .apply()
    }

    @Synchronized
    fun exportToJson(): JSONObject {
        val bucketsObj = JSONObject()
        dailyBuckets.forEach { (k, v) -> bucketsObj.put(k, v) }
        return JSONObject().apply {
            put(KEY_ALL_TIME_SEC, allTimeListeningSec)
            put(KEY_STREAK_DAYS, currentStreakDays)
            put(KEY_BEST_STREAK_DAYS, bestStreakDays)
            put(KEY_LAST_ACTIVE_DAY, lastActiveDayKey)
            put(KEY_DAILY_BUCKETS, bucketsObj)
        }
    }

    @Synchronized
    fun importFromJson(obj: JSONObject) {
        allTimeListeningSec = obj.optLong(KEY_ALL_TIME_SEC, allTimeListeningSec).coerceAtLeast(0L)
        currentStreakDays = obj.optInt(KEY_STREAK_DAYS, currentStreakDays).coerceAtLeast(0)
        bestStreakDays = obj.optInt(KEY_BEST_STREAK_DAYS, bestStreakDays).coerceAtLeast(currentStreakDays)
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

    suspend fun exportFullBackup(
        context: Context,
        manager: MusicManager,
        targetUri: Uri
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext
            val songsSnapshot = manager.allSongs.toList()
            val songById = songsSnapshot.associateBy { it.id }
            val playlistsSnapshot = manager.customPlaylists.toList()
            val historySnapshot = manager.historySongs.toList()

            val (perDeviceEqObj, multiQueueObj) = withContext(Dispatchers.Main.immediate) {
                PerDeviceEqManager.init(appCtx)
                MelovishMultiQueueManager.init(appCtx)
                PerDeviceEqManager.exportToJson() to MelovishMultiQueueManager.exportToJson()
            }
            MelovishExtendedStatsEngine.init(appCtx)
            val extendedStatsObj = MelovishExtendedStatsEngine.exportToJson()

            val playlistsArr = JSONArray()
            for (pl in playlistsSnapshot) {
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
                        put("icon", pl.icon)
                        put("iconColorHex", pl.iconColorHex)
                        put("tracks", tracksArr)
                    }
                )
            }

            val playCountsArr = JSONArray()
            for (song in songsSnapshot) {
                if (song.playCount > 0) {
                    playCountsArr.put(
                        songSignatureToJson(song).apply {
                            put("playCount", song.playCount)
                        }
                    )
                }
            }

            val historyArr = JSONArray()
            historySnapshot.take(200).forEach { s ->
                historyArr.put(songSignatureToJson(s))
            }

            val allPrefsObj = exportAllSharedPreferences(appCtx)

            val root = JSONObject().apply {
                put("app", BACKUP_APP_ID)
                put("schemaVersion", SCHEMA_VERSION)
                put("exportedAtMillis", System.currentTimeMillis())
                put("profile", JSONObject().apply {
                    put("name", manager.profileName)
                    put("email", manager.profileEmail)
                    put("imagePath", manager.profileImagePath ?: "")
                })
                put("listeningStats", ListeningStatsManager.exportToJson())
                put("extendedListeningStats", extendedStatsObj)
                put("audioEffects", AudioEffectsManager.exportToJson())
                put("perDeviceAutoEq", perDeviceEqObj)
                put("multiQueues", multiQueueObj)
                put("portablePlaylists", playlistsArr)
                put("portablePlayCounts", playCountsArr)
                put("portableHistory", historyArr)
                put("allSharedPreferences", allPrefsObj)
            }

            appCtx.contentResolver.openOutputStream(targetUri)?.use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { writer ->
                    writer.write(root.toString(2))
                    writer.flush()
                }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open output file."))

            Result.success(
                BackupSummary(
                    playlistsCount = playlistsSnapshot.size,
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

            // 1. Restore all SharedPreferences files (themes, glass, artist rules, folder colors, sort/view modes, etc.)
            val allPrefsObj = root.optJSONObject("allSharedPreferences")
            val restoredPrefsCount = if (allPrefsObj != null) {
                importAllSharedPreferences(appCtx, allPrefsObj)
            } else {
                0
            }

            // 2. Restore Listening Stats, Extended Stats & Streak
            val statsObj = root.optJSONObject("listeningStats")
            if (statsObj != null) {
                ListeningStatsManager.importFromJson(statsObj)
            }
            val extendedStatsObj = root.optJSONObject("extendedListeningStats")
            if (extendedStatsObj != null) {
                MelovishExtendedStatsEngine.importFromJson(appCtx, extendedStatsObj)
            }

            // 3. Restore Custom Audio Effects & Pro EQ
            val fxObj = root.optJSONObject("audioEffects")
            if (fxObj != null) {
                AudioEffectsManager.importFromJson(
                    obj = fxObj,
                    masterEqEnabled = AudioEffectsManager.proEqProcessor.enabled || AudioEffectsManager.isProEqModeActive
                )
            }

            // 4. Build portable song lookup for cross-device playlist matching
            val songsSnapshot = manager.allSongs.toList()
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
                    restoredPlaylists.add(
                        Playlist(
                            id = plObj.optString("id", "restored_${System.currentTimeMillis()}_$i"),
                            name = plObj.optString("name", "Playlist ${i + 1}"),
                            songIds = resolvedIds.toImmutableList(),
                            icon = plObj.optString("icon", "🎵"),
                            iconColorHex = plObj.optLong("iconColorHex", 0xFF38BDF8L)
                        )
                    )
                }
            }

            val playCountsCount = root.optJSONArray("portablePlayCounts")?.length() ?: 0
            val profileObj = root.optJSONObject("profile")
            val restoredProfileName = profileObj?.optString("name", "") ?: ""
            val restoredProfileEmail = profileObj?.optString("email", "") ?: ""
            val perDeviceEqObj = root.optJSONObject("perDeviceAutoEq")
            val multiQueueObj = root.optJSONObject("multiQueues")

            withContext(Dispatchers.Main) {
                if (perDeviceEqObj != null) {
                    PerDeviceEqManager.importFromJson(appCtx, perDeviceEqObj)
                }
                if (multiQueueObj != null) {
                    MelovishMultiQueueManager.importFromJson(appCtx, multiQueueObj)
                }
                if (restoredPlaylists.isNotEmpty()) {
                    manager.customPlaylists.clear()
                    manager.customPlaylists.addAll(restoredPlaylists)
                    manager.savePlaylists()
                }
                if (restoredProfileName.isNotBlank()) {
                    manager.savePermanentProfile(restoredProfileName, restoredProfileEmail, null)
                }
                ArtistDataManager.init(appCtx)
                manager.refreshArtistsInBackground()
                manager.scanStorage()
                MelovishWidgetStore.syncFromManager(appCtx, manager)
            }

            Result.success(
                BackupSummary(
                    playlistsCount = restoredPlaylists.size,
                    prefsFilesCount = restoredPrefsCount,
                    playCountEntries = playCountsCount,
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
