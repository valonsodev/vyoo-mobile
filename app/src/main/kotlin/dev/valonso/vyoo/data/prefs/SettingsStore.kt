package dev.valonso.vyoo.data.prefs

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import dev.valonso.vyoo.data.api.KyooJson
import dev.valonso.vyoo.util.ApplicationScope
import dev.valonso.vyoo.util.runSuspendCatching
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import timber.log.Timber

/**
 * This device's settings, kept as JSON. Only values that differ from the defaults are written.
 *
 * Changes apply at once and are saved behind, so a slider can change one as fast as it is dragged. No
 * one else writes the file, which would go unnoticed.
 */
@SingleIn(AppScope::class)
@Inject
class SettingsStore(private val store: DataStore<AppSettings>, scope: ApplicationScope) {
    private val latest = MutableStateFlow<AppSettings?>(null)
    private val loadLock = Mutex()

    val settings: Flow<AppSettings> = flow {
        load()
        emitAll(latest.filterNotNull())
    }

    init {
        scope.launch {
            var saved = load()
            latest.filterNotNull().collect { settings ->
                if (settings == saved) return@collect
                runSuspendCatching { store.updateData { settings } }
                    .onSuccess { saved = settings }
                    .onFailure { Timber.e(it, "Could not save the settings") }
                // The flow only keeps the last of the changes made meanwhile.
                delay(SAVE_INTERVAL_MS)
            }
        }
    }

    suspend fun current(): AppSettings = load()

    /** Applies [transform] atomically and returns the settings as they are now. */
    suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        load()
        return checkNotNull(latest.updateAndGet { transform(checkNotNull(it)).coerced() })
    }

    suspend fun updateSubtitleStyle(transform: (SubtitleStyleSettings) -> SubtitleStyleSettings): AppSettings =
        update { it.copy(subtitleStyle = transform(it.subtitleStyle)) }

    private suspend fun load(): AppSettings =
        latest.value ?: loadLock.withLock { latest.value ?: store.data.first().also { latest.value = it } }

    private companion object {
        const val SAVE_INTERVAL_MS = 250L
    }
}

internal val Context.settingsDataStore by dataStore(
    fileName = "settings.json",
    serializer = AppSettingsSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { AppSettings() },
)

private object AppSettingsSerializer : Serializer<AppSettings> {
    override val defaultValue = AppSettings()

    override suspend fun readFrom(input: InputStream): AppSettings =
        try {
            KyooJson.decodeFromString<AppSettings>(input.readBytes().decodeToString()).coerced()
        } catch (e: SerializationException) {
            throw CorruptionException("Unreadable settings", e)
        }

    override suspend fun writeTo(t: AppSettings, output: OutputStream) =
        output.write(KyooJson.encodeToString(t).encodeToByteArray())
}
