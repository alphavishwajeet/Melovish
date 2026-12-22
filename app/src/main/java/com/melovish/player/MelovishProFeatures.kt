package com.melovish.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// =========================================================================
// 📌 1. PER-DEVICE AUTO-EQ PROFILES ENGINE & LIQUID GLASS SCREEN
// =========================================================================

@Immutable
data class DeviceEqProfile(
    val deviceKey: String,
    val displayName: String,
    val icon: String,
    val eqEnabled: Boolean = true,
    val useProEq: Boolean = true,
    val presetName: String = "Flat",
    val bassBoostPercent: Int = 0,
    val virtualizerPercent: Int = 0
)

@UnstableApi
object AutoEqManager {
    private const val PREFS_NAME = "melovish_auto_eq_v1"
    private var prefs: SharedPreferences? = null
    private var callbackRegistered = false
    private var appContext: Context? = null
    private var isInitializingPrefs = false

    private val _isAutoEqEnabled = mutableStateOf(false)
    var isAutoEqEnabled: Boolean
        get() = _isAutoEqEnabled.value
        set(value) {
            _isAutoEqEnabled.value = value
            if (!isInitializingPrefs) {
                prefs?.edit()?.putBoolean("auto_eq_enabled", value)?.apply()
                if (value) {
                    appContext?.let { detectCurrentOutput(it, applyIfMatched = true) }
                }
            }
        }

    var activeDeviceKey by mutableStateOf("phone_speaker")
    var activeDeviceName by mutableStateOf("Phone Speaker")
    var activeDeviceIcon by mutableStateOf("📱")
    val savedProfiles = mutableStateListOf<DeviceEqProfile>()

    @Synchronized
    fun init(context: Context) {
        if (prefs == null) {
            appContext = context.applicationContext
            prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            isInitializingPrefs = true
            try {
                isAutoEqEnabled = prefs?.getBoolean("auto_eq_enabled", false) ?: false
            } finally {
                isInitializingPrefs = false
            }
            loadProfiles()
        }
        detectCurrentOutput(context, applyIfMatched = false)
        registerAudioCallback(context)
    }

