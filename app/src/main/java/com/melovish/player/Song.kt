package com.melovish.player

import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.roundToLong

@Immutable
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val duration: Long,
    val size: Long,
    val uri: Uri,
    val path: String,
    val folderName: String,
    val releaseDate: String = "",
    val playCount: Int = 0,
    val lastPlayed: Long = 0L,
    val isFavorite: Boolean = false,
    val customCoverPath: String? = null,
    val audioFormat: String = "MP3",
    val sampleRateHz: Int = 44100,
    val bitDepth: Int = 16,
    val replayGainTrackDb: Float = 0.0f,
    val replayGainAlbumDb: Float = 0.0f
) {
    val isHiRes: Boolean
        get() = sampleRateHz >= 88200 ||
            bitDepth >= 24 ||
            audioFormat.equals("DSD", ignoreCase = true) ||
            audioFormat.equals("DSF", ignoreCase = true) ||
            audioFormat.equals("DFF", ignoreCase = true)
}

@Immutable
data class Playlist(
    val id: String,
    val name: String,
    val songIds: ImmutableList<Long> = persistentListOf(),
    val isFolderPinned: Boolean = false,
    val folderName: String? = null,
    val icon: String = "📁",
    val iconColorHex: Long = 0xFFF59E0B
)

@Immutable
data class ArtistItem(
    val name: String,
    val songs: ImmutableList<Song> = persistentListOf(),
    val isPinned: Boolean = false
)

@Immutable
data class AlbumItem(
    val name: String,
    val artist: String,
    val albumId: Long,
    val songs: ImmutableList<Song> = persistentListOf()
)

enum class SongSortOrder {
    A_TO_Z,
    Z_TO_A,
    NEWEST,
    OLDEST,
    ARTIST,
    DURATION,
    FILE_SIZE,
    MOST_PLAYED
}

enum class FolderSortOrder {
    A_TO_Z,
    Z_TO_A,
    LATEST,
    OLDEST,
    MOST_PLAYED,
    LARGEST_SIZE,
    MOST_SONGS
}

enum class ArtistSortOrder {
    NAME_A_TO_Z,
    NAME_Z_TO_A,
    MOST_TRACKS,
    FEWEST_TRACKS,
    MOST_PLAYED,
    LEAST_PLAYED
}

enum class ArtistSongSortOrder {
    TITLE_A_TO_Z,
    DURATION,
    FILE_SIZE,
    NEWEST
}

enum class DarkThemeSubStyle {
    AMOLED_BLACK,
    BLUISH,
    EMERALD_GREEN,
    OLIVE_EMBER,
    MIDNIGHT_WINE,
    CUSTOM
}

enum class LightThemeSubStyle {
    WHITE,
    CREAM,
    MINT_FROST,
    BUTTER_CREAM,
    LILAC_FROST,
    CUSTOM
}

enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM
}

enum class ReverbPresetMode(val label: String) {
    NONE("None"),
    SMALL_ROOM("Small Room"),
    MEDIUM_ROOM("Medium Room"),
    LARGE_ROOM("Large Room"),
    MEDIUM_HALL("Medium Hall"),
    LARGE_HALL("Large Hall"),
    PLATE("Plate")
}

// 6 Preset Pager Horizontal Transitions
enum class PagerTransitionEffect(val label: String) {
    SLIDE("Slide"),
    CASCADE("Cascade"),
    CROSSFADE("Crossfade"),
    ROTATE("Rotate"),
    TUMBLE("Tumble"),
    PAGE("Page")
}

val EQUALIZER_32_BANDS: ImmutableList<String> = persistentListOf(
    "20 Hz", "25 Hz", "31.5 Hz", "40 Hz", "50 Hz", "63 Hz", "80 Hz", "100 Hz",
    "125 Hz", "160 Hz", "200 Hz", "250 Hz", "315 Hz", "400 Hz", "500 Hz", "630 Hz",
    "800 Hz", "1 kHz", "1.25 kHz", "1.6 kHz", "2 kHz", "2.5 kHz", "3.15 kHz", "4 kHz",
    "5 kHz", "6.3 kHz", "8 kHz", "10 kHz", "12.5 kHz", "16 kHz", "18 kHz", "20 kHz"
)

/**
 * Zero-Formatter Millisecond Time Formatter (mm:ss or h:mm:ss).
 * Avoids java.util.Formatter allocations in 120Hz lists and playback progress ticks.
 */
fun formatTime(ms: Long): String {
    if (ms < 1000L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L

    return buildString(8) {
        if (hours > 0L) {
            append(hours)
            append(':')
        }
        if (minutes < 10L) append('0')
        append(minutes)
        append(':')
        if (seconds < 10L) append('0')
        append(seconds)
    }
}

/**
 * Allocation-light adaptive file size formatter with clean unit-boundary promotion.
 * Automatically displays GB (>= 1024 MB), MB (>= 1 MB), KB (>= 1 KB), or B without Formatter regex parsing.
 */
fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    val kilo = 1024.0
    val mega = 1_048_576.0
    val giga = 1_073_741_824.0

    return when {
        bytes >= 1_073_741_824L -> {
            val scaled = ((bytes * 100.0) / giga).roundToLong()
            val whole = scaled / 100L
            val frac = scaled % 100L
            buildString(10) {
                append(whole)
                append('.')
                if (frac < 10L) append('0')
                append(frac)
                append(" GB")
            }
        }
        bytes >= 1_048_576L -> {
            val scaled = ((bytes * 10.0) / mega).roundToLong()
            if (scaled >= 10240L) return "1.00 GB"
            buildString(10) {
                append(scaled / 10L)
                append('.')
                append(scaled % 10L)
                append(" MB")
            }
        }
        bytes >= 1024L -> {
            val scaled = ((bytes * 10.0) / kilo).roundToLong()
            if (scaled >= 10240L) return "1.0 MB"
            buildString(10) {
                append(scaled / 10L)
                append('.')
                append(scaled % 10L)
                append(" KB")
            }
        }
        else -> "$bytes B"
    }
}
