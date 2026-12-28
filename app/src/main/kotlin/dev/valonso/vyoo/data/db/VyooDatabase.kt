package dev.valonso.vyoo.data.db

import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import dev.valonso.vyoo.data.model.ChapterKind
import dev.valonso.vyoo.data.prefs.DownloadQuality

@Database(
    entities = [
        ServerEntity::class,
        DownloadEntity::class,
        DownloadSubtitleEntity::class,
        DownloadFontEntity::class,
        DownloadChapterEntity::class,
        PendingProgressEntity::class,
        ShowTrackPrefEntity::class,
    ],
    version = 1,
)
@ColumnTypeConverters(Converters::class)
abstract class VyooDatabase : RoomDatabase() {
    abstract fun servers(): ServerDao
    abstract fun downloads(): DownloadDao
    abstract fun pendingProgress(): PendingProgressDao
    abstract fun showTrackPrefs(): ShowTrackPrefDao
}

/** Stores enums by the name the API gives them. Those without a converter are stored by constant name. */
internal class Converters {
    @ColumnTypeConverter
    fun fromQuality(quality: DownloadQuality): String = quality.apiValue

    @ColumnTypeConverter
    fun toQuality(value: String): DownloadQuality = DownloadQuality.fromApi(value) ?: DownloadQuality.ORIGINAL

    @ColumnTypeConverter
    fun fromChapterKind(kind: ChapterKind): String = kind.name.lowercase()

    @ColumnTypeConverter
    fun toChapterKind(value: String): ChapterKind =
        ChapterKind.entries.find { it.name.equals(value, ignoreCase = true) } ?: ChapterKind.CONTENT
}
