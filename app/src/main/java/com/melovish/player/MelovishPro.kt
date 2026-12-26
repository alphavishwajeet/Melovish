package com.melovish.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

// Hoisted shapes (shared across Part 1 & Part 2 — zero per-recomposition allocations)
private val ProSheetShapeTop28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val ProDialogShape24 = RoundedCornerShape(24.dp)
private val ProCardShape20 = RoundedCornerShape(20.dp)
private val ProCardShape18 = RoundedCornerShape(18.dp)
private val ProCardShape16 = RoundedCornerShape(16.dp)
private val ProCardShape14 = RoundedCornerShape(14.dp)
private val ProChipShape12 = RoundedCornerShape(12.dp)
private val ProPillShape10 = RoundedCornerShape(10.dp)
private val ProBadgeShape6 = RoundedCornerShape(6.dp)
private val ProHandleShape3 = RoundedCornerShape(3.dp)

// =========================================================================
// 📌 1. PER-DEVICE AUTO-EQ PROFILES (MASTER + MERGED AUTO-LEARN & PER-DEVICE TOGGLE)
// =========================================================================

enum class AutoEqDeviceCategory(val icon: String, val label: String) {
    PHONE("📱", "Phone Speaker"),
    BUDS("🎧", "Buds / Headphones"),
    SPEAKER("🔊", "Bluetooth Speaker"),
    WIRED("🔌", "Wired / USB Audio")
}

@Immutable
data class DeviceEqProfile(
    val deviceKey: String,
    val displayName: String,
    val category: AutoEqDeviceCategory,
    val isProfileEnabled: Boolean = true,
    val eqEnabled: Boolean = true,
    val useProEq: Boolean = false,
    val basicPreset: String = "Original",
    val proPreset: String = "Flat",
    val proPreampDb: Float = 0f,
    val bassBoostPercent: Int = 50,
    val virtualizerPercent: Int = 30
)

@UnstableApi
object PerDeviceEqManager {
    private const val PREFS_NAME = "melovish_auto_eq_v1"
    private const val KEY_MASTER_ENABLED = "master_enabled"
    private const val KEY_AUTO_LEARN = "auto_learn_enabled"
    private const val KEY_PROFILES_JSON = "device_profiles_json"
    private const val PHONE_SPEAKER_KEY = "builtin::phone_speaker"

    private val sanitizeDeviceKeyRegex = Regex("[^a-z0-9]+")

    private val speakerKeywords = listOf(
        "speaker", "soundbar", "boom", "jbl", "bose", "marshall",
        "stone", "srs-", "flip", "charge", "xtreme", "partybox",
        "car", "auto", "home", "echo", "nest", "soundcore", "tribit", "megaboom"
    )

    private val exceptionHandler = CoroutineExceptionHandler { _, t ->
        if (t !is CancellationException && BuildConfig.DEBUG) t.printStackTrace()
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private var prefs: SharedPreferences? = null
    private var initialized = false
    private var persistJob: Job? = null
    @Volatile private var isApplyingProfile = false
    @Volatile private var hasAppliedInitialDevice = false

    var isMasterEnabled by mutableStateOf(false)
        private set
    var isAutoLearnEnabled by mutableStateOf(false)
        private set
    var activeDeviceKey by mutableStateOf(PHONE_SPEAKER_KEY)
        private set
    var activeDeviceName by mutableStateOf("Phone Speaker")
        private set
    var activeDeviceCategory by mutableStateOf(AutoEqDeviceCategory.PHONE)
        private set

    val profiles = mutableStateListOf<DeviceEqProfile>()

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        isMasterEnabled = p.getBoolean(KEY_MASTER_ENABLED, false)
        isAutoLearnEnabled = isMasterEnabled
        loadProfilesFromPrefs(p)
        if (profiles.none { it.deviceKey == PHONE_SPEAKER_KEY }) {
            profiles.add(
                0,
                DeviceEqProfile(
                    deviceKey = PHONE_SPEAKER_KEY,
                    displayName = "Phone Speaker",
                    category = AutoEqDeviceCategory.PHONE,
                    isProfileEnabled = true,
                    eqEnabled = true,
                    useProEq = false,
                    basicPreset = "Flat",
                    proPreset = "Flat",
                    bassBoostPercent = 25,
                    virtualizerPercent = 15
                )
            )
            persistAsync()
        }
    }

    fun setMasterEnabled(context: Context, manager: MusicManager, enabled: Boolean) {
        init(context)
        isMasterEnabled = enabled
        isAutoLearnEnabled = enabled
        if (!enabled) {
            hasAppliedInitialDevice = false
        }
        persistAsync()
        if (enabled) {
            onAudioOutputChanged(context, manager, showToast = true, forceApply = true)
        }
    }

    fun setAutoLearnEnabled(context: Context, enabled: Boolean) {
        init(context)
        isAutoLearnEnabled = isMasterEnabled && enabled
        persistAsync()
    }

    fun detectCurrentActiveDevice(context: Context, manager: MusicManager): Triple<String, String, AutoEqDeviceCategory> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return Triple(PHONE_SPEAKER_KEY, "Phone Speaker", AutoEqDeviceCategory.PHONE)

        if (manager.effectiveAudioOutput == "Phone") {
            return Triple(PHONE_SPEAKER_KEY, "Phone Speaker", AutoEqDeviceCategory.PHONE)
        }

        val outputs = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } catch (_: Exception) {
            emptyArray()
        }

        // Priority: Bluetooth A2DP/BLE -> USB/Wired -> Phone Speaker
        val btDevice = outputs.firstOrNull { dev ->
            dev.isSink && (
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
                )
        }
        if (btDevice != null) {
            val rawName = btDevice.productName?.toString()?.trim().orEmpty()
            val friendly = rawName.ifBlank {
                if (manager.effectiveAudioOutput == "Speaker") "Bluetooth Speaker" else "Bluetooth Buds"
            }
            val low = friendly.lowercase(Locale.ENGLISH)
            val isSpeaker = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && btDevice.type == AudioDeviceInfo.TYPE_BLE_SPEAKER) ||
                speakerKeywords.any { low.contains(it) } ||
                manager.effectiveAudioOutput == "Speaker"
            val cat = if (isSpeaker) AutoEqDeviceCategory.SPEAKER else AutoEqDeviceCategory.BUDS
            val key = "bt::${sanitizeDeviceKeyRegex.replace(low, "_")}"
            return Triple(key, friendly, cat)
        }

        val wiredDevice = outputs.firstOrNull { dev ->
            dev.isSink && (
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    dev.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
                    dev.type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
                    dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && dev.type == AudioDeviceInfo.TYPE_USB_HEADSET)
                )
        }
        if (wiredDevice != null) {
            val rawName = wiredDevice.productName?.toString()?.trim().orEmpty()
            val friendly = if (rawName.isNotBlank() && !rawName.equals(Build.MODEL, ignoreCase = true)) {
                rawName
            } else {
                "Wired Headphones"
            }
            val key = "wired::${sanitizeDeviceKeyRegex.replace(friendly.lowercase(Locale.ENGLISH), "_")}"
            return Triple(key, friendly, AutoEqDeviceCategory.WIRED)
        }

        return Triple(PHONE_SPEAKER_KEY, "Phone Speaker", AutoEqDeviceCategory.PHONE)
    }

    /**
     * Call whenever audio routing or Bluetooth connection state changes in MusicManager.
     * Guards against redundant EQ re-applies on same-device track changes.
     */
    fun onAudioOutputChanged(
        context: Context,
        manager: MusicManager,
        showToast: Boolean = true,
        forceApply: Boolean = false
    ) {
        init(context)
        val previousKey = activeDeviceKey
        val (newKey, newName, newCategory) = detectCurrentActiveDevice(context, manager)
        val deviceChanged = previousKey != newKey

        // Merged Auto-Learn: save outgoing device's live EQ before switching away when Master is ON
        if (isMasterEnabled && deviceChanged && !isApplyingProfile) {
            learnCurrentSettingsIntoDevice(previousKey, manager)
        }

        activeDeviceKey = newKey
        activeDeviceName = newName
        activeDeviceCategory = newCategory

        // Auto-register any newly connected Bluetooth / Wired device
        val existingIdx = profiles.indexOfFirst { it.deviceKey == newKey }
        val profile = if (existingIdx == -1) {
            val created = snapshotCurrentEqAsProfile(
                deviceKey = newKey,
                displayName = newName,
                category = newCategory,
                isProfileEnabled = true
            )
            profiles.add(created)
            persistAsync()
            created
        } else {
            profiles[existingIdx]
        }

        val needsInitialApply = isMasterEnabled && !hasAppliedInitialDevice
        if (isMasterEnabled && (deviceChanged || forceApply || needsInitialApply)) {
            hasAppliedInitialDevice = true
            applyProfileToManager(
                context = context,
                manager = manager,
                profile = profile,
                showToast = showToast && (deviceChanged || forceApply)
            )
        }
    }

    /**
     * Call when the user manually adjusts EQ/Bass/Virtualizer so Smart Auto-Learn stays up to date.
     */
    fun notifyManualEqAdjusted(context: Context, manager: MusicManager) {
        init(context)
        if (!isMasterEnabled || isApplyingProfile) return
        learnCurrentSettingsIntoDevice(activeDeviceKey, manager)
    }

    private fun learnCurrentSettingsIntoDevice(deviceKey: String, manager: MusicManager) {
        val idx = profiles.indexOfFirst { it.deviceKey == deviceKey }
        if (idx == -1) return
        val existing = profiles[idx]
        val updated = existing.copy(
            isProfileEnabled = manager.isEqEnabled,
            eqEnabled = manager.isEqEnabled,
            useProEq = AudioEffectsManager.isProEqModeActive,
            basicPreset = manager.selectedEqPreset,
            proPreset = AudioEffectsManager.selectedProPreset,
            proPreampDb = AudioEffectsManager.proEqPreampDb,
            bassBoostPercent = manager.bassBoostPercent,
            virtualizerPercent = manager.virtualizerPercent
        )
        if (updated != existing) {
            profiles[idx] = updated
            persistAsync(debounced = true)
        }
    }

    fun snapshotCurrentEqAsProfile(
        deviceKey: String,
        displayName: String,
        category: AutoEqDeviceCategory,
        isProfileEnabled: Boolean = true
    ): DeviceEqProfile {
        val mgr = MusicManager.activeInstance
        return DeviceEqProfile(
            deviceKey = deviceKey,
            displayName = displayName,
            category = category,
            isProfileEnabled = isProfileEnabled,
            eqEnabled = isProfileEnabled,
            useProEq = AudioEffectsManager.isProEqModeActive,
            basicPreset = mgr?.selectedEqPreset ?: "Original",
            proPreset = AudioEffectsManager.selectedProPreset,
            proPreampDb = AudioEffectsManager.proEqPreampDb,
            bassBoostPercent = mgr?.bassBoostPercent ?: 50,
            virtualizerPercent = mgr?.virtualizerPercent ?: 30
        )
    }

    fun updateProfile(
        context: Context,
        manager: MusicManager,
        updated: DeviceEqProfile,
        applyIfActive: Boolean = true,
        debouncedPersist: Boolean = false
    ) {
        init(context)
        val normalized = updated.copy(eqEnabled = updated.isProfileEnabled)
        val idx = profiles.indexOfFirst { it.deviceKey == normalized.deviceKey }
        val previous = if (idx != -1) profiles[idx] else null
        if (idx != -1) {
            profiles[idx] = normalized
        } else {
            profiles.add(normalized)
        }
        persistAsync(debounced = debouncedPersist)

        if (applyIfActive && isMasterEnabled && normalized.deviceKey == activeDeviceKey) {
            val onlySingleSliderChanged = previous != null &&
                previous.isProfileEnabled == normalized.isProfileEnabled &&
                previous.useProEq == normalized.useProEq &&
                previous.basicPreset == normalized.basicPreset &&
                previous.proPreset == normalized.proPreset &&
                normalized.isProfileEnabled

            if (onlySingleSliderChanged && previous != null) {
                isApplyingProfile = true
                try {
                    if (previous.bassBoostPercent != normalized.bassBoostPercent) {
                        manager.setBassBoost(normalized.bassBoostPercent)
                    }
                    if (previous.virtualizerPercent != normalized.virtualizerPercent) {
                        manager.setVirtualizer(normalized.virtualizerPercent)
                    }
                    if (previous.proPreampDb != normalized.proPreampDb && normalized.useProEq) {
                        AudioEffectsManager.setProPreampDb(normalized.proPreampDb)
                    }
                } finally {
                    isApplyingProfile = false
                }
            } else {
                applyProfileToManager(context, manager, normalized, showToast = false)
            }
        }
    }

    fun addManualDeviceProfile(
        context: Context,
        displayName: String,
        category: AutoEqDeviceCategory
    ): DeviceEqProfile {
        init(context)
        val clean = displayName.trim().ifBlank { "Custom Audio Device" }
        val key = "custom::${sanitizeDeviceKeyRegex.replace(clean.lowercase(Locale.ENGLISH), "_")}_${System.currentTimeMillis() % 1000}"
        val profile = snapshotCurrentEqAsProfile(key, clean, category, isProfileEnabled = true)
        profiles.add(profile)
        persistAsync()
        return profile
    }

    fun deleteProfile(context: Context, deviceKey: String) {
        init(context)
        if (deviceKey == PHONE_SPEAKER_KEY) return
        profiles.removeAll { it.deviceKey == deviceKey }
        persistAsync()
    }

    fun applyProfileToManager(
        context: Context,
        manager: MusicManager,
        profile: DeviceEqProfile,
        showToast: Boolean
    ) {
        isApplyingProfile = true
        try {
            val shouldEnableEq = profile.isProfileEnabled
            manager.toggleEqualizer(shouldEnableEq)
            if (shouldEnableEq) {
                manager.setProEqModeActive(profile.useProEq)
                if (profile.useProEq) {
                    if (AudioEffectsManager.pro10BandPresets.containsKey(profile.proPreset)) {
                        AudioEffectsManager.applyPro10Preset(profile.proPreset)
                    }
                    AudioEffectsManager.setProPreampDb(profile.proPreampDb)
                } else {
                    if (manager.standardPresetCurves.containsKey(profile.basicPreset)) {
                        manager.applyEqPreset(profile.basicPreset)
                    }
                }
                manager.setBassBoost(profile.bassBoostPercent)
                manager.setVirtualizer(profile.virtualizerPercent)
            }
            if (showToast) {
                val presetName = if (!shouldEnableEq) "EQ Off"
                else if (profile.useProEq) "Pro • ${profile.proPreset}"
                else profile.basicPreset
                Toast.makeText(
                    context,
                    "${profile.category.icon} Auto-EQ: ${profile.displayName} ($presetName)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } finally {
            isApplyingProfile = false
        }
    }

    private fun persistAsync(debounced: Boolean = false) {
        val p = prefs ?: return
        val masterSnap = isMasterEnabled
        val learnSnap = isMasterEnabled
        val listSnap = profiles.toList()
        persistJob?.cancel()
        persistJob = ioScope.launch {
            if (debounced) delay(180L)
            val arr = serializeProfiles(listSnap)
            p.edit()
                .putBoolean(KEY_MASTER_ENABLED, masterSnap)
                .putBoolean(KEY_AUTO_LEARN, learnSnap)
                .putString(KEY_PROFILES_JSON, arr.toString())
                .apply()
        }
    }

    private fun serializeProfiles(list: List<DeviceEqProfile>): JSONArray {
        val arr = JSONArray()
        for (pr in list) {
            arr.put(
                JSONObject().apply {
                    put("key", pr.deviceKey)
                    put("name", pr.displayName)
                    put("cat", pr.category.name)
                    put("enabled", pr.isProfileEnabled)
                    put("eqEnabled", pr.isProfileEnabled)
                    put("useProEq", pr.useProEq)
                    put("basicPreset", pr.basicPreset)
                    put("proPreset", pr.proPreset)
                    put("preamp", pr.proPreampDb.toDouble())
                    put("bass", pr.bassBoostPercent)
                    put("virt", pr.virtualizerPercent)
                }
            )
        }
        return arr
    }

    private fun loadProfilesFromPrefs(p: SharedPreferences) {
        val raw = p.getString(KEY_PROFILES_JSON, null) ?: return
        try {
            val arr = JSONArray(raw)
            profiles.clear()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val cat = try {
                    AutoEqDeviceCategory.valueOf(o.optString("cat", AutoEqDeviceCategory.BUDS.name))
                } catch (_: Exception) {
                    AutoEqDeviceCategory.BUDS
                }
                val mergedEnabled = o.optBoolean("enabled", true) && o.optBoolean("eqEnabled", true)
                profiles.add(
                    DeviceEqProfile(
                        deviceKey = o.optString("key", ""),
                        displayName = o.optString("name", "Audio Device"),
                        category = cat,
                        isProfileEnabled = mergedEnabled,
                        eqEnabled = mergedEnabled,
                        useProEq = o.optBoolean("useProEq", false),
                        basicPreset = o.optString("basicPreset", "Original"),
                        proPreset = o.optString("proPreset", "Flat"),
                        proPreampDb = o.optDouble("preamp", 0.0).toFloat().coerceIn(-12f, 12f),
                        bassBoostPercent = o.optInt("bass", 50).coerceIn(0, 100),
                        virtualizerPercent = o.optInt("virt", 30).coerceIn(0, 100)
                    )
                )
            }
        } catch (_: Exception) {}
    }

    fun exportToJson(): JSONObject {
        return JSONObject().apply {
            put(KEY_MASTER_ENABLED, isMasterEnabled)
            put(KEY_AUTO_LEARN, isMasterEnabled)
            put(KEY_PROFILES_JSON, serializeProfiles(profiles.toList()))
        }
    }

    fun importFromJson(context: Context, obj: JSONObject) {
        init(context)
        isMasterEnabled = obj.optBoolean(KEY_MASTER_ENABLED, isMasterEnabled)
        isAutoLearnEnabled = isMasterEnabled
        val arr = obj.optJSONArray(KEY_PROFILES_JSON)
        if (arr != null && arr.length() > 0) {
            prefs?.edit()?.putString(KEY_PROFILES_JSON, arr.toString())?.apply()
            prefs?.let { loadProfilesFromPrefs(it) }
        }
        persistAsync()
    }
}