    private fun loadProfiles() {
        savedProfiles.clear()
        val raw = prefs?.getString("profiles_json", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                savedProfiles.add(
                    DeviceEqProfile(
                        deviceKey = o.getString("key"),
                        displayName = o.getString("name"),
                        icon = o.optString("icon", "🎧"),
                        eqEnabled = o.optBoolean("eqEnabled", true),
                        useProEq = o.optBoolean("useProEq", true),
                        presetName = o.optString("preset", "Flat"),
                        bassBoostPercent = o.optInt("bass", 0).coerceIn(0, 100),
                        virtualizerPercent = o.optInt("virt", 0).coerceIn(0, 100)
                    )
                )
            }
        } catch (_: Exception) {}
    }

    private fun persistProfiles() {
        val p = prefs ?: return
        val arr = JSONArray()
        savedProfiles.forEach { prof ->
            arr.put(
                JSONObject().apply {
                    put("key", prof.deviceKey)
                    put("name", prof.displayName)
                    put("icon", prof.icon)
                    put("eqEnabled", prof.eqEnabled)
                    put("useProEq", prof.useProEq)
                    put("preset", prof.presetName)
                    put("bass", prof.bassBoostPercent)
                    put("virt", prof.virtualizerPercent)
                }
            )
        }
        p.edit().putString("profiles_json", arr.toString()).apply()
    }

    fun saveProfile(profile: DeviceEqProfile) {
        val idx = savedProfiles.indexOfFirst { it.deviceKey == profile.deviceKey }
        if (idx >= 0) savedProfiles[idx] = profile else savedProfiles.add(0, profile)
        persistProfiles()
    }

    fun deleteProfile(deviceKey: String) {
        savedProfiles.removeAll { it.deviceKey == deviceKey }
        persistProfiles()
    }

    fun captureCurrentEqForActiveDevice(manager: MusicManager): DeviceEqProfile {
        val usePro = AudioEffectsManager.isProEqModeActive
        val preset = if (usePro) AudioEffectsManager.selectedProPreset else manager.selectedEqPreset
        val profile = DeviceEqProfile(
            deviceKey = activeDeviceKey,
            displayName = activeDeviceName,
            icon = activeDeviceIcon,
            eqEnabled = manager.isEqEnabled,
            useProEq = usePro,
            presetName = preset,
            bassBoostPercent = manager.bassBoostPercent,
            virtualizerPercent = manager.virtualizerPercent
        )
        saveProfile(profile)
        return profile
    }

    fun applyProfile(profile: DeviceEqProfile, manager: MusicManager, showToast: Boolean = true) {
        manager.toggleEqualizer(profile.eqEnabled)
        if (profile.eqEnabled) {
            manager.setProEqModeActive(profile.useProEq)
            if (profile.useProEq) {
                if (AudioEffectsManager.pro10BandPresets.containsKey(profile.presetName)) {
                    AudioEffectsManager.applyPro10Preset(profile.presetName)
                }
            } else {
                if (manager.eqPresetNames.contains(profile.presetName)) {
                    manager.applyEqPreset(profile.presetName)
                }
            }
            manager.setBassBoost(profile.bassBoostPercent)
            manager.setVirtualizer(profile.virtualizerPercent)
        }
        if (showToast) {
            appContext?.let { ctx ->
                Toast.makeText(ctx, "Auto-EQ: ${profile.displayName} → ${profile.presetName}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun hasBluetoothNamePermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    fun detectCurrentOutput(context: Context, applyIfMatched: Boolean = true) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val canReadBtName = hasBluetoothNamePermission(context)

        val btDevice = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        val wiredDevice = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }

        val (newKey, newName, newIcon) = when {
            btDevice != null -> {
                val rawName = if (canReadBtName) btDevice.productName?.toString()?.trim().orEmpty() else ""
                val cleanName = if (rawName.isNotBlank() && !rawName.equals(Build.MODEL, ignoreCase = true)) rawName else "Bluetooth Audio"
                Triple("bt_${cleanName.lowercase(Locale.ENGLISH)}", cleanName, "🎧")
            }
            wiredDevice != null -> {
                Triple("wired_audio", "Wired / USB Audio", "🔌")
            }
            else -> {
                Triple("phone_speaker", "Phone Speaker", "📱")
            }
        }

        val changed = newKey != activeDeviceKey
        activeDeviceKey = newKey
        activeDeviceName = newName
        activeDeviceIcon = newIcon

        if (applyIfMatched && isAutoEqEnabled && changed) {
            val match = savedProfiles.firstOrNull { it.deviceKey == newKey }
                ?: if (newKey.startsWith("bt_")) savedProfiles.firstOrNull { it.deviceKey == "bt_bluetooth audio" } else null
            val manager = MusicManager.activeInstance
            if (match != null && manager != null) {
                applyProfile(match, manager, showToast = true)
            }
        }
    }

    private fun registerAudioCallback(context: Context) {
        if (callbackRegistered) return
        val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        callbackRegistered = true
        audioManager.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    detectCurrentOutput(context.applicationContext, applyIfMatched = true)
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    detectCurrentOutput(context.applicationContext, applyIfMatched = true)
                }
            },
            null
        )
    }
}

