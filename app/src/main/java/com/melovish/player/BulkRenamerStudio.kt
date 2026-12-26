package com.melovish.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Hoisted shapes (zero per-recomposition allocations at 120Hz/165Hz+)
private val RenamerCardShape18 = RoundedCornerShape(18.dp)
private val RenamerCardShape14 = RoundedCornerShape(14.dp)
private val RenamerFieldShape12 = RoundedCornerShape(12.dp)
private val RenamerPillShape10 = RoundedCornerShape(10.dp)
private val RenamerChipShape8 = RoundedCornerShape(8.dp)

enum class BulkRenameMode(val label: String, val desc: String) {
    TITLE_FILE_ID3("Title + File + ID3", "Renames song title, physical filename & ID3 tags"),
    ID3_DISPLAY_ONLY("ID3 + Display Only", "Updates ID3 & app display without renaming disk file"),
    EXTRACT_FROM_FILENAME("Extract from Filename", "Splits 'Artist - Title' from filename into tags")
}

enum class RenameCaseStyle(val label: String) {
    KEEP("Keep"),
    TITLE_CASE("Title Case"),
    UPPER("UPPER"),
    LOWER("lower"),
    SENTENCE("Sentence")
}

@Immutable
data class BulkRenamePlan(
    val song: Song,
    val newTitle: String,
    val newArtist: String,
    val newFileNameNoExt: String
)

@Immutable
data class UndoRenameEntry(
    val songId: Long,
    val oldTitle: String,
    val oldArtist: String,
    val oldPath: String,
    val uriString: String
)

object BulkRenamerEngine {

    private val protectedMusicalBracketKeywords = listOf(
        "remix", "acoustic", "live", "unplugged", "lofi", "lo-fi", "slowed",
        "reverb", "cover", "instrumental", "mashup", "extended", "reprise",
        "female", "male", "duet", "version", "mix", "edit", "deluxe", "bonus"
    )

    private val promoSiteRegex = Regex(
        """(?i)\b(?:pagalworld|pagalfree|pagalnew|djmaza|djpunjab|mr-jatt|mrjatt|pendujatt|songsmp3|mp3mad|mirchifun|ghantalele|hungama|wynk|jiosaavn|saavn|gaana|naasongs|sensongs|raagsong|wapking|songspk|my-mp3song|downloadming|webmusic|320kbps|128kbps|192kbps|256kbps|mp3|flac|m4a)\b[\w.\-]*"""
    )
    private val domainRegex = Regex("""(?i)\b[\w\-]+\.(?:com|in|co|org|net|xyz|info|tv|pw|me|club|top|cc|pk)\b""")
    private val bitrateQualityRegex = Regex("""(?i)\b(?:320|256|192|128|64)\s*kbps\b|\bofficial\s*(?:music\s*)?(?:video|audio|lyric|lyrics|hd|4k|full\s*song)\b|\bfull\s*(?:hd|video|audio)\s*song\b""")
    private val bracketRegex = Regex("""[\(\[\{]([^\)\]\}]*)[\)\]\}]""")
    private val illegalFileCharRegex = Regex("""[\\/:*?"<>|]""")
    private val leadingNumberJunkRegex = Regex("""^\s*\d{1,3}\s*[-._)]\s*""")

    // Hoisted separator & single-pass token regexes (zero per-track regex compilation)
    private val multiSpaceRegex = Regex("""\s{2,}""")
    private val leadingSepRegex = Regex("""^[\s\-–—_.,|]+""")
    private val trailingSepRegex = Regex("""[\s\-–—_.,|]+$""")
    private val multiDashRegex = Regex("""\s*[-–—]\s*[-–—]+\s*""")
    private val dashSplitRegex = Regex("""\s+[-–—]\s+""")
    private val tokenRegex = Regex("""(?i)\{(title|artist|album|year|folder|trackno|counter)\}""")