// =========================================================================
// 📌 PER-DEVICE AUTO-EQ FROSTED BOTTOM DIALOG (ZERO-JITTER SINGLE-STEP COLLAPSE)
// =========================================================================

@UnstableApi
@Composable
fun PerDeviceAutoEqSheet(
    manager: MusicManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    var expandedDeviceKey by remember { mutableStateOf<String?>(PerDeviceEqManager.activeDeviceKey) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var newDeviceName by remember { mutableStateOf("") }
    var newDeviceCategory by remember { mutableStateOf(AutoEqDeviceCategory.BUDS) }

    val innerBlurTracker = remember { ModalBlurTracker() }
    val basicPresets = remember { manager.standardPresetCurves.keys.toList() }
    val proPresets = remember { AudioEffectsManager.pro10BandPresets.keys.toList() }
    val eqModeLabels = remember { listOf("Basic 5-Band", "Pro Studio 10-Band") }
    val addCategoryLabels = remember { listOf("Buds", "Speaker", "Wired") }

    LaunchedEffect(Unit) {
        PerDeviceEqManager.init(context)
        PerDeviceEqManager.onAudioOutputChanged(context, manager, showToast = false)
        expandedDeviceKey = PerDeviceEqManager.activeDeviceKey
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ModalBlurHostBox(
            tracker = innerBlurTracker,
            hasFallbackModal = showAddDeviceDialog,
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedSheetContainer(
                manager = manager,
                onDismiss = { if (!showAddDeviceDialog) onDismiss() }
            ) { dismissSheet ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.86f)
                        .navigationBarsPadding()
                        .clip(ProSheetShapeTop28)
                        .background(manager.getCurrentDialogColor())
                        .border(1.3.dp, glassBorderBrush, ProSheetShapeTop28)
                        .padding(20.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 10.dp)
                                .width(42.dp)
                                .height(4.5.dp)
                                .clip(ProHandleShape3)
                                .background(Color(0xFF64748B).copy(alpha = 0.45f))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Per-Device Auto-EQ", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    text = "Connected: ${PerDeviceEqManager.activeDeviceCategory.icon} ${PerDeviceEqManager.activeDeviceName}",
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    newDeviceName = ""
                                    newDeviceCategory = AutoEqDeviceCategory.BUDS
                                    showAddDeviceDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = ProPillShape10,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp).pressScale()
                            ) {
                                Text("+ Add", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "auto_eq_master_card") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ProCardShape20)
                                        .background(cardBg)
                                        .border(
                                            width = 1.3.dp,
                                            brush = if (PerDeviceEqManager.isMasterEnabled) accentBorderBrush else glassBorderBrush,
                                            shape = ProCardShape20
                                        )
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("🎛️", fontSize = 22.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Auto-EQ Master Switch", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "Auto-apply & auto-learn saved EQ & Bass profiles when any audio device connects.",
                                                color = Color(0xFF64748B),
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = PerDeviceEqManager.isMasterEnabled,
                                        onCheckedChange = { enabled ->
                                            manager.triggerHapticFeedback(true)
                                            PerDeviceEqManager.setMasterEnabled(context, manager, enabled)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = accent
                                        )
                                    )
                                }
                            }

                            item(key = "auto_eq_devices_header") {
                                Text(
                                    text = "Audio Device Profiles (${PerDeviceEqManager.profiles.size})",
                                    color = textColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                                )
                            }

                            items(
                                items = PerDeviceEqManager.profiles,
                                key = { it.deviceKey }
                            ) { profile ->
                                val isActiveNow = profile.deviceKey == PerDeviceEqManager.activeDeviceKey
                                val isExpanded = expandedDeviceKey == profile.deviceKey
                                val effectiveActive = PerDeviceEqManager.isMasterEnabled && profile.isProfileEnabled

                                // No spacedBy() on outer Column: spacing lives inside AnimatedVisibility so collapse
                                // is one continuous motion down to 0dp with zero 90%-then-snap jump.
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ProCardShape18)
                                        .background(if (isActiveNow) accent.copy(alpha = 0.12f) else cardBg)
                                        .border(
                                            width = if (isActiveNow) 1.5.dp else 1.2.dp,
                                            brush = if (isActiveNow) accentBorderBrush else glassBorderBrush,
                                            shape = ProCardShape18
                                        )
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            expandedDeviceKey = if (isExpanded) null else profile.deviceKey
                                        }
                                        .padding(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(ProChipShape12)
                                                    .background(if (isActiveNow) accent.copy(alpha = 0.22f) else cardBg)
                                                    .border(1.dp, if (isActiveNow) accentBorderBrush else glassBorderBrush, ProChipShape12),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(profile.category.icon, fontSize = 19.sp)
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = profile.displayName,
                                                        color = textColor,
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (isActiveNow) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(ProBadgeShape6)
                                                                .background(accent)
                                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        ) {
                                                            Text("ACTIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                                        }
                                                    }
                                                }
                                                val summary = when {
                                                    !profile.isProfileEnabled -> "EQ Off • Original Audio"
                                                    profile.useProEq -> "Pro 10-Band • ${profile.proPreset} • Bass ${profile.bassBoostPercent}%"
                                                    else -> "Basic 5-Band • ${profile.basicPreset} • Bass ${profile.bassBoostPercent}%"
                                                }
                                                Text(
                                                    text = summary,
                                                    color = if (effectiveActive) accent else Color(0xFF64748B),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Switch(
                                            checked = profile.isProfileEnabled,
                                            onCheckedChange = { checked ->
                                                manager.triggerHapticFeedback(false)
                                                PerDeviceEqManager.updateProfile(
                                                    context = context,
                                                    manager = manager,
                                                    updated = profile.copy(isProfileEnabled = checked, eqEnabled = checked),
                                                    applyIfActive = true
                                                )
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = accent
                                            )
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = expandVertically(
                                            animationSpec = spring(dampingRatio = 1.0f, stiffness = 480f),
                                            expandFrom = Alignment.Top
                                        ) + fadeIn(tween(180, easing = FastOutSlowInEasing)),
                                        exit = shrinkVertically(
                                            animationSpec = tween(210, easing = FastOutSlowInEasing),
                                            shrinkTowards = Alignment.Top
                                        ) + fadeOut(tween(140, easing = FastOutSlowInEasing))
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (profile.isProfileEnabled) {
                                                LiquidGlassSegmentedBar(
                                                    items = eqModeLabels,
                                                    selectedIndex = if (profile.useProEq) 1 else 0,
                                                    onItemSelected = { idx ->
                                                        PerDeviceEqManager.updateProfile(context, manager, profile.copy(useProEq = idx == 1))
                                                    },
                                                    manager = manager,
                                                    height = 38.dp,
                                                    cornerRadius = 19.dp,
                                                    fontSize = 11.5.sp
                                                )

                                                val presetList = if (profile.useProEq) proPresets else basicPresets
                                                val selectedPreset = if (profile.useProEq) profile.proPreset else profile.basicPreset

                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(presetList, key = { "${profile.deviceKey}_$it" }) { preset ->
                                                        val isSel = selectedPreset == preset
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(ProPillShape10)
                                                                .background(if (isSel) accent else cardBg)
                                                                .border(
                                                                    1.1.dp,
                                                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                                                    ProPillShape10
                                                                )
                                                                .clickable {
                                                                    manager.triggerHapticFeedback(false)
                                                                    val updated = if (profile.useProEq) {
                                                                        profile.copy(proPreset = preset)
                                                                    } else {
                                                                        profile.copy(basicPreset = preset)
                                                                    }
                                                                    PerDeviceEqManager.updateProfile(context, manager, updated)
                                                                }
                                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                                        ) {
                                                            Text(preset, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }

                                                Column {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Bass Boost", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                                        Text("${profile.bassBoostPercent}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    MelovishPillSlider(
                                                        value = profile.bassBoostPercent.toFloat(),
                                                        valueRange = 0f..100f,
                                                        onValueChange = { v ->
                                                            val pct = v.roundToInt().coerceIn(0, 100)
                                                            if (pct != profile.bassBoostPercent) {
                                                                PerDeviceEqManager.updateProfile(
                                                                    context = context,
                                                                    manager = manager,
                                                                    updated = profile.copy(bassBoostPercent = pct),
                                                                    debouncedPersist = true
                                                                )
                                                            }
                                                        },
                                                        accent = accent,
                                                        isDark = isDark,
                                                        dotCount = 10
                                                    )
                                                }

                                                Column {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("3D Surround (Virtualizer)", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                                        Text("${profile.virtualizerPercent}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    MelovishPillSlider(
                                                        value = profile.virtualizerPercent.toFloat(),
                                                        valueRange = 0f..100f,
                                                        onValueChange = { v ->
                                                            val pct = v.roundToInt().coerceIn(0, 100)
                                                            if (pct != profile.virtualizerPercent) {
                                                                PerDeviceEqManager.updateProfile(
                                                                    context = context,
                                                                    manager = manager,
                                                                    updated = profile.copy(virtualizerPercent = pct),
                                                                    debouncedPersist = true
                                                                )
                                                            }
                                                        },
                                                        accent = accent,
                                                        isDark = isDark,
                                                        dotCount = 10
                                                    )
                                                }

                                                if (profile.useProEq) {
                                                    Column {
                                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                            Text("Pro Preamp Gain", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                                            Text(
                                                                String.format(Locale.US, "%+.1f dB", profile.proPreampDb),
                                                                color = accent,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                        MelovishPillSlider(
                                                            value = profile.proPreampDb,
                                                            valueRange = -12f..12f,
                                                            onValueChange = { v ->
                                                                val db = (v * 2f).roundToInt() / 2f
                                                                if (db != profile.proPreampDb) {
                                                                    PerDeviceEqManager.updateProfile(
                                                                        context = context,
                                                                        manager = manager,
                                                                        updated = profile.copy(proPreampDb = db),
                                                                        debouncedPersist = true
                                                                    )
                                                                }
                                                            },
                                                            accent = accent,
                                                            isDark = isDark,
                                                            dotCount = 8
                                                        )
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = {
                                                        manager.triggerHapticFeedback(true)
                                                        val snapped = PerDeviceEqManager.snapshotCurrentEqAsProfile(
                                                            deviceKey = profile.deviceKey,
                                                            displayName = profile.displayName,
                                                            category = profile.category,
                                                            isProfileEnabled = profile.isProfileEnabled
                                                        )
                                                        PerDeviceEqManager.updateProfile(context, manager, snapped, applyIfActive = false)
                                                        Toast.makeText(context, "Saved live EQ to ${profile.displayName}", Toast.LENGTH_SHORT).show()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                                    border = BorderStroke(1.1.dp, glassBorderBrush),
                                                    shape = ProPillShape10,
                                                    modifier = Modifier.weight(1f).height(40.dp).pressScale()
                                                ) {
                                                    Text("Save Live EQ", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }

                                                Button(
                                                    onClick = {
                                                        manager.triggerHapticFeedback(true)
                                                        PerDeviceEqManager.applyProfileToManager(context, manager, profile, showToast = true)
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                                    shape = ProPillShape10,
                                                    modifier = Modifier.weight(1f).height(40.dp).pressScale()
                                                ) {
                                                    Text("Apply Now", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }

                                                if (profile.deviceKey != "builtin::phone_speaker") {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(ProPillShape10)
                                                            .background(Color(0x1AEF4444))
                                                            .border(1.dp, Color(0x55EF4444), ProPillShape10)
                                                            .bounceClick {
                                                                manager.triggerHapticFeedback(true)
                                                                PerDeviceEqManager.deleteProfile(context, profile.deviceKey)
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text("🗑", fontSize = 15.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = dismissSheet,
                            modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                            border = BorderStroke(1.2.dp, glassBorderBrush),
                            shape = ProCardShape14
                        ) {
                            Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalModalBlurTracker provides innerBlurTracker) {
            if (showAddDeviceDialog) {
                AnimatedCenterDialog(manager = manager, onDismiss = { showAddDeviceDialog = false }) { dismissDialog ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.90f)
                            .clip(ProDialogShape24)
                            .background(manager.getCurrentDialogColor())
                            .border(1.3.dp, glassBorderBrush, ProDialogShape24)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Add Audio Device Profile", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                        OutlinedTextField(
                            value = newDeviceName,
                            onValueChange = { newDeviceName = it },
                            placeholder = { Text("e.g., boAt Buds, Car Audio...", color = Color(0xFF64748B)) },
                            singleLine = true,
                            shape = ProChipShape12,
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
                        LiquidGlassSegmentedBar(
                            items = addCategoryLabels,
                            selectedIndex = when (newDeviceCategory) {
                                AutoEqDeviceCategory.SPEAKER -> 1
                                AutoEqDeviceCategory.WIRED -> 2
                                else -> 0
                            },
                            onItemSelected = { idx ->
                                newDeviceCategory = when (idx) {
                                    1 -> AutoEqDeviceCategory.SPEAKER
                                    2 -> AutoEqDeviceCategory.WIRED
                                    else -> AutoEqDeviceCategory.BUDS
                                }
                            },
                            manager = manager,
                            height = 38.dp,
                            cornerRadius = 19.dp,
                            fontSize = 12.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = dismissDialog,
                                modifier = Modifier.weight(1f).height(44.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.2.dp, glassBorderBrush),
                                shape = ProChipShape12
                            ) {
                                Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    if (newDeviceName.isNotBlank()) {
                                        manager.triggerHapticFeedback(true)
                                        val added = PerDeviceEqManager.addManualDeviceProfile(context, newDeviceName, newDeviceCategory)
                                        expandedDeviceKey = added.deviceKey
                                        dismissDialog()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(44.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = ProChipShape12
                            ) {
                                Text("Add", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 2. EXPANDED LISTENING STATS (WEEKLY / MONTHLY / YEARLY / ALL-TIME + SHARE CARD)
// =========================================================================

enum class StatsTimePeriod(val label: String, val subtitle: String) {
    WEEKLY("Weekly", "Last 7 days"),
    MONTHLY("Monthly", "Last 30 days"),
    YEARLY("Yearly", "Last 12 months"),
    ALL_TIME("All-Time", "Complete listening journey")
}

@Immutable
data class StatsChartPoint(
    val label: String,
    val seconds: Long
)

@Immutable
data class ListeningStatsSummary(
    val period: StatsTimePeriod,
    val totalListeningSec: Long,
    val totalPlays: Int,
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val topSong: Song?,
    val topSongPlays: Int,
    val topArtistName: String?,
    val topArtistPlays: Int,
    val topArtistSampleSong: Song?,
    val topFolderName: String?,
    val topFolderPlays: Int,
    val chartPoints: ImmutableList<StatsChartPoint>
)

@UnstableApi
object MelovishExtendedStatsEngine {
    private const val PREFS_NAME = "melovish_extended_stats_v1"
    private const val KEY_DAILY_SEC = "ext_daily_sec_json"
    private const val KEY_MONTHLY_SEC = "ext_monthly_sec_json"
    private const val KEY_DAILY_PLAYS = "ext_daily_plays_json"

    private val dayFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    private val monthFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM", Locale.US) }
    private val shortDayFmt = ThreadLocal.withInitial { SimpleDateFormat("EEE", Locale.ENGLISH) }
    private val shortMonthFmt = ThreadLocal.withInitial { SimpleDateFormat("MMM", Locale.ENGLISH) }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t ->
        if (t !is CancellationException && BuildConfig.DEBUG) t.printStackTrace()
    })

    private var prefs: SharedPreferences? = null
    private var initialized = false
    private var persistJob: Job? = null
    private val dailySeconds = LinkedHashMap<String, Long>()
    private val monthlySeconds = LinkedHashMap<String, Long>()
    private val dailySongPlays = LinkedHashMap<String, MutableMap<Long, Int>>()
    private var dirtyTicks = 0

    // Cached current day/month keys to avoid allocating Date + formatting every 1-second tick
    private var cachedDayEndMs: Long = 0L
    private var cachedDayKey: String = ""
    private var cachedMonthKey: String = ""

    private fun ensureCurrentDateKeys(): Pair<String, String> {
        val nowMs = System.currentTimeMillis()
        if (nowMs >= cachedDayEndMs || cachedDayKey.isEmpty() || cachedMonthKey.isEmpty()) {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
            val nowDate = cal.time
            cachedDayKey = dayFmt.get()?.format(nowDate) ?: ""
            cachedMonthKey = monthFmt.get()?.format(nowDate) ?: ""
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cachedDayEndMs = cal.timeInMillis
        }
        return cachedDayKey to cachedMonthKey
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p

        parseLongMap(p.getString(KEY_DAILY_SEC, null), dailySeconds)
        parseLongMap(p.getString(KEY_MONTHLY_SEC, null), monthlySeconds)

        val rawPlays = p.getString(KEY_DAILY_PLAYS, null)
        if (!rawPlays.isNullOrBlank()) {
            try {
                val root = JSONObject(rawPlays)
                val days = root.keys()
                while (days.hasNext()) {
                    val dayKey = days.next()
                    val songObj = root.optJSONObject(dayKey) ?: continue
                    val inner = HashMap<Long, Int>()
                    val sKeys = songObj.keys()
                    while (sKeys.hasNext()) {
                        val sk = sKeys.next()
                        val sid = sk.toLongOrNull() ?: continue
                        inner[sid] = songObj.optInt(sk, 0).coerceAtLeast(0)
                    }
                    dailySongPlays[dayKey] = inner
                }
            } catch (_: Exception) {}
        }
    }

    private fun parseLongMap(raw: String?, target: MutableMap<String, Long>) {
        if (raw.isNullOrBlank()) return
        try {
            val obj = JSONObject(raw)
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                target[k] = obj.optLong(k, 0L).coerceAtLeast(0L)
            }
        } catch (_: Exception) {}
    }

    @Synchronized
    fun recordSecondTick(context: Context) {
        init(context)
        val (dKey, mKey) = ensureCurrentDateKeys()
        if (dKey.isEmpty() || mKey.isEmpty()) return

        dailySeconds[dKey] = (dailySeconds[dKey] ?: 0L) + 1L
        monthlySeconds[mKey] = (monthlySeconds[mKey] ?: 0L) + 1L
        dirtyTicks++

        if (dailySeconds.size > 400) {
            val oldest = dailySeconds.keys.sorted().take(dailySeconds.size - 370)
            oldest.forEach { dailySeconds.remove(it) }
        }
        if (dirtyTicks >= 15) {
            dirtyTicks = 0
            persistAsync()
        }
    }

    @Synchronized
    fun recordTrackPlay(context: Context, songId: Long) {
        init(context)
        val (dKey, _) = ensureCurrentDateKeys()
        if (dKey.isEmpty()) return
        val map = dailySongPlays.getOrPut(dKey) { HashMap() }
        map[songId] = (map[songId] ?: 0) + 1

        if (dailySongPlays.size > 400) {
            val oldest = dailySongPlays.keys.sorted().take(dailySongPlays.size - 370)
            oldest.forEach { dailySongPlays.remove(it) }
        }
        persistAsync()
    }

    @Synchronized
    fun flushNow() {
        if (dirtyTicks > 0) {
            dirtyTicks = 0
            persistAsync()
        }
    }

    // Must be called while holding the MelovishExtendedStatsEngine monitor
    private fun persistAsync() {
        val p = prefs ?: return
        val dSnap = HashMap(dailySeconds)
        val mSnap = HashMap(monthlySeconds)
        val playsSnap = HashMap<String, Map<Long, Int>>(dailySongPlays.size)
        dailySongPlays.forEach { (k, v) -> playsSnap[k] = HashMap(v) }

        persistJob?.cancel()
        persistJob = ioScope.launch {
            val dObj = JSONObject().apply { dSnap.forEach { (k, v) -> put(k, v) } }
            val mObj = JSONObject().apply { mSnap.forEach { (k, v) -> put(k, v) } }
            val playsObj = JSONObject().apply {
                playsSnap.forEach { (dayKey, map) ->
                    val inner = JSONObject()
                    map.forEach { (sid, cnt) -> inner.put(sid.toString(), cnt) }
                    put(dayKey, inner)
                }
            }
            p.edit()
                .putString(KEY_DAILY_SEC, dObj.toString())
                .putString(KEY_MONTHLY_SEC, mObj.toString())
                .putString(KEY_DAILY_PLAYS, playsObj.toString())
                .apply()
        }
    }

    suspend fun computeSummary(
        context: Context,
        period: StatsTimePeriod,
        allSongs: List<Song>,
        parsedArtists: List<ArtistItem>
    ): ListeningStatsSummary = withContext(Dispatchers.Default) {
        init(context)
        val df = dayFmt.get()!!
        val mf = monthFmt.get()!!
        val sdf = shortDayFmt.get()!!
        val smf = shortMonthFmt.get()!!

        val (dailySecSnap, monthlySecSnap, playsSnap) = synchronized(this@MelovishExtendedStatsEngine) {
            Triple(
                HashMap(dailySeconds),
                HashMap(monthlySeconds),
                dailySongPlays.mapValues { HashMap(it.value) }
            )
        }

        val songById = HashMap<Long, Song>(allSongs.size)
        for (s in allSongs) songById[s.id] = s

        val chart = ArrayList<StatsChartPoint>()
        var totalSec = 0L
        val periodSongPlays = HashMap<Long, Int>()

        when (period) {
            StatsTimePeriod.WEEKLY -> {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -6)
                for (i in 0 until 7) {
                    val dKey = df.format(cal.time)
                    val sec = dailySecSnap[dKey] ?: 0L
                    totalSec += sec
                    chart.add(StatsChartPoint(sdf.format(cal.time), sec))
                    playsSnap[dKey]?.forEach { (sid, cnt) ->
                        periodSongPlays[sid] = (periodSongPlays[sid] ?: 0) + cnt
                    }
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
                if (totalSec < ListeningStatsManager.weekListeningSec) {
                    totalSec = ListeningStatsManager.weekListeningSec
                }
            }

            StatsTimePeriod.MONTHLY -> {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -29)
                for (block in 0 until 6) {
                    var blockSec = 0L
                    val blockLabel = "W${block + 1}"
                    for (d in 0 until 5) {
                        val dKey = df.format(cal.time)
                        val sec = dailySecSnap[dKey] ?: 0L
                        blockSec += sec
                        totalSec += sec
                        playsSnap[dKey]?.forEach { (sid, cnt) ->
                            periodSongPlays[sid] = (periodSongPlays[sid] ?: 0) + cnt
                        }
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                    chart.add(StatsChartPoint(blockLabel, blockSec))
                }
                if (totalSec < ListeningStatsManager.weekListeningSec) {
                    totalSec = ListeningStatsManager.weekListeningSec
                }
            }

            StatsTimePeriod.YEARLY -> {
                val cal = Calendar.getInstance()
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, -11)
                val validMonthPrefixes = HashSet<String>(12)
                for (m in 0 until 12) {
                    val mKey = mf.format(cal.time)
                    validMonthPrefixes.add(mKey)
                    val sec = monthlySecSnap[mKey] ?: 0L
                    totalSec += sec
                    chart.add(StatsChartPoint(smf.format(cal.time), sec))
                    cal.add(Calendar.MONTH, 1)
                }
                playsSnap.forEach { (dKey, map) ->
                    if (dKey.length >= 7 && dKey.substring(0, 7) in validMonthPrefixes) {
                        map.forEach { (sid, cnt) ->
                            periodSongPlays[sid] = (periodSongPlays[sid] ?: 0) + cnt
                        }
                    }
                }
                if (totalSec < ListeningStatsManager.allTimeListeningSec) {
                    totalSec = ListeningStatsManager.allTimeListeningSec
                }
            }

            StatsTimePeriod.ALL_TIME -> {
                totalSec = ListeningStatsManager.allTimeListeningSec.coerceAtLeast(
                    monthlySecSnap.values.sum()
                )
                for (s in allSongs) {
                    if (s.playCount > 0) periodSongPlays[s.id] = s.playCount
                }
                val cal = Calendar.getInstance()
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, -5)
                for (m in 0 until 6) {
                    val mKey = mf.format(cal.time)
                    chart.add(StatsChartPoint(smf.format(cal.time), monthlySecSnap[mKey] ?: 0L))
                    cal.add(Calendar.MONTH, 1)
                }
            }
        }

        val effectivePlays = if (periodSongPlays.isNotEmpty()) {
            periodSongPlays
        } else {
            HashMap<Long, Int>().apply {
                allSongs.forEach { if (it.playCount > 0) put(it.id, it.playCount) }
            }
        }

        val totalPlays = effectivePlays.values.sum()

        val topTrackEntry = effectivePlays.entries
            .filter { songById.containsKey(it.key) }
            .maxByOrNull { it.value }
        val topSong = topTrackEntry?.let { songById[it.key] }
        val topSongPlays = topTrackEntry?.value ?: 0

        val artistScores = HashMap<String, Pair<Int, Song?>>()
        if (parsedArtists.isNotEmpty()) {
            for (art in parsedArtists) {
                if (art.name.equals("Unknown Artist", true) || art.name.equals("Others", true)) continue
                var sum = 0
                for (s in art.songs) sum += (effectivePlays[s.id] ?: 0)
                if (sum > 0) artistScores[art.name] = sum to art.songs.firstOrNull()
            }
        } else {
            effectivePlays.forEach { (sid, cnt) ->
                val s = songById[sid] ?: return@forEach
                val aName = s.artist.trim()
                if (aName.isNotBlank() && !aName.equals("Unknown Artist", true)) {
                    val prev = artistScores[aName]
                    artistScores[aName] = ((prev?.first ?: 0) + cnt) to (prev?.second ?: s)
                }
            }
        }
        val topArtist = artistScores.entries.maxByOrNull { it.value.first }

        val folderScores = HashMap<String, Int>()
        effectivePlays.forEach { (sid, cnt) ->
            val s = songById[sid] ?: return@forEach
            val f = s.folderName.ifBlank { "Music" }
            folderScores[f] = (folderScores[f] ?: 0) + cnt
        }
        val topFolder = folderScores.entries.maxByOrNull { it.value }

        ListeningStatsSummary(
            period = period,
            totalListeningSec = totalSec,
            totalPlays = totalPlays,
            currentStreakDays = ListeningStatsManager.currentStreakDays,
            bestStreakDays = ListeningStatsManager.bestStreakDays,
            topSong = topSong,
            topSongPlays = topSongPlays,
            topArtistName = topArtist?.key,
            topArtistPlays = topArtist?.value?.first ?: 0,
            topArtistSampleSong = topArtist?.value?.second,
            topFolderName = topFolder?.key,
            topFolderPlays = topFolder?.value ?: 0,
            chartPoints = chart.toImmutableList()
        )
    }

    suspend fun renderAndShareStatsCard(
        context: Context,
        summary: ListeningStatsSummary,
        profileName: String,
        accentArgb: Int,
        isDark: Boolean,
        topSongArt: Bitmap?
    ): Uri? = withContext(Dispatchers.IO) {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            val canvas = AndroidCanvas(bmp)

            val bgTop = if (isDark) 0xFF0A0F1E.toInt() else 0xFFF4F7FB.toInt()
            val bgBot = if (isDark) 0xFF03050B.toInt() else 0xFFE2E8F0.toInt()
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), bgTop, bgBot, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (accentArgb and 0x00FFFFFF) or 0x44000000
            }
            canvas.drawCircle(w * 0.18f, h * 0.16f, 340f, orbPaint)
            orbPaint.color = (accentArgb and 0x00FFFFFF) or 0x2E000000
            canvas.drawCircle(w * 0.86f, h * 0.80f, 380f, orbPaint)

            val cardRect = RectF(64f, 74f, w - 64f, h - 74f)
            val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) 0xCC0F172A.toInt() else 0xDDFFFFFF.toInt()
            }
            val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = if (isDark) 0x55FFFFFF else 0xAAFFFFFF.toInt()
            }
            canvas.drawRoundRect(cardRect, 56f, 56f, cardFill)
            canvas.drawRoundRect(cardRect, 56f, 56f, cardBorder)

            val primaryText = if (isDark) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt()
            val secondaryText = if (isDark) 0xFF94A3B8.toInt() else 0xFF475569.toInt()
            val subCardColor = if (isDark) 0x22FFFFFF else 0x100F172A

            val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentArgb
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val pBig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryText
                textSize = 78f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val pMed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryText
                textSize = 40f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondaryText
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }

            canvas.drawText("MELOVISH WRAPPED • ${summary.period.label.uppercase(Locale.ENGLISH)}", 118f, 166f, pTitle)
            canvas.drawText(profileName.take(26), 118f, 224f, pMed)

            val timeStr = ListeningStatsManager.formatDuration(summary.totalListeningSec)
            canvas.drawText(timeStr, 118f, 344f, pBig)
            canvas.drawText(
                "Total Listening Time  •  ${summary.totalPlays} Plays  •  🔥 ${summary.currentStreakDays}d Streak",
                118f,
                398f,
                pSub
            )

            val trackCard = RectF(112f, 450f, w - 112f, 670f)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = subCardColor }
            canvas.drawRoundRect(trackCard, 34f, 34f, subPaint)

            val artBox = RectF(142f, 480f, 302f, 640f)
            if (topSongArt != null && !topSongArt.isRecycled) {
                canvas.save()
                val clipPath = android.graphics.Path().apply { addRoundRect(artBox, 26f, 26f, android.graphics.Path.Direction.CW) }
                canvas.clipPath(clipPath)
                canvas.drawBitmap(topSongArt, null, artBox, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
            } else {
                val artFallback = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentArgb }
                canvas.drawRoundRect(artBox, 26f, 26f, artFallback)
            }

            canvas.drawText("TOP TRACK", 334f, 526f, pTitle)
            val topTitle = (summary.topSong?.title ?: "No tracks yet").let { if (it.length > 24) it.take(23) + "…" else it }
            canvas.drawText(topTitle, 334f, 582f, pMed)
            canvas.drawText(
                "${summary.topSong?.artist?.ifBlank { "Unknown Artist" } ?: "Melovish"} • ${summary.topSongPlays} plays",
                334f,
                630f,
                pSub
            )

            val leftMini = RectF(112f, 700f, (w / 2f) - 16f, 900f)
            val rightMini = RectF((w / 2f) + 16f, 700f, w - 112f, 900f)
            canvas.drawRoundRect(leftMini, 34f, 34f, subPaint)
            canvas.drawRoundRect(rightMini, 34f, 34f, subPaint)

            canvas.drawText("TOP ARTIST", 144f, 756f, pTitle)
            val artName = (summary.topArtistName ?: "—").let { if (it.length > 15) it.take(14) + "…" else it }
            canvas.drawText(artName, 144f, 814f, pMed)
            canvas.drawText("${summary.topArtistPlays} plays", 144f, 862f, pSub)

            canvas.drawText("TOP FOLDER", (w / 2f) + 48f, 756f, pTitle)
            val foldName = (summary.topFolderName ?: "—").let { if (it.length > 15) it.take(14) + "…" else it }
            canvas.drawText(foldName, (w / 2f) + 48f, 814f, pMed)
            canvas.drawText("${summary.topFolderPlays} plays", (w / 2f) + 48f, 862f, pSub)

            val chartBox = RectF(112f, 932f, w - 112f, 1170f)
            canvas.drawRoundRect(chartBox, 34f, 34f, subPaint)
            val points = summary.chartPoints
            if (points.isNotEmpty()) {
                val maxVal = (points.maxOfOrNull { it.seconds } ?: 1L).coerceAtLeast(1L)
                val barSlot = (chartBox.width() - 80f) / points.size.toFloat()
                val barW = (barSlot * 0.50f).coerceIn(22f, 64f)
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentArgb }
                val barLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = secondaryText
                    textSize = 24f
                    textAlign = Paint.Align.CENTER
                }
                points.forEachIndexed { idx, pt ->
                    val frac = (pt.seconds.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f)
                    val cx = chartBox.left + 40f + idx * barSlot + barSlot / 2f
                    val barH = frac * 140f
                    val r = RectF(cx - barW / 2f, chartBox.bottom - 54f - barH, cx + barW / 2f, chartBox.bottom - 54f)
                    canvas.drawRoundRect(r, 12f, 12f, barPaint)
                    canvas.drawText(pt.label, cx, chartBox.bottom - 18f, barLabelPaint)
                }
            }

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondaryText
                textSize = 26f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Listened offline with Melovish Music Player", w / 2f, h - 108f, footerPaint)

            val filename = "Melovish_Stats_${summary.period.label}_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Melovish")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.applicationContext.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    @Synchronized
    fun exportToJson(): JSONObject {
        val dObj = JSONObject().apply { dailySeconds.forEach { (k, v) -> put(k, v) } }
        val mObj = JSONObject().apply { monthlySeconds.forEach { (k, v) -> put(k, v) } }
        return JSONObject().apply {
            put(KEY_DAILY_SEC, dObj)
            put(KEY_MONTHLY_SEC, mObj)
        }
    }

    @Synchronized
    fun importFromJson(context: Context, obj: JSONObject) {
        init(context)
        obj.optJSONObject(KEY_DAILY_SEC)?.let { d ->
            val keys = d.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                dailySeconds[k] = d.optLong(k, 0L).coerceAtLeast(0L)
            }
        }
        obj.optJSONObject(KEY_MONTHLY_SEC)?.let { m ->
            val keys = m.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                monthlySeconds[k] = m.optLong(k, 0L).coerceAtLeast(0L)
            }
        }
        persistAsync()
    }
}

// =========================================================================
// 📌 LISTENING STATS FROSTED GLASS SUMMARY DIALOG (WEEKLY/MONTHLY/YEARLY/ALL)
// =========================================================================

@UnstableApi
@Composable
fun ListeningStatsSummaryDialog(
    manager: MusicManager,
    initialPeriod: StatsTimePeriod = StatsTimePeriod.WEEKLY,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    var selectedPeriod by remember { mutableStateOf(initialPeriod) }
    var isSharing by remember { mutableStateOf(false) }
    val periods = remember { StatsTimePeriod.values().toList() }
    val periodLabels = remember { periods.map { it.label } }

    // Capture baseline todayListeningSec once per (period, libraryVersion) so 1-second playback ticks
    // never re-trigger an expensive O(Songs + Artists + 365 days) summary recompute.
    val baselineTodaySec = remember(selectedPeriod, manager.libraryVersion) {
        ListeningStatsManager.todayListeningSec
    }
    val summary by produceState<ListeningStatsSummary?>(
        initialValue = null,
        selectedPeriod,
        manager.libraryVersion
    ) {
        val songsSnap = manager.allSongs.toList()
        val artistsSnap = manager.parsedArtistsList.toList()
        value = MelovishExtendedStatsEngine.computeSummary(
            context = context,
            period = selectedPeriod,
            allSongs = songsSnap,
            parsedArtists = artistsSnap
        )
    }

    val topSong = summary?.topSong
    var topSongArt by remember(topSong?.id) {
        mutableStateOf(topSong?.let { manager.getCachedAlbumArt(it.id) })
    }
    LaunchedEffect(topSong?.id) {
        if (topSong != null &&
            !manager.hasConfirmedNoAlbumArt(topSong.id) &&
            (topSongArt == null || topSongArt?.isRecycled == true)
        ) {
            topSongArt = manager.loadAlbumArtAsync(topSong)
        }
    }
    val safeTopArt = topSongArt?.takeIf { !it.isRecycled }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .clip(ProSheetShapeTop28)
                .background(manager.getCurrentDialogColor())
                .border(1.3.dp, glassBorderBrush, ProSheetShapeTop28)
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(ProHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Listening Summary", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Text(selectedPeriod.subtitle, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(ProChipShape12)
                            .background(Color(0x22F59E0B))
                            .border(1.dp, Color(0x66F59E0B), ProChipShape12)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "🔥 ${ListeningStatsManager.currentStreakDays}d Streak",
                            color = Color(0xFFF59E0B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LiquidGlassSegmentedBar(
                    items = periodLabels,
                    selectedIndex = periods.indexOf(selectedPeriod).coerceAtLeast(0),
                    onItemSelected = { idx -> selectedPeriod = periods[idx] },
                    manager = manager,
                    height = 40.dp,
                    cornerRadius = 20.dp,
                    fontSize = 11.5.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                val activeSummary = summary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (activeSummary == null) {
                        Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            Text("Calculating insights...", color = Color(0xFF64748B))
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiveTotalHoursTile(
                                baseSeconds = activeSummary.totalListeningSec,
                                baselineTodaySec = baselineTodaySec,
                                totalPlays = activeSummary.totalPlays,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                borderBrush = glassBorderBrush,
                                modifier = Modifier.weight(1f)
                            )
                            StatsHeroGlassTile(
                                title = "Best Streak",
                                value = "${activeSummary.bestStreakDays}d",
                                sub = "Active: ${activeSummary.currentStreakDays}d",
                                accent = Color(0xFFF59E0B),
                                textColor = textColor,
                                cardBg = cardBg,
                                borderBrush = glassBorderBrush,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (activeSummary.chartPoints.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ProCardShape18)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, ProCardShape18)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Listening Activity", color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                val pts = activeSummary.chartPoints
                                val maxSec = remember(pts) { (pts.maxOfOrNull { it.seconds } ?: 1L).coerceAtLeast(1L) }
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                        .drawWithCache {
                                            val barBrush = Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.45f)))
                                            val slotW = size.width / pts.size.toFloat()
                                            val barW = (slotW * 0.46f).coerceIn(8.dp.toPx(), 24.dp.toPx())
                                            val barCorner = CornerRadius(barW / 2f, barW / 2f)
                                            val maxH = size.height - 6.dp.toPx()
                                            onDrawBehind {
                                                for (idx in pts.indices) {
                                                    val frac = (pts[idx].seconds.toFloat() / maxSec.toFloat()).coerceIn(0.08f, 1f)
                                                    val barH = frac * maxH
                                                    val x = idx * slotW + (slotW - barW) / 2f
                                                    drawRoundRect(
                                                        brush = barBrush,
                                                        topLeft = Offset(x, size.height - barH),
                                                        size = Size(barW, barH),
                                                        cornerRadius = barCorner
                                                    )
                                                }
                                            }
                                        }
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                    pts.forEach { pt ->
                                        Text(pt.label, color = Color(0xFF64748B), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        if (activeSummary.topSong != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ProCardShape18)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, ProCardShape18)
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        manager.playSong(activeSummary.topSong, manager.getMostPlayedSongs().ifEmpty { listOf(activeSummary.topSong) }, "Top Tracks")
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(ProCardShape14)
                                        .background(Color(0xFF1E293B)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (safeTopArt != null) {
                                        Image(
                                            bitmap = safeTopArt.asImageBitmap(),
                                            contentDescription = activeSummary.topSong.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text("🎵", fontSize = 24.sp)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("TOP TRACK", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                    Text(
                                        text = activeSummary.topSong.title,
                                        color = textColor,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${activeSummary.topSong.artist.ifBlank { "Unknown Artist" }} • ${activeSummary.topSongPlays} plays",
                                        color = Color(0xFF64748B),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text("▶", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(ProCardShape18)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, ProCardShape18)
                                    .padding(14.dp)
                            ) {
                                Text("TOP ARTIST", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = activeSummary.topArtistName ?: "—",
                                    color = textColor,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeSummary.topArtistPlays} plays",
                                    color = Color(0xFF64748B),
                                    fontSize = 11.5.sp
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(ProCardShape18)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, ProCardShape18)
                                    .padding(14.dp)
                            ) {
                                Text("TOP FOLDER", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = activeSummary.topFolderName ?: "—",
                                    color = textColor,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeSummary.topFolderPlays} plays",
                                    color = Color(0xFF64748B),
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val activeSum = summary ?: return@Button
                            if (isSharing) return@Button
                            isSharing = true
                            manager.triggerHapticFeedback(true)
                            val liveDelta = (ListeningStatsManager.todayListeningSec - baselineTodaySec).coerceAtLeast(0L)
                            val shareSummary = activeSum.copy(totalListeningSec = activeSum.totalListeningSec + liveDelta)
                            scope.launch {
                                val uri = MelovishExtendedStatsEngine.renderAndShareStatsCard(
                                    context = context,
                                    summary = shareSummary,
                                    profileName = manager.profileName,
                                    accentArgb = accent.toArgb(),
                                    isDark = isDark,
                                    topSongArt = safeTopArt
                                )
                                isSharing = false
                                if (uri != null) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_TEXT, "My Melovish ${shareSummary.period.label} Listening Stats 🎵")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Melovish Stats Card"))
                                } else {
                                    Toast.makeText(context, "Could not render stats card", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isSharing && summary != null,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = ProCardShape14,
                        modifier = Modifier.weight(1.3f).height(48.dp).pressScale()
                    ) {
                        Text(
                            text = if (isSharing) "Rendering..." else "📤 Share Stats Card",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = dismissSheet,
                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                        border = BorderStroke(1.2.dp, glassBorderBrush),
                        shape = ProCardShape14,
                        modifier = Modifier.weight(0.7f).height(48.dp).pressScale()
                    ) {
                        Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Isolated leaf tile so 1-second listening ticks update ONLY this tile without recomputing stats
@UnstableApi
@Composable
private fun LiveTotalHoursTile(
    baseSeconds: Long,
    baselineTodaySec: Long,
    totalPlays: Int,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    borderBrush: Brush,
    modifier: Modifier = Modifier
) {
    val liveDelta = (ListeningStatsManager.todayListeningSec - baselineTodaySec).coerceAtLeast(0L)
    StatsHeroGlassTile(
        title = "Total Hours",
        value = ListeningStatsManager.formatDuration(baseSeconds + liveDelta),
        sub = "$totalPlays plays",
        accent = accent,
        textColor = textColor,
        cardBg = cardBg,
        borderBrush = borderBrush,
        modifier = modifier
    )
}

@Composable
private fun StatsHeroGlassTile(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    borderBrush: Brush,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(ProCardShape18)
            .background(cardBg)
            .border(1.2.dp, borderBrush, ProCardShape18)
            .padding(14.dp)
    ) {
        Text(title, color = Color(0xFF64748B), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Text(sub, color = textColor.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

// =========================================================================
// 📌 3. MULTI-QUEUE ENGINE (RENAME, + ADD SONGS/PLAYLISTS/FOLDERS, LOCK, LAST-6)
// =========================================================================

@Immutable
data class NamedQueueSlot(
    val id: String,
    val name: String,
    val songIds: ImmutableList<Long> = persistentListOf(),
    val currentSongId: Long? = null,
    val positionMs: Long = 0L,
    val sectionName: String = "Main",
    val isLocked: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class RecentQueueSnapshot(
    val id: String,
    val label: String,
    val songIds: ImmutableList<Long>,
    val currentSongId: Long?,
    val positionMs: Long,
    val savedAtMs: Long
)

@Immutable
data class QueueUndoBannerState(
    val replacedLabel: String,
    val snapshotId: String,
    val trackCount: Int,
    val wasProtectedByLock: Boolean = false
)

@UnstableApi
object MelovishMultiQueueManager {
    private const val PREFS_NAME = "melovish_multi_queue_v1"
    private const val KEY_QUEUES_JSON = "named_queues_json"
    private const val KEY_ACTIVE_ID = "active_queue_id"
    private const val KEY_RECENT_JSON = "recent_queues_json"
    const val MAIN_QUEUE_ID = "main_queue"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t ->
        if (t !is CancellationException && BuildConfig.DEBUG) t.printStackTrace()
    })
    private val switchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, t ->
        if (t !is CancellationException && BuildConfig.DEBUG) t.printStackTrace()
    })

    private var prefs: SharedPreferences? = null
    private var initialized = false
    private var undoHideJob: Job? = null
    private var activeSwitchJob: Job? = null
    private var persistJob: Job? = null
    @Volatile private var isInternalSwitch = false

    val queues = mutableStateListOf<NamedQueueSlot>()
    val recentQueues = mutableStateListOf<RecentQueueSnapshot>()

    var activeQueueId by mutableStateOf(MAIN_QUEUE_ID)
        private set
    var undoBannerState by mutableStateOf<QueueUndoBannerState?>(null)
        private set

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        activeQueueId = p.getString(KEY_ACTIVE_ID, MAIN_QUEUE_ID) ?: MAIN_QUEUE_ID
        loadFromPrefs(p)
        if (queues.none { it.id == MAIN_QUEUE_ID }) {
            queues.add(0, NamedQueueSlot(id = MAIN_QUEUE_ID, name = "Main"))
            persistAsync()
        }
        if (queues.none { it.id == activeQueueId }) {
            activeQueueId = MAIN_QUEUE_ID
        }
    }

    fun getActiveSlot(): NamedQueueSlot? = queues.find { it.id == activeQueueId } ?: queues.firstOrNull()

    fun onBeforeQueueReplaced(
        context: Context,
        manager: MusicManager,
        incomingQueue: List<Song>,
        incomingSection: String
    ) {
        init(context)
        if (isInternalSwitch) return

        val oldQueue = manager.playbackQueue.toList()
        val oldIds = oldQueue.map { it.id }
        val newIds = incomingQueue.map { it.id }
        val isDifferentQueue = oldIds.isNotEmpty() && (oldIds.size != newIds.size || oldIds != newIds)

        if (!isDifferentQueue) return

        val activeSlot = getActiveSlot()
        val oldSection = manager.currentSectionName.ifBlank { activeSlot?.name ?: "Previous Queue" }
        val oldSongId = manager.currentSong?.id
        val oldPos = manager.currentPosition.coerceAtLeast(0L)

        val snapshot = RecentQueueSnapshot(
            id = "rec_${System.currentTimeMillis()}",
            label = oldSection,
            songIds = oldIds.take(500).toImmutableList(),
            currentSongId = oldSongId,
            positionMs = oldPos,
            savedAtMs = System.currentTimeMillis()
        )
        pushRecentSnapshot(snapshot)

        val protectedByLock = activeSlot?.isLocked == true
        if (protectedByLock && activeSlot != null) {
            updateSlotData(
                slotId = activeSlot.id,
                songIds = oldIds.take(500).toImmutableList(),
                currentSongId = oldSongId,
                positionMs = oldPos,
                sectionName = oldSection
            )
            val unlockedTarget = queues.firstOrNull { it.id == MAIN_QUEUE_ID && !it.isLocked }
                ?: queues.firstOrNull { !it.isLocked }
                ?: createNewQueue(context, "Main 2")
            activeQueueId = unlockedTarget.id
            Toast.makeText(context, "🔒 ${activeSlot.name} locked — switched to ${unlockedTarget.name}", Toast.LENGTH_SHORT).show()
        }

        updateSlotData(
            slotId = activeQueueId,
            songIds = newIds.take(500).toImmutableList(),
            currentSongId = incomingQueue.firstOrNull()?.id,
            positionMs = 0L,
            sectionName = incomingSection
        )

        if (oldIds.size >= 2) {
            showUndoBanner(
                QueueUndoBannerState(
                    replacedLabel = if (protectedByLock) "${activeSlot?.name} locked • Switched" else oldSection,
                    snapshotId = snapshot.id,
                    trackCount = oldIds.size,
                    wasProtectedByLock = protectedByLock
                )
            )
        }
    }

    fun syncActiveQueueFromManager(context: Context, manager: MusicManager) {
        init(context)
        val liveIds = manager.playbackQueue.take(500).map { it.id }.toImmutableList()
        updateSlotData(
            slotId = activeQueueId,
            songIds = liveIds,
            currentSongId = manager.currentSong?.id,
            positionMs = manager.currentPosition.coerceAtLeast(0L),
            sectionName = manager.currentSectionName
        )
    }

    private fun updateSlotData(
        slotId: String,
        songIds: ImmutableList<Long>,
        currentSongId: Long?,
        positionMs: Long,
        sectionName: String
    ) {
        val idx = queues.indexOfFirst { it.id == slotId }
        if (idx != -1) {
            queues[idx] = queues[idx].copy(
                songIds = songIds,
                currentSongId = currentSongId,
                positionMs = positionMs,
                sectionName = sectionName,
                updatedAtMs = System.currentTimeMillis()
            )
            persistAsync(debounced = true)
        }
    }

    private fun pushRecentSnapshot(snapshot: RecentQueueSnapshot) {
        if (snapshot.songIds.isEmpty()) return
        recentQueues.removeAll { it.songIds == snapshot.songIds }
        recentQueues.add(0, snapshot)
        while (recentQueues.size > 6) {
            recentQueues.removeAt(recentQueues.lastIndex)
        }
        persistAsync(debounced = true)
    }

    private fun showUndoBanner(banner: QueueUndoBannerState) {
        undoBannerState = banner
        undoHideJob?.cancel()
        undoHideJob = ioScope.launch {
            delay(4200L)
            withContext(Dispatchers.Main.immediate) {
                if (undoBannerState?.snapshotId == banner.snapshotId) {
                    undoBannerState = null
                }
            }
        }
    }

    fun dismissUndoBanner() {
        undoHideJob?.cancel()
        undoBannerState = null
    }

    fun createNewQueue(
        context: Context,
        name: String,
        seedSongs: List<Song> = emptyList()
    ): NamedQueueSlot {
        init(context)
        val cleanName = name.trim().ifBlank { "Queue ${queues.size + 1}" }
        val slot = NamedQueueSlot(
            id = "q_${System.currentTimeMillis()}",
            name = cleanName,
            songIds = seedSongs.take(500).map { it.id }.toImmutableList(),
            currentSongId = seedSongs.firstOrNull()?.id,
            positionMs = 0L,
            sectionName = cleanName,
            isLocked = false
        )
        queues.add(slot)
        persistAsync()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
        return slot
    }

    fun renameQueue(context: Context, manager: MusicManager, slotId: String, newName: String): Boolean {
        init(context)
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        val idx = queues.indexOfFirst { it.id == slotId }
        if (idx == -1) return false
        queues[idx] = queues[idx].copy(
            name = clean,
            sectionName = clean,
            updatedAtMs = System.currentTimeMillis()
        )
        if (activeQueueId == slotId) {
            manager.currentSectionName = clean
        }
        persistAsync()
        MelovishWidgetStore.syncFromManager(context, manager)
        return true
    }

    fun addSongsToQueueSlot(
        context: Context,
        manager: MusicManager,
        slotId: String,
        songs: List<Song>
    ): Int {
        init(context)
        if (songs.isEmpty()) return 0
        val idx = queues.indexOfFirst { it.id == slotId }
        if (idx == -1) return 0
        val slot = queues[idx]

        val existingSet = if (slotId == activeQueueId && manager.playbackQueue.isNotEmpty()) {
            manager.playbackQueue.map { it.id }.toHashSet()
        } else {
            slot.songIds.toHashSet()
        }

        val toAdd = songs.filter { existingSet.add(it.id) }
        if (toAdd.isEmpty()) return 0

        if (slotId == activeQueueId && manager.playbackQueue.isNotEmpty()) {
            manager.addSongsToQueue(toAdd)
            return toAdd.size
        }

        val mergedIds = (slot.songIds + toAdd.map { it.id }).distinct().take(500).toImmutableList()
        queues[idx] = slot.copy(
            songIds = mergedIds,
            currentSongId = slot.currentSongId ?: mergedIds.firstOrNull(),
            updatedAtMs = System.currentTimeMillis()
        )
        persistAsync()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
        return toAdd.size
    }

    fun removeSongFromQueueSlot(
        context: Context,
        manager: MusicManager,
        slotId: String,
        songId: Long
    ): Boolean {
        init(context)
        val idx = queues.indexOfFirst { it.id == slotId }
        if (idx == -1) return false

        if (slotId == activeQueueId && manager.playbackQueue.isNotEmpty()) {
            val qIdx = manager.playbackQueue.indexOfFirst { it.id == songId }
            if (qIdx != -1) {
                if (manager.currentSong?.id == songId) {
                    Toast.makeText(context, "Currently playing track cannot be removed", Toast.LENGTH_SHORT).show()
                    return false
                }
                return manager.removeQueueItem(qIdx) != null
            }
        }

        val slot = queues[idx]
        if (songId !in slot.songIds) return false
        val updatedIds = slot.songIds.filter { it != songId }.toImmutableList()
        queues[idx] = slot.copy(
            songIds = updatedIds,
            currentSongId = if (slot.currentSongId == songId) updatedIds.firstOrNull() else slot.currentSongId,
            positionMs = if (slot.currentSongId == songId) 0L else slot.positionMs,
            updatedAtMs = System.currentTimeMillis()
        )
        persistAsync()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
        return true
    }

    fun toggleLockQueue(context: Context, slotId: String) {
        init(context)
        val idx = queues.indexOfFirst { it.id == slotId }
        if (idx != -1) {
            queues[idx] = queues[idx].copy(isLocked = !queues[idx].isLocked)
            persistAsync()
        }
    }

    fun deleteQueue(context: Context, slotId: String) {
        init(context)
        if (slotId == MAIN_QUEUE_ID) return
        queues.removeAll { it.id == slotId }
        if (activeQueueId == slotId) {
            activeQueueId = MAIN_QUEUE_ID
        }
        persistAsync()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }

    fun playSpecificSongInQueueSmooth(
        context: Context,
        manager: MusicManager,
        slotId: String,
        targetSongId: Long,
        delayMs: Long = 175L,
        onReadyOnMain: () -> Unit = {}
    ) {
        init(context)
        val target = queues.find { it.id == slotId } ?: return
        val appContext = context.applicationContext

        if (slotId != activeQueueId) {
            syncActiveQueueFromManager(appContext, manager)
        }
        val resolvedSongs = if (slotId == activeQueueId && manager.playbackQueue.isNotEmpty()) {
            manager.playbackQueue.toList()
        } else {
            target.songIds.mapNotNull { manager.getSongById(it) }
        }

        activeSwitchJob?.cancel()
        activeSwitchJob = switchScope.launch {
            if (delayMs > 0L) delay(delayMs)

            withContext(Dispatchers.Main.immediate) {
                activeQueueId = target.id
                persistAsync()
                if (resolvedSongs.isEmpty()) return@withContext

                val chosenSong = resolvedSongs.find { it.id == targetSongId } ?: resolvedSongs.first()
                onReadyOnMain()
                isInternalSwitch = true
                try {
                    manager.playSong(
                        song = chosenSong,
                        queue = resolvedSongs,
                        section = target.sectionName.ifBlank { target.name },
                        initialPositionMs = 0L,
                        preserveShuffleState = false,
                        isAlreadyShuffled = true
                    )
                    updateSlotData(
                        slotId = target.id,
                        songIds = resolvedSongs.map { it.id }.toImmutableList(),
                        currentSongId = chosenSong.id,
                        positionMs = 0L,
                        sectionName = target.sectionName.ifBlank { target.name }
                    )
                } finally {
                    isInternalSwitch = false
                }
            }
        }
    }

    fun switchToQueueSmooth(
        context: Context,
        manager: MusicManager,
        slotId: String,
        delayMs: Long = 175L,
        onReadyOnMain: () -> Unit = {}
    ) {
        init(context)
        val target = queues.find { it.id == slotId } ?: return
        val appContext = context.applicationContext

        syncActiveQueueFromManager(appContext, manager)
        val resolvedSongs = target.songIds.mapNotNull { manager.getSongById(it) }

        activeSwitchJob?.cancel()
        activeSwitchJob = switchScope.launch {
            if (delayMs > 0L) delay(delayMs)

            withContext(Dispatchers.Main.immediate) {
                activeQueueId = target.id
                persistAsync()

                if (resolvedSongs.isEmpty()) {
                    Toast.makeText(appContext, "Switched to empty queue \"${target.name}\" — tap + Add", Toast.LENGTH_SHORT).show()
                    return@withContext
                }

                val resumeSong = resolvedSongs.find { it.id == target.currentSongId } ?: resolvedSongs.first()
                val resumePos = target.positionMs.coerceIn(0L, (resumeSong.duration - 1000L).coerceAtLeast(0L))

                onReadyOnMain()
                isInternalSwitch = true
                try {
                    manager.playSong(
                        song = resumeSong,
                        queue = resolvedSongs,
                        section = target.sectionName.ifBlank { target.name },
                        initialPositionMs = resumePos,
                        preserveShuffleState = false,
                        isAlreadyShuffled = true
                    )
                } finally {
                    isInternalSwitch = false
                }
            }
        }
    }

    fun switchToQueue(context: Context, manager: MusicManager, slotId: String): Boolean {
        init(context)
        if (queues.none { it.id == slotId }) return false
        switchToQueueSmooth(context, manager, slotId, delayMs = 0L)
        return true
    }

    fun resumeActiveQueueSmooth(
        context: Context,
        manager: MusicManager,
        delayMs: Long = 175L,
        onReadyOnMain: () -> Unit = {}
    ) {
        init(context)
        val activeSlot = getActiveSlot()
        val hasCurrentSong = manager.currentSong != null
        val resolvedSongs = if (!hasCurrentSong && activeSlot != null && activeSlot.songIds.isNotEmpty()) {
            activeSlot.songIds.mapNotNull { manager.getSongById(it) }
        } else {
            emptyList()
        }

        activeSwitchJob?.cancel()
        activeSwitchJob = switchScope.launch {
            if (delayMs > 0L) delay(delayMs)

            withContext(Dispatchers.Main.immediate) {
                onReadyOnMain()
                if (manager.currentSong != null) {
                    if (!manager.isPlaying) {
                        manager.togglePlayPause()
                    }
                } else if (resolvedSongs.isNotEmpty() && activeSlot != null) {
                    val resumeSong = resolvedSongs.find { it.id == activeSlot.currentSongId } ?: resolvedSongs.first()
                    val resumePos = activeSlot.positionMs.coerceIn(0L, (resumeSong.duration - 1000L).coerceAtLeast(0L))
                    isInternalSwitch = true
                    try {
                        manager.playSong(
                            song = resumeSong,
                            queue = resolvedSongs,
                            section = activeSlot.sectionName.ifBlank { activeSlot.name },
                            initialPositionMs = resumePos,
                            preserveShuffleState = false,
                            isAlreadyShuffled = true
                        )
                    } finally {
                        isInternalSwitch = false
                    }
                } else {
                    manager.resumeLastPlayed()
                }
            }
        }
    }

    fun restoreRecentQueueSmooth(
        context: Context,
        manager: MusicManager,
        snapshotId: String,
        delayMs: Long = 175L,
        onReadyOnMain: () -> Unit = {}
    ) {
        init(context)
        val snap = recentQueues.find { it.id == snapshotId } ?: return
        val appContext = context.applicationContext
        dismissUndoBanner()

        val resolvedSongs = snap.songIds.mapNotNull { manager.getSongById(it) }
        val currentLiveSnap = manager.playbackQueue.toList()
        val currentLiveSection = manager.currentSectionName.ifBlank { "Previous Queue" }
        val currentLiveSongId = manager.currentSong?.id
        val currentLivePos = manager.currentPosition.coerceAtLeast(0L)

        activeSwitchJob?.cancel()
        activeSwitchJob = switchScope.launch {
            if (delayMs > 0L) delay(delayMs)

            withContext(Dispatchers.Main.immediate) {
                if (resolvedSongs.isEmpty()) {
                    Toast.makeText(appContext, "Tracks from this queue are no longer available", Toast.LENGTH_SHORT).show()
                    return@withContext
                }

                if (currentLiveSnap.isNotEmpty() && currentLiveSnap.map { it.id } != snap.songIds) {
                    pushRecentSnapshot(
                        RecentQueueSnapshot(
                            id = "rec_${System.currentTimeMillis()}",
                            label = currentLiveSection,
                            songIds = currentLiveSnap.take(500).map { it.id }.toImmutableList(),
                            currentSongId = currentLiveSongId,
                            positionMs = currentLivePos,
                            savedAtMs = System.currentTimeMillis()
                        )
                    )
                }

                val resumeSong = resolvedSongs.find { it.id == snap.currentSongId } ?: resolvedSongs.first()
                val resumePos = snap.positionMs.coerceIn(0L, (resumeSong.duration - 1000L).coerceAtLeast(0L))

                onReadyOnMain()
                isInternalSwitch = true
                try {
                    manager.playSong(
                        song = resumeSong,
                        queue = resolvedSongs,
                        section = snap.label,
                        initialPositionMs = resumePos,
                        preserveShuffleState = false,
                        isAlreadyShuffled = true
                    )
                    updateSlotData(
                        slotId = activeQueueId,
                        songIds = resolvedSongs.map { it.id }.toImmutableList(),
                        currentSongId = resumeSong.id,
                        positionMs = resumePos,
                        sectionName = snap.label
                    )
                } finally {
                    isInternalSwitch = false
                }
            }
        }
    }

    fun restoreRecentQueue(context: Context, manager: MusicManager, snapshotId: String): Boolean {
        init(context)
        if (recentQueues.none { it.id == snapshotId }) return false
        restoreRecentQueueSmooth(context, manager, snapshotId, delayMs = 0L)
        return true
    }

    private fun persistAsync(debounced: Boolean = false) {
        val p = prefs ?: return
        val qSnap = queues.toList()
        val rSnap = recentQueues.toList()
        val activeSnap = activeQueueId
        persistJob?.cancel()
        persistJob = ioScope.launch {
            if (debounced) delay(160L)
            p.edit()
                .putString(KEY_ACTIVE_ID, activeSnap)
                .putString(KEY_QUEUES_JSON, serializeQueues(qSnap).toString())
                .putString(KEY_RECENT_JSON, serializeRecent(rSnap).toString())
                .apply()
        }
    }

    private fun serializeQueues(list: List<NamedQueueSlot>): JSONArray {
        val arr = JSONArray()
        for (q in list) {
            arr.put(
                JSONObject().apply {
                    put("id", q.id)
                    put("name", q.name)
                    put("ids", JSONArray().apply { q.songIds.forEach { put(it) } })
                    put("curId", q.currentSongId ?: -1L)
                    put("pos", q.positionMs)
                    put("sec", q.sectionName)
                    put("locked", q.isLocked)
                    put("ts", q.updatedAtMs)
                }
            )
        }
        return arr
    }

    private fun serializeRecent(list: List<RecentQueueSnapshot>): JSONArray {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("label", r.label)
                    put("ids", JSONArray().apply { r.songIds.forEach { put(it) } })
                    put("curId", r.currentSongId ?: -1L)
                    put("pos", r.positionMs)
                    put("ts", r.savedAtMs)
                }
            )
        }
        return arr
    }

    private fun loadFromPrefs(p: SharedPreferences) {
        val rawQ = p.getString(KEY_QUEUES_JSON, null)
        if (!rawQ.isNullOrBlank()) {
            try {
                val arr = JSONArray(rawQ)
                queues.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val idArr = o.optJSONArray("ids")
                    val ids = ArrayList<Long>()
                    if (idArr != null) {
                        for (j in 0 until idArr.length()) ids.add(idArr.optLong(j))
                    }
                    val curId = o.optLong("curId", -1L).takeIf { it > 0L }
                    queues.add(
                        NamedQueueSlot(
                            id = o.optString("id", "q_$i"),
                            name = o.optString("name", "Queue ${i + 1}"),
                            songIds = ids.toImmutableList(),
                            currentSongId = curId,
                            positionMs = o.optLong("pos", 0L),
                            sectionName = o.optString("sec", "Main"),
                            isLocked = o.optBoolean("locked", false),
                            updatedAtMs = o.optLong("ts", System.currentTimeMillis())
                        )
                    )
                }
            } catch (_: Exception) {}
        }

        val rawR = p.getString(KEY_RECENT_JSON, null)
        if (!rawR.isNullOrBlank()) {
            try {
                val arr = JSONArray(rawR)
                recentQueues.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val idArr = o.optJSONArray("ids")
                    val ids = ArrayList<Long>()
                    if (idArr != null) {
                        for (j in 0 until idArr.length()) ids.add(idArr.optLong(j))
                    }
                    val curId = o.optLong("curId", -1L).takeIf { it > 0L }
                    if (ids.isNotEmpty()) {
                        recentQueues.add(
                            RecentQueueSnapshot(
                                id = o.optString("id", "rec_$i"),
                                label = o.optString("label", "Recent Queue"),
                                songIds = ids.toImmutableList(),
                                currentSongId = curId,
                                positionMs = o.optLong("pos", 0L),
                                savedAtMs = o.optLong("ts", System.currentTimeMillis())
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun exportToJson(): JSONObject {
        return JSONObject().apply {
            put(KEY_ACTIVE_ID, activeQueueId)
            put(KEY_QUEUES_JSON, serializeQueues(queues.toList()))
            put(KEY_RECENT_JSON, serializeRecent(recentQueues.toList()))
        }
    }

    fun importFromJson(context: Context, obj: JSONObject) {
        init(context)
        val p = prefs ?: return
        val editor = p.edit()
        editor.putString(KEY_ACTIVE_ID, obj.optString(KEY_ACTIVE_ID, MAIN_QUEUE_ID))
        obj.optJSONArray(KEY_QUEUES_JSON)?.let { editor.putString(KEY_QUEUES_JSON, it.toString()) }
        obj.optJSONArray(KEY_RECENT_JSON)?.let { editor.putString(KEY_RECENT_JSON, it.toString()) }
        editor.apply()
        loadFromPrefs(p)
        activeQueueId = obj.optString(KEY_ACTIVE_ID, MAIN_QUEUE_ID)
    }
}

private fun formatRelativeAgo(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86400L}d ago"
    }
}

// =========================================================================
// 📌 COMPACT MULTI-QUEUE SWITCHER BAR (EMBEDDED AT TOP OF QueueSheet)
// =========================================================================

@UnstableApi
@Composable
fun MultiQueueSwitcherBar(
    manager: MusicManager,
    accent: Color,
    onOpenQuickQueues: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    LaunchedEffect(Unit) {
        MelovishMultiQueueManager.init(context)
    }

    LazyRow(
        modifier = modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(MelovishMultiQueueManager.queues, key = { it.id }) { slot ->
            val isActive = slot.id == MelovishMultiQueueManager.activeQueueId
            val count = if (isActive) manager.playbackQueue.size else slot.songIds.size
            Row(
                modifier = Modifier
                    .clip(ProCardShape14)
                    .background(if (isActive) accent else cardBg)
                    .border(1.1.dp, if (isActive) accentBorderBrush else glassBorderBrush, ProCardShape14)
                    .pressScale()
                    .clickable {
                        manager.triggerHapticFeedback(false)
                        if (isActive) {
                            MelovishMultiQueueManager.toggleLockQueue(context, slot.id)
                            val nowLocked = MelovishMultiQueueManager.queues.find { it.id == slot.id }?.isLocked == true
                            Toast.makeText(
                                context,
                                if (nowLocked) "🔒 \"${slot.name}\" locked against accidental overwrite" else "🔓 \"${slot.name}\" unlocked",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            MelovishMultiQueueManager.switchToQueueSmooth(context, manager, slot.id, delayMs = 0L)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (slot.isLocked) {
                    Text("🔒", fontSize = 11.sp)
                }
                Text(
                    text = slot.name,
                    color = if (isActive) Color.White else textColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Text(
                    text = "($count)",
                    color = if (isActive) Color.White.copy(alpha = 0.85f) else Color(0xFF64748B),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item(key = "mq_manage_recent_pill") {
            Row(
                modifier = Modifier
                    .clip(ProCardShape14)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.1.dp, accent.copy(alpha = 0.55f), ProCardShape14)
                    .pressScale()
                    .clickable {
                        manager.triggerHapticFeedback(false)
                        onOpenQuickQueues()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val recCount = MelovishMultiQueueManager.recentQueues.size
                Text(
                    text = if (recCount > 0) "+ New • 🕒 $recCount" else "+ New",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

// =========================================================================
// 📌 GLOBAL QUICK QUEUES SHEET (ZERO-JITTER COLLAPSE + RENAME + ADD CONTENT)
// =========================================================================

@UnstableApi
@Composable
fun QuickQueuesGlobalSheet(
    manager: MusicManager,
    isPlayerSurfaceVisible: Boolean = true,
    onRestoreMiniPlayer: () -> Unit = {},
    onOpenFullPlayer: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    var isCreating by remember { mutableStateOf(false) }
    var newQueueName by remember { mutableStateOf("") }
    var seedWithCurrent by remember { mutableStateOf(false) }
    var isActionPending by remember { mutableStateOf(false) }

    var expandedQueueSlotId by remember { mutableStateOf<String?>(null) }
    var renamingSlot by remember { mutableStateOf<NamedQueueSlot?>(null) }
    var addContentSlotId by remember { mutableStateOf<String?>(null) }

    val innerBlurTracker = remember { ModalBlurTracker() }

    LaunchedEffect(Unit) {
        MelovishMultiQueueManager.init(context)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ModalBlurHostBox(
            tracker = innerBlurTracker,
            hasFallbackModal = renamingSlot != null || addContentSlotId != null,
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedSheetContainer(
                manager = manager,
                onDismiss = {
                    if (renamingSlot == null && addContentSlotId == null) onDismiss()
                }
            ) { dismissSheet ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.84f)
                        .imePadding()
                        .navigationBarsPadding()
                        .clip(ProSheetShapeTop28)
                        .background(manager.getCurrentDialogColor())
                        .border(1.3.dp, glassBorderBrush, ProSheetShapeTop28)
                        .padding(20.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 10.dp)
                                .width(42.dp)
                                .height(4.5.dp)
                                .clip(ProHandleShape3)
                                .background(Color(0xFF64748B).copy(alpha = 0.45f))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Queues & Recent History", color = textColor, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Create, rename, add songs/playlists & pick any track to play.", color = Color(0xFF64748B), fontSize = 11.5.sp)
                            }
                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    isCreating = !isCreating
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = ProPillShape10,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp).pressScale()
                            ) {
                                Text(if (isCreating) "Cancel" else "+ New", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        AnimatedVisibility(
                            visible = isCreating,
                            enter = expandVertically(
                                animationSpec = spring(dampingRatio = 1.0f, stiffness = 480f),
                                expandFrom = Alignment.Top
                            ) + fadeIn(tween(170, easing = FastOutSlowInEasing)),
                            exit = shrinkVertically(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                shrinkTowards = Alignment.Top
                            ) + fadeOut(tween(130, easing = FastOutSlowInEasing))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .clip(ProCardShape18)
                                    .background(cardBg)
                                    .border(1.1.dp, glassBorderBrush, ProCardShape18)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = newQueueName,
                                    onValueChange = { newQueueName = it },
                                    placeholder = { Text("e.g., Workout, Night Chill, Drive...", color = Color(0xFF64748B)) },
                                    singleLine = true,
                                    shape = ProChipShape12,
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
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text("Clone current queue tracks", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = if (seedWithCurrent) "Copies your current queue" else "Starts empty & opens Songs/Playlists picker",
                                            color = Color(0xFF64748B),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                    Switch(
                                        checked = seedWithCurrent,
                                        onCheckedChange = { seedWithCurrent = it },
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                                    )
                                }
                                Button(
                                    onClick = {
                                        val clean = newQueueName.trim()
                                        if (clean.isNotEmpty()) {
                                            manager.triggerHapticFeedback(true)
                                            val seed = if (seedWithCurrent) manager.playbackQueue.toList() else emptyList()
                                            val created = MelovishMultiQueueManager.createNewQueue(context, clean, seed)
                                            newQueueName = ""
                                            isCreating = false
                                            if (!seedWithCurrent) {
                                                addContentSlotId = created.id
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = ProChipShape12,
                                    modifier = Modifier.fillMaxWidth().height(42.dp).pressScale()
                                ) {
                                    Text(
                                        text = if (seedWithCurrent) "Create Queue" else "Create & Pick Songs",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item(key = "qq_active_hdr") {
                                Text("Independent Queues (${MelovishMultiQueueManager.queues.size})", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }

                            items(MelovishMultiQueueManager.queues, key = { it.id }) { slot ->
                                val isActive = slot.id == MelovishMultiQueueManager.activeQueueId
                                val isActivelyPlaying = isActive && manager.isPlaying && isPlayerSurfaceVisible
                                val isExpanded = expandedQueueSlotId == slot.id

                                val slotSongs = remember(slot.songIds, isActive, manager.queueVersion, manager.libraryVersion) {
                                    if (isActive && manager.playbackQueue.isNotEmpty()) {
                                        manager.playbackQueue.toList()
                                    } else {
                                        slot.songIds.mapNotNull { manager.getSongById(it) }
                                    }
                                }
                                val trackCount = slotSongs.size

                                // No spacedBy() on outer Column so track-picker collapse has zero final-gap snap
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ProCardShape18)
                                        .background(if (isActive) accent.copy(alpha = 0.14f) else cardBg)
                                        .border(1.2.dp, if (isActive) accentBorderBrush else glassBorderBrush, ProCardShape18)
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (isActionPending) return@clickable
                                                if (trackCount == 0) {
                                                    manager.triggerHapticFeedback(false)
                                                    addContentSlotId = slot.id
                                                    return@clickable
                                                }
                                                isActionPending = true
                                                manager.triggerHapticFeedback(true)
                                                if (!isActive) {
                                                    dismissSheet()
                                                    MelovishMultiQueueManager.switchToQueueSmooth(
                                                        context = context,
                                                        manager = manager,
                                                        slotId = slot.id,
                                                        delayMs = 175L,
                                                        onReadyOnMain = onRestoreMiniPlayer
                                                    )
                                                } else if (!isActivelyPlaying) {
                                                    dismissSheet()
                                                    MelovishMultiQueueManager.resumeActiveQueueSmooth(
                                                        context = context,
                                                        manager = manager,
                                                        delayMs = 175L,
                                                        onReadyOnMain = onRestoreMiniPlayer
                                                    )
                                                } else {
                                                    dismissSheet()
                                                    onOpenFullPlayer()
                                                }
                                            },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = slot.name,
                                                    color = if (isActive) accent else textColor,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isActive) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(ProBadgeShape6)
                                                            .background(if (isActivelyPlaying) accent else accent.copy(alpha = 0.18f))
                                                            .then(
                                                                if (!isActivelyPlaying) Modifier.border(1.dp, accent.copy(alpha = 0.55f), ProBadgeShape6)
                                                                else Modifier
                                                            )
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = if (isActivelyPlaying) "PLAYING" else "ACTIVE",
                                                            color = if (isActivelyPlaying) Color.White else accent,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Black
                                                        )
                                                    }
                                                }
                                            }
                                            val subLine = when {
                                                trackCount == 0 -> "Empty queue • Tap to add songs"
                                                isActive && !isActivelyPlaying -> "$trackCount tracks • Tap to resume${if (slot.isLocked) " • 🔒" else ""}"
                                                slot.isLocked -> "$trackCount tracks • 🔒 Protected"
                                                else -> "$trackCount tracks • Tap to switch"
                                            }
                                            Text(
                                                text = subLine,
                                                color = Color(0xFF64748B),
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .clip(ProPillShape10)
                                                    .background(accent.copy(alpha = 0.20f))
                                                    .border(1.dp, accent.copy(alpha = 0.55f), ProPillShape10)
                                                    .bounceClick {
                                                        manager.triggerHapticFeedback(false)
                                                        addContentSlotId = slot.id
                                                    }
                                                    .padding(horizontal = 9.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("+ Add", color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(cardBg)
                                                    .border(1.dp, glassBorderBrush, CircleShape)
                                                    .bounceClick {
                                                        manager.triggerHapticFeedback(false)
                                                        renamingSlot = slot
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("✏️", fontSize = 12.sp)
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(if (slot.isLocked) accent.copy(alpha = 0.22f) else cardBg)
                                                    .border(1.dp, if (slot.isLocked) accentBorderBrush else glassBorderBrush, CircleShape)
                                                    .bounceClick {
                                                        manager.triggerHapticFeedback(false)
                                                        MelovishMultiQueueManager.toggleLockQueue(context, slot.id)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(if (slot.isLocked) "🔒" else "🔓", fontSize = 13.sp)
                                            }

                                            if (slot.id != MelovishMultiQueueManager.MAIN_QUEUE_ID) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0x1AEF4444))
                                                        .border(1.dp, Color(0x55EF4444), CircleShape)
                                                        .bounceClick {
                                                            manager.triggerHapticFeedback(true)
                                                            if (expandedQueueSlotId == slot.id) expandedQueueSlotId = null
                                                            MelovishMultiQueueManager.deleteQueue(context, slot.id)
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("🗑", fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }

                                    // Expandable Song Picker Pill inside every non-empty queue card
                                    if (trackCount > 0) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(ProPillShape10)
                                                .background(if (isExpanded) accent.copy(alpha = 0.14f) else cardBg.copy(alpha = 0.72f))
                                                .border(1.dp, if (isExpanded) accentBorderBrush else glassBorderBrush, ProPillShape10)
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    expandedQueueSlotId = if (isExpanded) null else slot.id
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isExpanded) "Hide tracks ($trackCount)" else "Pick any track to play ($trackCount)",
                                                color = if (isExpanded) accent else textColor.copy(alpha = 0.80f),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (isExpanded) "▴" else "▾",
                                                color = if (isExpanded) accent else Color(0xFF64748B),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isExpanded && slotSongs.isNotEmpty(),
                                        enter = expandVertically(
                                            animationSpec = spring(dampingRatio = 1.0f, stiffness = 480f),
                                            expandFrom = Alignment.Top
                                        ) + fadeIn(tween(160, easing = FastOutSlowInEasing)),
                                        exit = shrinkVertically(
                                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                                            shrinkTowards = Alignment.Top
                                        ) + fadeOut(tween(130, easing = FastOutSlowInEasing))
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            slotSongs.take(15).forEachIndexed { idx, song ->
                                                val isThisSongNow = isActive && manager.currentSong?.id == song.id
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(ProChipShape12)
                                                        .background(if (isThisSongNow) accent.copy(alpha = 0.22f) else cardBg)
                                                        .border(
                                                            1.dp,
                                                            if (isThisSongNow) accentBorderBrush else glassBorderBrush,
                                                            ProChipShape12
                                                        )
                                                        .pressScale()
                                                        .clickable {
                                                            if (isActionPending) return@clickable
                                                            isActionPending = true
                                                            manager.triggerHapticFeedback(true)
                                                            dismissSheet()
                                                            MelovishMultiQueueManager.playSpecificSongInQueueSmooth(
                                                                context = context,
                                                                manager = manager,
                                                                slotId = slot.id,
                                                                targetSongId = song.id,
                                                                delayMs = 175L,
                                                                onReadyOnMain = onRestoreMiniPlayer
                                                            )
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = if (isThisSongNow) "▶" else "${idx + 1}.",
                                                        color = if (isThisSongNow) accent else Color(0xFF64748B),
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.width(24.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = song.title,
                                                            color = if (isThisSongNow) accent else textColor,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = if (isThisSongNow) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = song.artist.ifBlank { "Unknown Artist" },
                                                            color = Color(0xFF64748B),
                                                            fontSize = 10.5.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (!isThisSongNow) {
                                                        Text(
                                                            text = "✕",
                                                            color = Color(0xFF94A3B8),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier
                                                                .bounceClick {
                                                                    manager.triggerHapticFeedback(false)
                                                                    MelovishMultiQueueManager.removeSongFromQueueSlot(context, manager, slot.id, song.id)
                                                                }
                                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (slotSongs.size > 15) {
                                                Text(
                                                    text = "+${slotSongs.size - 15} more tracks inside this queue",
                                                    color = Color(0xFF64748B),
                                                    fontSize = 11.sp,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "qq_recent_hdr") {
                                Text(
                                    text = "🕒 Last 6 Playing Queues",
                                    color = textColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }

                            if (MelovishMultiQueueManager.recentQueues.isEmpty()) {
                                item(key = "qq_recent_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(ProCardShape16)
                                            .background(cardBg)
                                            .border(1.1.dp, glassBorderBrush, ProCardShape16)
                                            .padding(18.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Previous queues are saved automatically whenever you play a new folder or playlist.",
                                            color = Color(0xFF64748B),
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                items(MelovishMultiQueueManager.recentQueues, key = { it.id }) { snap ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(ProCardShape16)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, ProCardShape16)
                                            .pressScale()
                                            .clickable {
                                                if (isActionPending) return@clickable
                                                isActionPending = true
                                                manager.triggerHapticFeedback(true)
                                                dismissSheet()
                                                MelovishMultiQueueManager.restoreRecentQueueSmooth(
                                                    context = context,
                                                    manager = manager,
                                                    snapshotId = snap.id,
                                                    delayMs = 175L,
                                                    onReadyOnMain = onRestoreMiniPlayer
                                                )
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = snap.label,
                                                color = textColor,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${snap.songIds.size} tracks • ${formatRelativeAgo(snap.savedAtMs)} • Resume ${formatTime(snap.positionMs)}",
                                                color = Color(0xFF64748B),
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(ProPillShape10)
                                                .background(accent)
                                                .padding(horizontal = 11.dp, vertical = 6.dp)
                                        ) {
                                            Text("Restore", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = dismissSheet,
                            modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                            border = BorderStroke(1.2.dp, glassBorderBrush),
                            shape = ProCardShape14
                        ) {
                            Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Inner Modals (Rename Queue + Add Songs/Playlists/Folders) blur QuickQueuesGlobalSheet 1:1
        CompositionLocalProvider(LocalModalBlurTracker provides innerBlurTracker) {
            renamingSlot?.let { targetSlot ->
                QueueRenameDialog(
                    manager = manager,
                    currentName = targetSlot.name,
                    onConfirm = { newName ->
                        if (MelovishMultiQueueManager.renameQueue(context, manager, targetSlot.id, newName)) {
                            Toast.makeText(context, "Renamed queue to \"$newName\"", Toast.LENGTH_SHORT).show()
                        }
                        renamingSlot = null
                    },
                    onDismiss = { renamingSlot = null }
                )
            }

            addContentSlotId?.let { targetId ->
                val liveSlot = MelovishMultiQueueManager.queues.find { it.id == targetId }
                if (liveSlot != null) {
                    QueueAddContentSheet(
                        manager = manager,
                        slot = liveSlot,
                        onDismiss = { addContentSlotId = null }
                    )
                } else {
                    addContentSlotId = null
                }
            }
        }
    }
}

// =========================================================================
// 📌 FROSTED GLASS RENAME QUEUE DIALOG
// =========================================================================

@UnstableApi
@Composable
private fun QueueRenameDialog(
    manager: MusicManager,
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    var draftName by remember(currentName) { mutableStateOf(currentName) }

    AnimatedCenterDialog(manager = manager, onDismiss = onDismiss) { dismissDialog ->
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .clip(ProDialogShape24)
                .background(manager.getCurrentDialogColor())
                .border(1.4.dp, glassBorderBrush, ProDialogShape24)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Rename Queue", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it },
                placeholder = { Text("Enter queue name...", color = Color(0xFF64748B)) },
                singleLine = true,
                shape = ProChipShape12,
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
                    shape = ProChipShape12
                ) {
                    Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        val trimmed = draftName.trim()
                        if (trimmed.isNotEmpty()) {
                            manager.triggerHapticFeedback(true)
                            onConfirm(trimmed)
                        }
                    },
                    enabled = draftName.isNotBlank(),
                    modifier = Modifier.weight(1f).height(46.dp).pressScale(enabled = draftName.isNotBlank()),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = ProChipShape12
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =========================================================================
// 📌 FROSTED GLASS ADD TO QUEUE SHEET (SONGS / PLAYLISTS / FOLDERS)
// =========================================================================

@UnstableApi
@Composable
private fun QueueAddContentSheet(
    manager: MusicManager,
    slot: NamedQueueSlot,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val tabLabels = remember { listOf("Songs", "Playlists", "Folders") }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    val isActiveSlot = slot.id == MelovishMultiQueueManager.activeQueueId
    val existingIds = remember(slot.songIds, isActiveSlot, manager.queueVersion) {
        if (isActiveSlot && manager.playbackQueue.isNotEmpty()) {
            manager.playbackQueue.map { it.id }.toHashSet()
        } else {
            slot.songIds.toHashSet()
        }
    }

    val filteredSongs: ImmutableList<Song> by produceState<ImmutableList<Song>>(
        initialValue = persistentListOf(),
        searchQuery,
        manager.libraryVersion
    ) {
        val q = searchQuery.trim()
        val snap = manager.allSongs.toList()
        if (q.isNotEmpty()) delay(70L)
        value = withContext(Dispatchers.Default) {
            if (q.isEmpty()) snap.toImmutableList()
            else snap.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }.toImmutableList()
        }
    }

    val folderSummary by produceState<Pair<ImmutableList<String>, Map<String, Int>>>(
        initialValue = persistentListOf<String>() to emptyMap(),
        manager.libraryVersion
    ) {
        val snap = manager.allSongs.toList()
        value = withContext(Dispatchers.Default) {
            val counts = HashMap<String, Int>()
            for (s in snap) counts[s.folderName] = (counts[s.folderName] ?: 0) + 1
            counts.keys.sortedBy { it.lowercase(Locale.getDefault()) }.toImmutableList() to counts
        }
    }
    val folders = folderSummary.first
    val folderCounts = folderSummary.second
    val playlists = remember(manager.customPlaylists.size) { manager.customPlaylists.toList() }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .imePadding()
                .navigationBarsPadding()
                .clip(ProSheetShapeTop28)
                .background(manager.getCurrentDialogColor())
                .border(1.4.dp, glassBorderBrush, ProSheetShapeTop28)
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(ProHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Add to \"${slot.name}\"",
                            color = textColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${existingIds.size} track(s) currently in queue",
                            color = accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Button(
                        onClick = dismissSheet,
                        shape = ProPillShape10,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.height(36.dp).pressScale()
                    ) {
                        Text("Done", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LiquidGlassSegmentedBar(
                    items = tabLabels,
                    selectedIndex = selectedTab,
                    onItemSelected = { selectedTab = it },
                    manager = manager,
                    height = 40.dp,
                    cornerRadius = 20.dp,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = { fadeIn(tween(130)) togetherWith fadeOut(tween(100)) },
                    modifier = Modifier.weight(1f),
                    label = "queueAddContentTabAnim"
                ) { tab ->
                    when (tab) {
                        0 -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search songs or artists...", color = Color(0xFF64748B), fontSize = 13.sp) },
                                    singleLine = true,
                                    shape = ProCardShape14,
                                    modifier = Modifier.fillMaxWidth(),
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
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clickable { searchQuery = "" }
                                                    .padding(8.dp)
                                            )
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 12.dp)
                                ) {
                                    items(
                                        items = filteredSongs,
                                        key = { it.id },
                                        contentType = { "queue_add_song_row" }
                                    ) { song ->
                                        val isInQueue = song.id in existingIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(ProCardShape14)
                                                .background(if (isInQueue) accent.copy(alpha = 0.14f) else cardBg)
                                                .border(
                                                    1.1.dp,
                                                    if (isInQueue) accentBorderBrush else glassBorderBrush,
                                                    ProCardShape14
                                                )
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    if (isInQueue) {
                                                        MelovishMultiQueueManager.removeSongFromQueueSlot(context, manager, slot.id, song.id)
                                                    } else {
                                                        MelovishMultiQueueManager.addSongsToQueueSlot(context, manager, slot.id, listOf(song))
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = song.title,
                                                    color = if (isInQueue) accent else textColor,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = if (isInQueue) FontWeight.Bold else FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${formatFileSize(song.size)} • ${song.artist.ifBlank { "Unknown Artist" }}",
                                                    color = Color(0xFF64748B),
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isInQueue) accent else Color.Transparent)
                                                    .border(1.5.dp, if (isInQueue) accent else Color(0xFF64748B), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isInQueue) {
                                                    Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            if (playlists.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("No playlists created yet.", color = Color(0xFF64748B), fontSize = 13.sp)
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 12.dp)
                                ) {
                                    items(playlists, key = { it.id }) { pl ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(ProCardShape14)
                                                .background(cardBg)
                                                .border(1.1.dp, glassBorderBrush, ProCardShape14)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                GlassmorphicFolderIcon(folderColor = Color(pl.iconColorHex), modifier = Modifier.size(32.dp))
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Text(pl.name, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("${pl.songIds.size} tracks", color = Color(0xFF64748B), fontSize = 11.5.sp)
                                                }
                                            }
                                            Button(
                                                onClick = {
                                                    manager.triggerHapticFeedback(true)
                                                    val plSongs = pl.songIds.mapNotNull { manager.getSongById(it) }
                                                    val added = MelovishMultiQueueManager.addSongsToQueueSlot(context, manager, slot.id, plSongs)
                                                    Toast.makeText(
                                                        context,
                                                        if (added > 0) "Added $added track(s) from \"${pl.name}\"" else "All tracks from \"${pl.name}\" already in queue",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                shape = ProPillShape10,
                                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.height(34.dp).pressScale()
                                            ) {
                                                Text("+ Add All", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                items(folders, key = { it }) { folderName ->
                                    val count = folderCounts[folderName] ?: 0
                                    val folderColor = manager.getFolderColor(folderName)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(ProCardShape14)
                                            .background(cardBg)
                                            .border(1.1.dp, glassBorderBrush, ProCardShape14)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            GlassmorphicFolderIcon(folderColor = folderColor, modifier = Modifier.size(32.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(folderName, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("$count tracks", color = Color(0xFF64748B), fontSize = 11.5.sp)
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                manager.triggerHapticFeedback(true)
                                                val folderSongs = manager.allSongs.filter { it.folderName == folderName }
                                                val added = MelovishMultiQueueManager.addSongsToQueueSlot(context, manager, slot.id, folderSongs)
                                                Toast.makeText(
                                                    context,
                                                    if (added > 0) "Added $added track(s) from \"$folderName\"" else "All tracks from \"$folderName\" already in queue",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            shape = ProPillShape10,
                                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp).pressScale()
                                        ) {
                                            Text("+ Add All", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 OPTIONAL FLOATING PILL (KEPT FOR COMPATIBILITY; OPTION 1B USES MINIPLAYER ↺)
// =========================================================================

@UnstableApi
@Composable
fun QueueUndoFloatingPill(
    manager: MusicManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val banner = MelovishMultiQueueManager.undoBannerState
    val accent = manager.accentColor
    val isDark = manager.isDarkMode

    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(150)) + scaleIn(initialScale = 0.92f),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(150)) + scaleOut(targetScale = 0.92f),
        modifier = modifier
    ) {
        if (banner != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(16.dp, ProCardShape20, spotColor = accent.copy(alpha = 0.35f))
                    .clip(ProCardShape20)
                    .background(if (isDark) Color(0xEE0F172A) else Color(0xEE1E293B))
                    .border(1.2.dp, accent.copy(alpha = 0.65f), ProCardShape20)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (banner.wasProtectedByLock) "🔒 ${banner.replacedLabel}" else "Queue replaced",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Previous: ${banner.replacedLabel} (${banner.trackCount} tracks)",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(ProPillShape10)
                        .background(accent)
                        .bounceClick {
                            manager.triggerHapticFeedback(true)
                            MelovishMultiQueueManager.restoreRecentQueueSmooth(context, manager, banner.snapshotId, delayMs = 0L)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("RESTORE", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}