@UnstableApi
@Composable
fun AutoEqProfilesScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    LaunchedEffect(Unit) {
        AutoEqManager.init(context)
        AutoEqManager.detectCurrentOutput(context, applyIfMatched = false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassBackButton(isDark = isDark, onClick = onBack)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Per-Device Auto-EQ", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Auto-switch EQ & Bass when Bluetooth or wired gear connects", color = Color(0xFF64748B), fontSize = 11.5.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "auto_eq_master") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    SettingSwitchRow(
                        icon = "🎛️",
                        title = "Enable Auto-EQ Switching",
                        subtitle = "Automatically apply saved EQ profile on connect.",
                        checked = AutoEqManager.isAutoEqEnabled,
                        textColor = textColor,
                        accentColor = accent
                    ) {
                        manager.triggerHapticFeedback(false)
                        AutoEqManager.isAutoEqEnabled = it
                    }
                }
            }

            item(key = "auto_eq_current_device") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(accent.copy(alpha = if (isDark) 0.16f else 0.12f))
                        .border(1.3.dp, accent.copy(alpha = 0.50f), RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(AutoEqManager.activeDeviceIcon, fontSize = 24.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CONNECTED OUTPUT", color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                            Text(AutoEqManager.activeDeviceName, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    val currentEqLabel = when {
                        !manager.isEqEnabled -> "EQ Off"
                        AudioEffectsManager.isProEqModeActive -> "Pro: ${AudioEffectsManager.selectedProPreset} • Bass ${manager.bassBoostPercent}%"
                        else -> "Basic: ${manager.selectedEqPreset} • Bass ${manager.bassBoostPercent}%"
                    }
                    Text("Current sound: $currentEqLabel", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            val saved = AutoEqManager.captureCurrentEqForActiveDevice(manager)
                            Toast.makeText(context, "Saved EQ profile for ${saved.displayName}", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp).pressScale()
                    ) {
                        Text("Save Current EQ for ${AutoEqManager.activeDeviceName}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item(key = "auto_eq_saved_hdr") {
                Text(
                    text = "Saved Device Profiles (${AutoEqManager.savedProfiles.size})",
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (AutoEqManager.savedProfiles.isEmpty()) {
                item(key = "auto_eq_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Connect your earbuds, car audio, or speaker, tune your EQ, and tap Save above.",
                            color = Color(0xFF64748B),
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(AutoEqManager.savedProfiles, key = { it.deviceKey }) { profile ->
                    val isCurrent = profile.deviceKey == AutoEqManager.activeDeviceKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(
                                width = if (isCurrent) 1.5.dp else 1.2.dp,
                                brush = if (isCurrent) Brush.linearGradient(listOf(accent, accent)) else glassBorderBrush,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                AutoEqManager.applyProfile(profile, manager, showToast = true)
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(profile.icon, fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.displayName, color = if (isCurrent) accent else textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            val desc = if (!profile.eqEnabled) "EQ Off"
                            else "${if (profile.useProEq) "Pro" else "Basic"}: ${profile.presetName} • Bass ${profile.bassBoostPercent}% • 3D ${profile.virtualizerPercent}%"
                            Text(desc, color = Color(0xFF64748B), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .bounceClick {
                                    manager.triggerHapticFeedback(true)
                                    AutoEqManager.deleteProfile(profile.deviceKey)
                                }
                                .clip(CircleShape)
                                .background(Color(0x1AEF4444)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🗑", fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 2. MULTIPLE INDEPENDENT QUEUES (MUSICOLET-STYLE, UP TO 5 QUEUES)
// =========================================================================

@Immutable
data class SavedQueueSlot(
    val id: String,
    val name: String,
    val songIds: List<Long> = emptyList(),
    val currentSongId: Long? = null,
    val positionMs: Long = 0L
)

@UnstableApi
object MultiQueueManager {
    private const val PREFS_NAME = "melovish_multi_queues_v1"
    const val MAX_QUEUES = 5
    private var prefs: SharedPreferences? = null

    val queues = mutableStateListOf<SavedQueueSlot>()
    var activeQueueId by mutableStateOf("main")

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        activeQueueId = prefs?.getString("active_queue_id", "main") ?: "main"
        loadQueues()
        if (queues.isEmpty()) {
            queues.add(SavedQueueSlot(id = "main", name = "Main"))
            persist()
        }
        if (queues.none { it.id == activeQueueId }) {
            activeQueueId = queues.first().id
        }
    }

    private fun loadQueues() {
        queues.clear()
        val raw = prefs?.getString("queues_json", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val idsArr = o.optJSONArray("songIds")
                val ids = mutableListOf<Long>()
                if (idsArr != null) {
                    for (j in 0 until idsArr.length()) ids.add(idsArr.getLong(j))
                }
                val curId = if (o.has("currentSongId") && !o.isNull("currentSongId")) o.getLong("currentSongId") else null
                queues.add(
                    SavedQueueSlot(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        songIds = ids,
                        currentSongId = curId,
                        positionMs = o.optLong("posMs", 0L)
                    )
                )
            }
        } catch (_: Exception) {}
    }

    private fun persist() {
        val p = prefs ?: return
        val arr = JSONArray()
        queues.forEach { q ->
            val idsArr = JSONArray()
            q.songIds.forEach { idsArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", q.id)
                    put("name", q.name)
                    put("songIds", idsArr)
                    if (q.currentSongId != null) put("currentSongId", q.currentSongId)
                    put("posMs", q.positionMs)
                }
            )
        }
        p.edit()
            .putString("queues_json", arr.toString())
            .putString("active_queue_id", activeQueueId)
            .apply()
    }

    fun snapshotActiveFromManager(manager: MusicManager) {
        val idx = queues.indexOfFirst { it.id == activeQueueId }
        if (idx >= 0) {
            queues[idx] = queues[idx].copy(
                songIds = manager.playbackQueue.map { it.id },
                currentSongId = manager.currentSong?.id,
                positionMs = manager.currentPosition
            )
            persist()
        }
    }

    fun switchToQueue(targetId: String, manager: MusicManager) {
        if (targetId == activeQueueId) return
        snapshotActiveFromManager(manager)
        val target = queues.firstOrNull { it.id == targetId } ?: return
        activeQueueId = targetId
        persist()

        val byId = manager.allSongs.associateBy { it.id }
        val resolvedSongs = target.songIds.mapNotNull { byId[it] }
        if (resolvedSongs.isNotEmpty()) {
            val startSong = resolvedSongs.firstOrNull { it.id == target.currentSongId } ?: resolvedSongs.first()
            manager.playSong(
                song = startSong,
                queue = resolvedSongs,
                section = "Queue: ${target.name}",
                preserveShuffleState = true,
                isAlreadyShuffled = manager.isShuffleOn
            )
            if (target.positionMs > 1000L && target.positionMs < startSong.duration) {
                manager.seekTo(target.positionMs)
            }
        }
    }

    fun createQueue(name: String, manager: MusicManager): Boolean {
        if (queues.size >= MAX_QUEUES) return false
        snapshotActiveFromManager(manager)
        val clean = name.trim().ifBlank { "Queue ${queues.size + 1}" }
        val newSlot = SavedQueueSlot(
            id = "q_${System.currentTimeMillis()}",
            name = clean,
            songIds = manager.playbackQueue.map { it.id },
            currentSongId = manager.currentSong?.id,
            positionMs = manager.currentPosition
        )
        queues.add(newSlot)
        activeQueueId = newSlot.id
        persist()
        return true
    }

    fun renameQueue(queueId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val idx = queues.indexOfFirst { it.id == queueId }
        if (idx >= 0) {
            queues[idx] = queues[idx].copy(name = clean)
            persist()
        }
    }

    fun deleteQueue(queueId: String, manager: MusicManager): Boolean {
        if (queues.size <= 1 || queueId == "main") return false
        val wasActive = activeQueueId == queueId
        queues.removeAll { it.id == queueId }
        if (wasActive && queues.isNotEmpty()) {
            switchToQueue(queues.first().id, manager)
        } else {
            persist()
        }
        return true
    }
}

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun MultiQueueBar(
    manager: MusicManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    LaunchedEffect(Unit) {
        MultiQueueManager.init(context)
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<SavedQueueSlot?>(null) }
    var nameDraft by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(MultiQueueManager.queues, key = { it.id }) { slot ->
                val isActive = slot.id == MultiQueueManager.activeQueueId
                val bg by animateColorAsState(
                    targetValue = if (isActive) accent else cardBg,
                    animationSpec = MelovishMotion.effectSpring(),
                    label = "mqChipBg_${slot.id}"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .border(
                            width = 1.1.dp,
                            brush = if (isActive) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), accent)) else glassBorderBrush,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .combinedClickable(
                            onClick = {
                                manager.triggerHapticFeedback(false)
                                MultiQueueManager.switchToQueue(slot.id, manager)
                            },
                            onLongClick = {
                                manager.triggerHapticFeedback(true)
                                nameDraft = slot.name
                                editingSlot = slot
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = slot.name,
                        color = if (isActive) Color.White else textColor,
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            if (MultiQueueManager.queues.size < MultiQueueManager.MAX_QUEUES) {
                item(key = "mq_add_btn") {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                nameDraft = "Queue ${MultiQueueManager.queues.size + 1}"
                                showCreateDialog = true
                            }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text("+ New", color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AnimatedCenterDialog(manager = manager, onDismiss = { showCreateDialog = false }) { dismiss ->
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(manager.getCurrentDialogColor())
                    .border(1.4.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("New Independent Queue", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    placeholder = { Text("e.g. Workout, Night Chill") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        cursorColor = accent
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = dismiss,
                        modifier = Modifier.weight(1f).height(44.dp).pressScale(),
                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                        border = BorderStroke(1.1.dp, glassBorderBrush),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Cancel", color = textColor, fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            MultiQueueManager.createQueue(nameDraft, manager)
                            dismiss()
                        },
                        modifier = Modifier.weight(1f).height(44.dp).pressScale(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Create", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    if (editingSlot != null) {
        val slot = editingSlot!!
        AnimatedCenterDialog(manager = manager, onDismiss = { editingSlot = null }) { dismiss ->
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(manager.getCurrentDialogColor())
                    .border(1.4.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Edit Queue", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        cursorColor = accent
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (slot.id != "main") {
                        Button(
                            onClick = {
                                manager.triggerHapticFeedback(true)
                                MultiQueueManager.deleteQueue(slot.id, manager)
                                dismiss()
                            },
                            modifier = Modifier.weight(1f).height(44.dp).pressScale(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x22EF4444)),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold) }
                    }
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            MultiQueueManager.renameQueue(slot.id, nameDraft)
                            dismiss()
                        },
                        modifier = Modifier.weight(1f).height(44.dp).pressScale(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Save", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

// =========================================================================
// 📌 3. LISTENING WRAPPED / MONTHLY INSIGHTS CARD + PNG SHARE EXPORTER
// =========================================================================

enum class WrappedTimeframe(val label: String) {
    THIS_MONTH("This Month"),
    ALL_TIME("All-Time")
}

enum class WrappedAspectRatio(val label: String, val widthPx: Int, val heightPx: Int, val previewRatio: Float) {
    STORY("9:16 Story", 1080, 1920, 9f / 16f),
    SQUARE("1:1 Square", 1080, 1080, 1f)
}

@Immutable
data class WrappedStatsSnapshot(
    val periodLabel: String,
    val listenerName: String,
    val topArtist: String,
    val topArtistPlays: Int,
    val topTrackTitle: String,
    val topTrackArtist: String,
    val topTrackPlays: Int,
    val totalHoursFormatted: String,
    val totalPlays: Int,
    val favouriteCount: Int,
    val streakDays: Int
)

@UnstableApi
object WrappedCardGenerator {

    fun computeStats(manager: MusicManager, timeframe: WrappedTimeframe): WrappedStatsSnapshot {
        val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date())
        val pool = when (timeframe) {
            WrappedTimeframe.THIS_MONTH -> {
                if (manager.historySongs.isNotEmpty()) manager.historySongs.toList()
                else manager.allSongs.filter { it.playCount > 0 }
            }
            WrappedTimeframe.ALL_TIME -> manager.allSongs.toList()
        }

        val playedSongs = pool.filter { it.playCount > 0 }.ifEmpty { pool }
        val topTrack = playedSongs.maxByOrNull { it.playCount }
        val artistCounts = HashMap<String, Int>()
        var totalPlays = 0
        var totalMs = 0L

        for (s in playedSongs) {
            val plays = s.playCount.coerceAtLeast(if (timeframe == WrappedTimeframe.THIS_MONTH) 1 else 0)
            totalPlays += plays
            totalMs += s.duration.coerceAtLeast(0L) * plays
            val artName = s.artist.trim().ifBlank { "Unknown Artist" }
            artistCounts[artName] = (artistCounts[artName] ?: 0) + plays
        }

        val topArtistEntry = artistCounts.entries.maxByOrNull { it.value }
        val totalHours = totalMs / 3_600_000.0
        val hoursFormatted = when {
            totalHours >= 10.0 -> "${totalHours.roundToInt()} hrs"
            totalHours >= 1.0 -> String.format(Locale.US, "%.1f hrs", totalHours)
            else -> "${(totalMs / 60_000L).coerceAtLeast(1L)} mins"
        }

        val savedStreak = manager.prefs.getInt("listening_streak_days", 1).coerceAtLeast(1)

        return WrappedStatsSnapshot(
            periodLabel = if (timeframe == WrappedTimeframe.THIS_MONTH) monthLabel else "All-Time Wrapped",
            listenerName = manager.profileName.ifBlank { "Melovish Listener" },
            topArtist = topArtistEntry?.key ?: "No Artist Yet",
            topArtistPlays = topArtistEntry?.value ?: 0,
            topTrackTitle = topTrack?.title ?: "No Track Yet",
            topTrackArtist = topTrack?.artist?.ifBlank { "Unknown Artist" } ?: "",
            topTrackPlays = topTrack?.playCount ?: 0,
            totalHoursFormatted = hoursFormatted,
            totalPlays = totalPlays,
            favouriteCount = manager.allSongs.count { it.isFavorite },
            streakDays = savedStreak
        )
    }

    suspend fun renderAndSharePng(
        context: Context,
        stats: WrappedStatsSnapshot,
        accentColor: Color,
        aspect: WrappedAspectRatio
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val w = aspect.widthPx
            val h = aspect.heightPx
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bmp)
            val accentInt = accentColor.toArgb()

            // 1. Luxury Deep Obsidian + Accent Gradient Backdrop
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(0xFF090D18.toInt(), blendColor(0xFF0E1526.toInt(), accentInt, 0.28f), 0xFF05070E.toInt()),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            // 2. Ambient Glow Orbs
            val orbPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(65, android.graphics.Color.red(accentInt), android.graphics.Color.green(accentInt), android.graphics.Color.blue(accentInt))
            }
            canvas.drawCircle(w * 0.18f, h * 0.18f, w * 0.42f, orbPaint1)
            val orbPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(42, android.graphics.Color.red(accentInt), android.graphics.Color.green(accentInt), android.graphics.Color.blue(accentInt))
            }
            canvas.drawCircle(w * 0.86f, h * 0.82f, w * 0.38f, orbPaint2)

            // 3. Main Frosted Glass Card Frame
            val pad = w * 0.08f
            val cardRect = RectF(pad, h * 0.08f, w - pad, h * 0.92f)
            val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = 0x55FFFFFF
            }
            canvas.drawRoundRect(cardRect, 56f, 56f, cardFill)
            canvas.drawRoundRect(cardRect, 56f, 56f, cardStroke)

            val contentLeft = cardRect.left + 64f
            val contentRight = cardRect.right - 64f
            val isStory = aspect == WrappedAspectRatio.STORY
            var curY = cardRect.top + (if (isStory) 120f else 92f)

            // Brand Header
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentInt
                textSize = if (isStory) 38f else 32f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                letterSpacing = 0.14f
            }
            canvas.drawText("MELOVISH WRAPPED", contentLeft, curY, brandPaint)

            curY += if (isStory) 72f else 54f
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = if (isStory) 72f else 56f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(stats.periodLabel, contentLeft, curY, titlePaint)

            curY += if (isStory) 54f else 42f
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB8FFFFFF.toInt()
                textSize = if (isStory) 34f else 28f
            }
            canvas.drawText(stats.listenerName, contentLeft, curY, subPaint)

            // Stat Tiles Helper
            fun drawStatBlock(label: String, value: String, sub: String, topY: Float, blockH: Float) {
                val rect = RectF(contentLeft, topY, contentRight, topY + blockH)
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1EFFFFFF }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = 0x38FFFFFF
                }
                canvas.drawRoundRect(rect, 34f, 34f, fill)
                canvas.drawRoundRect(rect, 34f, 34f, stroke)

                val lPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentInt
                    textSize = if (isStory) 28f else 24f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFFFFF.toInt()
                    textSize = if (isStory) 48f else 38f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xA8FFFFFF.toInt()
                    textSize = if (isStory) 28f else 23f
                }

                canvas.drawText(label, rect.left + 40f, rect.top + (if (isStory) 56f else 44f), lPaint)
                canvas.drawText(trimForCanvas(value, 24), rect.left + 40f, rect.top + (if (isStory) 120f else 92f), vPaint)
                if (sub.isNotBlank()) {
                    canvas.drawText(trimForCanvas(sub, 32), rect.left + 40f, rect.top + (if (isStory) 166f else 130f), sPaint)
                }
            }

            val blockH = if (isStory) 205f else 156f
            val blockGap = if (isStory) 34f else 22f
            curY += if (isStory) 76f else 44f

            drawStatBlock("TOP ARTIST", stats.topArtist, "${stats.topArtistPlays} plays", curY, blockH)
            curY += blockH + blockGap

            drawStatBlock("TOP TRACK", stats.topTrackTitle, "${stats.topTrackArtist} • ${stats.topTrackPlays} plays", curY, blockH)
            curY += blockH + blockGap

            drawStatBlock("LISTENING TIME", stats.totalHoursFormatted, "${stats.totalPlays} total plays • ${stats.favouriteCount} favourites", curY, blockH)
            curY += blockH + blockGap

            drawStatBlock("LISTENING STREAK", "${stats.streakDays} Day${if (stats.streakDays == 1) "" else "s"}", "Offline Hi-Res Audio on Melovish", curY, blockH)

            // Save to cacheDir/wrapped/
            val outDir = File(context.cacheDir, "wrapped")
            if (!outDir.exists()) outDir.mkdirs()
            val outFile = File(outDir, "melovish_wrapped_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
            }
            bmp.recycle()
            outFile
        }
    }

    private fun trimForCanvas(text: String, maxChars: Int): String {
        return if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "…"
    }

    private fun blendColor(base: Int, tint: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (android.graphics.Color.red(base) * inv + android.graphics.Color.red(tint) * ratio).roundToInt()
        val g = (android.graphics.Color.green(base) * inv + android.graphics.Color.green(tint) * ratio).roundToInt()
        val b = (android.graphics.Color.blue(base) * inv + android.graphics.Color.blue(tint) * ratio).roundToInt()
        return android.graphics.Color.rgb(r, g, b)
    }
}

@UnstableApi
@Composable
fun ListeningWrappedSheet(
    manager: MusicManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    var timeframe by remember { mutableStateOf(WrappedTimeframe.THIS_MONTH) }
    var aspect by remember { mutableStateOf(WrappedAspectRatio.STORY) }
    var isExporting by remember { mutableStateOf(false) }

    val stats = remember(timeframe, manager.libraryVersion, manager.historyVersion) {
        WrappedCardGenerator.computeStats(manager, timeframe)
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(manager.getCurrentDialogColor())
                .border(1.4.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Listening Wrapped", color = textColor, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text("✕", color = Color(0xFF64748B), fontSize = 18.sp, modifier = Modifier.bounceClick { dismissSheet() })
                }

                LiquidGlassSegmentedBar(
                    items = WrappedTimeframe.values().map { it.label },
                    selectedIndex = WrappedTimeframe.values().indexOf(timeframe),
                    onItemSelected = { timeframe = WrappedTimeframe.values()[it] },
                    manager = manager,
                    height = 40.dp,
                    cornerRadius = 20.dp
                )

                LiquidGlassSegmentedBar(
                    items = WrappedAspectRatio.values().map { it.label },
                    selectedIndex = WrappedAspectRatio.values().indexOf(aspect),
                    onItemSelected = { aspect = WrappedAspectRatio.values()[it] },
                    manager = manager,
                    height = 38.dp,
                    cornerRadius = 19.dp,
                    fontSize = 12.sp
                )

                // Live Frosted Wrapped Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (aspect == WrappedAspectRatio.STORY) 0.72f else 0.92f)
                        .aspectRatio(aspect.previewRatio)
                        .shadow(18.dp, RoundedCornerShape(24.dp), spotColor = accent.copy(alpha = 0.45f))
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0A0F1E), accent.copy(alpha = 0.35f), Color(0xFF060912))
                            )
                        )
                        .border(1.4.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(24.dp))
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("MELOVISH WRAPPED", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                            Text(stats.periodLabel, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                            Text(stats.listenerName, color = Color.White.copy(alpha = 0.72f), fontSize = 11.5.sp)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WrappedPreviewRow("TOP ARTIST", stats.topArtist, "${stats.topArtistPlays} plays", accent)
                            WrappedPreviewRow("TOP TRACK", stats.topTrackTitle, "${stats.topTrackPlays} plays", accent)
                            WrappedPreviewRow("LISTENING TIME", stats.totalHoursFormatted, "${stats.totalPlays} plays • ${stats.streakDays}d streak", accent)
                        }
                    }
                }

                Button(
                    onClick = {
                        if (isExporting) return@Button
                        manager.triggerHapticFeedback(true)
                        isExporting = true
                        scope.launch {
                            val res = WrappedCardGenerator.renderAndSharePng(context, stats, accent, aspect)
                            isExporting = false
                            res.onSuccess { file ->
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Melovish Wrapped"))
                            }.onFailure {
                                Toast.makeText(context, "Could not export Wrapped card", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isExporting,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(enabled = !isExporting)
                ) {
                    Text(
                        text = if (isExporting) "Rendering HD Card..." else "✨ Share Frosted PNG Card",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedPreviewRow(label: String, value: String, sub: String, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = accent, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = Color.White.copy(alpha = 0.72f), fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
