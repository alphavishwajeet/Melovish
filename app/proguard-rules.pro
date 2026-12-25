# =========================================================================
# 📌 ANDROIDX MEDIA3 / EXOPLAYER REFLECTION & AUDIO PROCESSOR RULES
# =========================================================================
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Keep MediaSession and MediaSessionService interfaces
-keepclassmembers class * extends androidx.media3.session.MediaSessionService { *; }
-keep class androidx.media3.session.MediaSession { *; }

# Keep custom real-time Media3 AudioProcessor implementations
-keep class * extends androidx.media3.common.audio.BaseAudioProcessor { *; }

# =========================================================================
# 📌 JETPACK GLANCE HOME SCREEN WIDGETS, RECEIVERS & ACTION CALLBACKS
# =========================================================================
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { *; }
-keep class com.melovish.player.MelovishWidgetBootReceiver { *; }
-keep class com.melovish.player.MelovishWidgetPinnedReceiver { *; }
-keep class com.melovish.player.MelovishWidgetConfigActivity { *; }
-dontwarn androidx.glance.**

# =========================================================================
# 📌 JAUDIOTAGGER AUDIO TAG & METADATA FRAMES
# =========================================================================
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**

# =========================================================================
# 📌 MELOVISH CORE DATA MODELS & ALL SERIALIZED / VALUEOF ENUMS
# =========================================================================
-keep class com.melovish.player.Song { *; }
-keep class com.melovish.player.Playlist { *; }
-keep class com.melovish.player.ArtistItem { *; }
-keep class com.melovish.player.AlbumItem { *; }
-keep class com.melovish.player.ParametricBand { *; }
-keep class com.melovish.player.StudioFxConfig { *; }
-keep class com.melovish.player.StudioMergeItem { *; }
-keep class com.melovish.player.StudioExportResult { *; }
-keep class com.melovish.player.BulkRenamePlan { *; }
-keep class com.melovish.player.UndoRenameEntry { *; }
-keep class com.melovish.player.SyncedLyricLine { *; }
-keep class com.melovish.player.LyricsRecord { *; }
-keep class com.melovish.player.DeviceEqProfile { *; }
-keep class com.melovish.player.NamedQueueSlot { *; }
-keep class com.melovish.player.RecentQueueSnapshot { *; }
-keep class com.melovish.player.WidgetInstanceConfig { *; }
-keep class com.melovish.player.PlacedWidgetEntry { *; }
-keep class com.melovish.player.MelovishWidgetSnapshot { *; }
-keep class com.melovish.player.WidgetTrackEntry { *; }

# Keep all Melovish enum names and valueOf()/values() for SharedPreferences & JSON Backup/Restore
-keepclassmembers enum com.melovish.player.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep enum com.melovish.player.GridViewMode { *; }
-keep enum com.melovish.player.MusicPlayerLayout { *; }
-keep enum com.melovish.player.ProEqMode { *; }
-keep enum com.melovish.player.BiquadFilterType { *; }
-keep enum com.melovish.player.SongSortOrder { *; }
-keep enum com.melovish.player.FolderSortOrder { *; }
-keep enum com.melovish.player.ArtistSortOrder { *; }
-keep enum com.melovish.player.ArtistSongSortOrder { *; }
-keep enum com.melovish.player.DarkThemeSubStyle { *; }
-keep enum com.melovish.player.LightThemeSubStyle { *; }
-keep enum com.melovish.player.ReplayGainMode { *; }
-keep enum com.melovish.player.ReverbPresetMode { *; }
-keep enum com.melovish.player.PagerTransitionEffect { *; }
-keep enum com.melovish.player.BulkRenameMode { *; }
-keep enum com.melovish.player.RenameCaseStyle { *; }
-keep enum com.melovish.player.EarbudChannel { *; }
-keep enum com.melovish.player.StudioTab { *; }
-keep enum com.melovish.player.StudioOutputFormat { *; }
-keep enum com.melovish.player.StudioCutMode { *; }
-keep enum com.melovish.player.StudioFadeCurve { *; }
-keep enum com.melovish.player.StudioReverbPreset { *; }
-keep enum com.melovish.player.StudioVoicePreset { *; }
-keep enum com.melovish.player.StudioChannelMode { *; }
-keep enum com.melovish.player.StudioEqPreset { *; }
-keep enum com.melovish.player.StudioMergeTransition { *; }
-keep enum com.melovish.player.LyricsProviderSource { *; }
-keep enum com.melovish.player.WidgetSlotKind { *; }
-keep enum com.melovish.player.WidgetLayoutTemplate { *; }
-keep enum com.melovish.player.WidgetArtFitMode { *; }
-keep enum com.melovish.player.WidgetArtShapeMode { *; }
-keep enum com.melovish.player.WidgetSurfaceStyle { *; }
-keep enum com.melovish.player.WidgetBackdropMode { *; }
-keep enum com.melovish.player.WidgetTintMode { *; }
-keep enum com.melovish.player.WidgetContrastMode { *; }
-keep enum com.melovish.player.WidgetControlStyle { *; }
-keep enum com.melovish.player.WidgetProgressStyle { *; }
-keep enum com.melovish.player.WidgetSourceType { *; }
-keep enum com.melovish.player.AutoEqDeviceCategory { *; }
-keep enum com.melovish.player.StatsTimePeriod { *; }

# =========================================================================
# 📌 COIL IMAGE PIPELINE & HARDWARE BITMAPS
# =========================================================================
-keep class coil.** { *; }
-dontwarn coil.**

# =========================================================================
# 📌 COROUTINES & GUAVA CONCURRENCY INTEROP
# =========================================================================
-dontwarn com.google.common.util.concurrent.ListenableFuture
-keepclassmembers class kotlinx.coroutines.** { *; }

# =========================================================================
# 📌 RELEASE HYGIENE: STRIP VERBOSE / DEBUG LOGS IN PRODUCTION APKS
# =========================================================================
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