    private val yearFormatter = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy", Locale.ENGLISH)
    }

    internal fun extractFileNameNoExt(path: String): String {
        if (path.isBlank()) return ""
        val lastSlash = path.lastIndexOf(File.separatorChar)
        val fileName = if (lastSlash >= 0 && lastSlash < path.length - 1) {
            path.substring(lastSlash + 1)
        } else {
            path
        }
        val lastDot = fileName.lastIndexOf('.')
        return if (lastDot > 0) fileName.substring(0, lastDot) else fileName
    }

    fun cleanDownloadJunk(raw: String): String {
        var s = raw.replace('_', ' ')
        s = domainRegex.replace(s, " ")
        s = promoSiteRegex.replace(s, " ")
        s = bitrateQualityRegex.replace(s, " ")

        // Smart bracket filter: keep musical brackets like (Remix), (Acoustic), (Live); strip junk brackets
        s = bracketRegex.replace(s) { match ->
            val inside = match.groupValues[1].trim()
            val lower = inside.lowercase(Locale.ENGLISH)
            val isMusical = protectedMusicalBracketKeywords.any { lower.contains(it) }
            if (isMusical && inside.isNotBlank()) "($inside)" else " "
        }

        s = leadingNumberJunkRegex.replace(s, "")
        return cleanupDanglingSeparators(s)
    }

    fun cleanupDanglingSeparators(raw: String): String {
        var s = multiSpaceRegex.replace(raw, " ").trim()
        s = leadingSepRegex.replace(s, "")
        s = trailingSepRegex.replace(s, "")
        s = multiDashRegex.replace(s, " - ")
        s = multiSpaceRegex.replace(s, " ").trim()
        return s
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = illegalFileCharRegex.replace(raw, " ")
        return cleanupDanglingSeparators(cleaned).ifBlank { "Untitled Track" }
    }

    fun applyCase(text: String, style: RenameCaseStyle): String {
        return when (style) {
            RenameCaseStyle.KEEP -> text
            RenameCaseStyle.UPPER -> text.uppercase(Locale.getDefault())
            RenameCaseStyle.LOWER -> text.lowercase(Locale.getDefault())
            RenameCaseStyle.SENTENCE -> {
                val lower = text.lowercase(Locale.getDefault())
                lower.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            }
            RenameCaseStyle.TITLE_CASE -> {
                val locale = Locale.getDefault()
                text.split(" ").joinToString(" ") { word ->
                    if (word.isEmpty()) word
                    else {
                        val firstIdx = word.indexOfFirst { it.isLetterOrDigit() }
                        if (firstIdx == -1) word
                        else {
                            val prefix = word.substring(0, firstIdx)
                            val core = word.substring(firstIdx).lowercase(locale)
                                .replaceFirstChar { it.titlecase(locale) }
                            prefix + core
                        }
                    }
                }
            }
        }
    }

    fun extractYear(song: Song): String {
        val parsed = song.releaseDate.toLongOrNull() ?: return ""
        if (parsed <= 0L) return ""
        val millis = if (parsed < 10_000_000_000L) parsed * 1000L else parsed
        return try {
            yearFormatter.get()?.format(Date(millis)) ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun extractArtistAndTitleFromFileName(song: Song, autoClean: Boolean): Pair<String, String> {
        val rawName = extractFileNameNoExt(song.path).ifBlank { song.title }
        val base = if (autoClean) cleanDownloadJunk(rawName) else rawName.trim()
        val splitParts = base.split(dashSplitRegex, limit = 2)
        return if (splitParts.size == 2 && splitParts[0].isNotBlank() && splitParts[1].isNotBlank()) {
            cleanupDanglingSeparators(splitParts[0]) to cleanupDanglingSeparators(splitParts[1])
        } else {
            (song.artist.ifBlank { "Unknown Artist" }) to base.ifBlank { song.title }
        }
    }

    fun hasPlanChange(plan: BulkRenamePlan, mode: BulkRenameMode): Boolean {
        if (plan.newTitle != plan.song.title) return true
        if (plan.newArtist != plan.song.artist) return true
        return mode == BulkRenameMode.TITLE_FILE_ID3 &&
            extractFileNameNoExt(plan.song.path) != plan.newFileNameNoExt
    }

    fun buildPreviewPlans(
        songs: List<Song>,
        mode: BulkRenameMode,
        pattern: String,
        autoCleanJunk: Boolean,
        findText: String,
        replaceText: String,
        caseStyle: RenameCaseStyle,
        customOverrides: Map<Long, String>
    ): List<BulkRenamePlan> {
        // Exact taken lowercase filename set per folder -> guarantees zero collisions even with existing "(2)" names
        val takenNamesByFolder = HashMap<String, HashSet<String>>()
        val result = ArrayList<BulkRenamePlan>(songs.size)
        val hasTokens = mode != BulkRenameMode.EXTRACT_FROM_FILENAME && tokenRegex.containsMatchIn(pattern)

        for (index in songs.indices) {
            val song = songs[index]
            val num = index + 1
            val counterStr = if (num < 10) "0$num" else "$num"
            val overrideVal = customOverrides[song.id]

            val computedTitle: String
            var computedArtist = song.artist

            if (!overrideVal.isNullOrBlank()) {
                computedTitle = sanitizeFileName(overrideVal)
            } else if (mode == BulkRenameMode.EXTRACT_FROM_FILENAME) {
                val (extArtist, extTitle) = extractArtistAndTitleFromFileName(song, autoCleanJunk)
                computedArtist = applyCase(extArtist, caseStyle)
                computedTitle = applyCase(extTitle, caseStyle)
            } else {
                // Lazy per-song token evaluation + single-pass replacement (skips unused fields & prevents chained token expansion)
                var cachedTitle: String? = null
                var cachedArtist: String? = null
                var cachedAlbum: String? = null
                var cachedYear: String? = null

                var formatted = if (hasTokens) {
                    tokenRegex.replace(pattern) { match ->
                        when (match.groupValues[1].lowercase(Locale.ENGLISH)) {
                            "title" -> cachedTitle ?: (if (autoCleanJunk) cleanDownloadJunk(song.title) else song.title).also { cachedTitle = it }
                            "artist" -> cachedArtist ?: (if (autoCleanJunk) cleanDownloadJunk(song.artist) else song.artist).also { cachedArtist = it }
                            "album" -> cachedAlbum ?: (if (autoCleanJunk) cleanDownloadJunk(song.album) else song.album).also { cachedAlbum = it }
                            "year" -> cachedYear ?: extractYear(song).also { cachedYear = it }
                            "folder" -> song.folderName
                            "trackno", "counter" -> counterStr
                            else -> match.value
                        }
                    }
                } else {
                    pattern
                }

                if (findText.isNotEmpty()) {
                    formatted = formatted.replace(findText, replaceText, ignoreCase = true)
                }

                formatted = cleanupDanglingSeparators(formatted)
                formatted = applyCase(formatted, caseStyle)
                computedTitle = sanitizeFileName(formatted.ifBlank { song.title })
            }

            // Collision-proof filename allocation per folder
            val folderKey = song.folderName.lowercase(Locale.ENGLISH)
            val takenSet = takenNamesByFolder.getOrPut(folderKey) { HashSet() }
            var candidate = computedTitle
            var candidateKey = candidate.lowercase(Locale.ENGLISH)
            if (candidateKey in takenSet) {
                var suffix = 2
                while (true) {
                    val numbered = "$computedTitle ($suffix)"
                    val numberedKey = numbered.lowercase(Locale.ENGLISH)
                    if (numberedKey !in takenSet) {
                        candidate = numbered
                        candidateKey = numberedKey
                        break
                    }
                    suffix++
                }
            }
            takenSet.add(candidateKey)

            result.add(
                BulkRenamePlan(
                    song = song,
                    newTitle = computedTitle,
                    newArtist = computedArtist,
                    newFileNameNoExt = candidate
                )
            )
        }
        return result
    }
}

@UnstableApi
@Composable
fun BulkRenamerStudioScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val changedBorderBrush = remember(accent) {
        Brush.linearGradient(listOf(accent.copy(alpha = 0.7f), accent.copy(alpha = 0.3f)))
    }
    val renameModes = remember { BulkRenameMode.values().toList() }
    val caseStyles = remember { RenameCaseStyle.values().toList() }
    val tokenChips = remember {
        listOf("{Title}", "{Artist}", "{Album}", "{Year}", "{Folder}", "{TrackNo}", "{Counter}")
    }

    val sharedFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = textColor,
        unfocusedTextColor = textColor,
        focusedContainerColor = cardBg,
        unfocusedContainerColor = cardBg,
        focusedBorderColor = accent,
        unfocusedBorderColor = manager.getCurrentBorderColor(),
        cursorColor = accent
    )

    val folders: ImmutableList<String> by produceState<ImmutableList<String>>(
        initialValue = persistentListOf("All Songs"),
        manager.libraryVersion
    ) {
        val snapshot = manager.allSongs.toList()
        value = withContext(Dispatchers.Default) {
            (listOf("All Songs") + snapshot.map { it.folderName }.distinct().sorted()).toImmutableList()
        }
    }

    var selectedFolder by remember { mutableStateOf("All Songs") }
    var renameMode by remember { mutableStateOf(BulkRenameMode.TITLE_FILE_ID3) }
    var formatValue by remember { mutableStateOf(TextFieldValue("{Title}")) }
    var autoCleanJunk by remember { mutableStateOf(true) }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var caseStyle by remember { mutableStateOf(RenameCaseStyle.KEEP) }

    val customOverrides = remember { mutableStateMapOf<Long, String>() }
    var overridesVersion by remember { mutableIntStateOf(0) }
    val excludedIds = remember { mutableStateMapOf<Long, Boolean>() }
    var exclusionsVersion by remember { mutableIntStateOf(0) }
    var inlineEditingSongId by remember { mutableStateOf<Long?>(null) }

    // Clear stale overrides/exclusions after a completed rename rescans the library
    var lastSeenLibraryVersion by remember { mutableIntStateOf(manager.libraryVersion) }
    LaunchedEffect(manager.libraryVersion) {
        if (manager.libraryVersion != lastSeenLibraryVersion) {
            lastSeenLibraryVersion = manager.libraryVersion
            if (customOverrides.isNotEmpty()) {
                customOverrides.clear()
                overridesVersion++
            }
            if (excludedIds.isNotEmpty()) {
                excludedIds.clear()
                exclusionsVersion++
            }
            inlineEditingSongId = null
        }
    }

    // Reset selectedFolder cleanly if a folder was renamed/removed
    LaunchedEffect(folders) {
        if (selectedFolder != "All Songs" && selectedFolder !in folders) {
            selectedFolder = "All Songs"
        }
    }

    BackHandler(enabled = inlineEditingSongId != null) {
        inlineEditingSongId = null
    }

    val scopeSongs: ImmutableList<Song> by produceState<ImmutableList<Song>>(
        initialValue = persistentListOf(),
        selectedFolder,
        manager.libraryVersion
    ) {
        val snapshot = manager.allSongs.toList()
        val folder = selectedFolder
        value = withContext(Dispatchers.Default) {
            if (folder == "All Songs") snapshot.toImmutableList()
            else snapshot.filter { it.folderName == folder }.toImmutableList()
        }
    }

    val previewPlans: ImmutableList<BulkRenamePlan> by produceState<ImmutableList<BulkRenamePlan>>(
        initialValue = persistentListOf(),
        scopeSongs,
        renameMode,
        formatValue.text,
        autoCleanJunk,
        findText,
        replaceText,
        caseStyle,
        overridesVersion
    ) {
        val overridesSnapshot = HashMap(customOverrides)
        val patternText = formatValue.text
        val findSnap = findText
        val replaceSnap = replaceText
        if (patternText != "{Title}" || findSnap.isNotEmpty() || replaceSnap.isNotEmpty() || overridesSnapshot.isNotEmpty()) {
            delay(60L)
        }
        value = withContext(Dispatchers.Default) {
            BulkRenamerEngine.buildPreviewPlans(
                songs = scopeSongs,
                mode = renameMode,
                pattern = patternText,
                autoCleanJunk = autoCleanJunk,
                findText = findSnap,
                replaceText = replaceSnap,
                caseStyle = caseStyle,
                customOverrides = overridesSnapshot
            ).toImmutableList()
        }
    }

    val changedPlans: ImmutableList<BulkRenamePlan> by produceState<ImmutableList<BulkRenamePlan>>(
        initialValue = persistentListOf(),
        previewPlans,
        renameMode,
        exclusionsVersion
    ) {
        val excludedSnapshot = HashMap(excludedIds)
        val modeSnap = renameMode
        value = withContext(Dispatchers.Default) {
            previewPlans.filter { plan ->
                excludedSnapshot[plan.song.id] != true &&
                    BulkRenamerEngine.hasPlanChange(plan, modeSnap)
            }.toImmutableList()
        }
    }

    fun insertTokenAtCursor(token: String) {
        manager.triggerHapticFeedback(false)
        val cur = formatValue.text
        val start = formatValue.selection.start.coerceIn(0, cur.length)
        val end = formatValue.selection.end.coerceIn(0, cur.length)
        val newText = cur.substring(0, start) + token + cur.substring(end)
        val newCursor = start + token.length
        formatValue = TextFieldValue(text = newText, selection = TextRange(newCursor))
    }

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
                GlassBackButton(isDark = isDark, onClick = onBack)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Bulk Renamer Studio", color = textColor, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${changedPlans.size} of ${scopeSongs.size} tracks will change", color = Color(0xFF64748B), fontSize = 11.5.sp)
                }
            }

            if (manager.canUndoLastRename) {
                Button(
                    onClick = {
                        manager.triggerHapticFeedback(true)
                        manager.undoLastBulkRename()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x22F59E0B)),
                    border = BorderStroke(1.dp, Color(0x88F59E0B)),
                    shape = RenamerPillShape10,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.pressScale()
                ) {
                    Text("↶ Undo", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "renamer_scope", contentType = "scope_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RenamerCardShape18)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RenamerCardShape18)
                        .padding(14.dp)
                ) {
                    Text("1. Target Folder", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(folders, key = { it }) { folder ->
                            val isSel = selectedFolder == folder
                            Box(
                                modifier = Modifier
                                    .clip(RenamerPillShape10)
                                    .background(if (isSel) accent else cardBg)
                                    .border(
                                        1.dp,
                                        if (isSel) accentBorderBrush else glassBorderBrush,
                                        RenamerPillShape10
                                    )
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        selectedFolder = folder
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(folder, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item(key = "renamer_mode", contentType = "mode_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RenamerCardShape18)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RenamerCardShape18)
                        .padding(14.dp)
                ) {
                    Text("2. Rename Scope", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        renameModes.forEach { m ->
                            val isSel = renameMode == m
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RenamerPillShape10)
                                    .background(if (isSel) accent.copy(alpha = 0.18f) else cardBg)
                                    .border(
                                        1.2.dp,
                                        if (isSel) accentBorderBrush else glassBorderBrush,
                                        RenamerPillShape10
                                    )
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        renameMode = m
                                    }
                                    .padding(horizontal = 6.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = m.label,
                                    color = if (isSel) accent else textColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(renameMode.desc, color = Color(0xFF64748B), fontSize = 11.sp)
                }
            }

            item(key = "renamer_rules", contentType = "rules_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RenamerCardShape18)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RenamerCardShape18)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Clean Download Junk", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Strips site names, 320kbps, underscores; keeps (Remix)/(Live)", color = Color(0xFF64748B), fontSize = 11.sp)
                        }
                        Switch(
                            checked = autoCleanJunk,
                            onCheckedChange = {
                                manager.triggerHapticFeedback(false)
                                autoCleanJunk = it
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                        )
                    }

                    if (renameMode != BulkRenameMode.EXTRACT_FROM_FILENAME) {
                        Text("Format Pattern (Free-Type + Tokens)", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = formatValue,
                            onValueChange = { formatValue = it },
                            placeholder = { Text("e.g. {Title} - {Artist} or Mix {Counter}", color = Color(0xFF64748B)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RenamerFieldShape12,
                            colors = sharedFieldColors
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(tokenChips, key = { it }) { token ->
                                Box(
                                    modifier = Modifier
                                        .clip(RenamerChipShape8)
                                        .background(accent.copy(alpha = 0.14f))
                                        .border(1.dp, accent.copy(alpha = 0.45f), RenamerChipShape8)
                                        .clickable { insertTokenAtCursor(token) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(token, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = findText,
                                onValueChange = { findText = it },
                                placeholder = { Text("Find...", color = Color(0xFF64748B), fontSize = 12.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RenamerFieldShape12,
                                colors = sharedFieldColors
                            )
                            OutlinedTextField(
                                value = replaceText,
                                onValueChange = { replaceText = it },
                                placeholder = { Text("Replace...", color = Color(0xFF64748B), fontSize = 12.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RenamerFieldShape12,
                                colors = sharedFieldColors
                            )
                        }
                    }

                    Text("Case Formatter", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(caseStyles, key = { it.name }) { style ->
                            val isSel = caseStyle == style
                            Box(
                                modifier = Modifier
                                    .clip(RenamerChipShape8)
                                    .background(if (isSel) accent else cardBg)
                                    .border(
                                        1.dp,
                                        if (isSel) accentBorderBrush else glassBorderBrush,
                                        RenamerChipShape8
                                    )
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        caseStyle = style
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(style.label, color = if (isSel) Color.White else textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item(key = "renamer_diff_header", contentType = "diff_header") {
                Text(
                    text = "Live Before → After Preview (Tap ✎ to type custom name)",
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(
                items = previewPlans,
                key = { it.song.id },
                contentType = { "renamer_diff_row" }
            ) { plan ->
                val isIncluded = excludedIds[plan.song.id] != true
                val hasChange = remember(plan, renameMode) {
                    BulkRenamerEngine.hasPlanChange(plan, renameMode)
                }
                val isEditingThis = inlineEditingSongId == plan.song.id

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RenamerCardShape14)
                        .background(if (hasChange && isIncluded) accent.copy(alpha = 0.08f) else cardBg)
                        .border(
                            1.1.dp,
                            if (hasChange && isIncluded) changedBorderBrush else glassBorderBrush,
                            RenamerCardShape14
                        )
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (isIncluded) accent else Color.Transparent)
                                .border(1.5.dp, if (isIncluded) accent else Color(0xFF64748B), CircleShape)
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    excludedIds[plan.song.id] = isIncluded
                                    exclusionsVersion++
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isIncluded) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = plan.song.title,
                                color = Color(0xFF64748B),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "→ ${plan.newTitle}",
                                color = if (hasChange) accent else textColor,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (renameMode == BulkRenameMode.EXTRACT_FROM_FILENAME && plan.newArtist != plan.song.artist) {
                                Text(
                                    text = "Artist: ${plan.newArtist}",
                                    color = Color(0xFF10B981),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.dp, glassBorderBrush, CircleShape)
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    inlineEditingSongId = if (isEditingThis) null else plan.song.id
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✎", color = textColor, fontSize = 14.sp)
                        }
                    }

                    if (isEditingThis) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customOverrides[plan.song.id] ?: plan.newTitle,
                            onValueChange = {
                                if (it.isEmpty()) {
                                    customOverrides.remove(plan.song.id)
                                } else {
                                    customOverrides[plan.song.id] = it
                                }
                                overridesVersion++
                            },
                            placeholder = { Text("Custom title for this track...") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RenamerPillShape10,
                            colors = sharedFieldColors
                        )
                    }
                }
            }
        }

        val canApply = changedPlans.isNotEmpty() && !manager.isBulkRenaming
        Button(
            onClick = {
                if (canApply) {
                    manager.triggerHapticFeedback(true)
                    manager.requestBatchRename(changedPlans, renameMode)
                }
            },
            enabled = canApply,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
                .height(50.dp)
                .pressScale(enabled = canApply),
            shape = RenamerCardShape14,
            colors = ButtonDefaults.buttonColors(containerColor = accent)
        ) {
            Text(
                text = if (manager.isBulkRenaming) "Renaming..." else "Apply Rename (${changedPlans.size} tracks)",
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
