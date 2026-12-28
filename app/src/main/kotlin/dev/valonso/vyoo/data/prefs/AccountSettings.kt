package dev.valonso.vyoo.data.prefs

import dev.valonso.vyoo.data.model.ChapterKind
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * The settings Kyoo keeps on the account (`claims.settings`), shared with the web app and other
 * clients, and how they map to this app's [AppSettings].
 */
object AccountSettings {
    const val AUDIO_LANGUAGE = "audioLanguage"
    const val SUBTITLE_LANGUAGE = "subtitleLanguage"
    const val CHAPTER_SKIP = "chapterSkip"
    const val SHOW_COLLECTION_ITEMS = "showCollectionItems"
    const val PREFER_ORIGINAL = "preferOriginal"
    const val DOWNLOAD_QUALITY = "defaultDownloadQuality"

    /**
     * One shared setting. [read] applies the account's value to the local settings, or returns null
     * when it can't be parsed; [write] gives the value for the account, from its current one.
     */
    private class Synced(
        val read: (value: JsonElement, local: AppSettings) -> AppSettings?,
        val write: (local: AppSettings, current: JsonElement?) -> JsonElement,
    )

    private val synced: Map<String, Synced> = mapOf(
        AUDIO_LANGUAGE to Synced(
            read = { value, local -> value.text()?.let { local.copy(preferredAudioLanguage = it) } },
            write = { local, _ -> JsonPrimitive(local.preferredAudioLanguage) },
        ),
        SUBTITLE_LANGUAGE to Synced(
            // The account says "off" with an explicit null.
            read = { value, local ->
                val language = if (value is JsonNull) LanguagePreference.OFF else value.text()
                language?.let { local.copy(preferredSubtitleLanguage = it) }
            },
            write = { local, _ ->
                local.preferredSubtitleLanguage.takeIf { it != LanguagePreference.OFF }?.let(::JsonPrimitive) ?: JsonNull
            },
        ),
        CHAPTER_SKIP to Synced(
            read = { value, local -> (value as? JsonObject)?.let { readChapterSkip(it, local) } },
            write = { local, _ ->
                JsonObject(
                    skippableChapters.entries.associate { (name, chapter) ->
                        name to JsonPrimitive(local.skipBehaviorFor(chapter).apiValue)
                    },
                )
            },
        ),
        SHOW_COLLECTION_ITEMS to Synced(
            read = { value, local ->
                (value as? JsonPrimitive)?.booleanOrNull?.let { local.copy(showCollectionItems = it) }
            },
            write = { local, _ -> JsonPrimitive(local.showCollectionItems) },
        ),
        PREFER_ORIGINAL to Synced(
            read = { value, local ->
                when (value.text()) {
                    "always", "non-logo" -> local.copy(preferOriginalArtwork = true)
                    "never" -> local.copy(preferOriginalArtwork = false)
                    else -> null
                }
            },
            // The app has an on/off switch; keep the account's "always" when it's on.
            write = { local, current ->
                JsonPrimitive(
                    when {
                        !local.preferOriginalArtwork -> "never"
                        current?.text() == "always" -> "always"
                        else -> "non-logo"
                    },
                )
            },
        ),
        DOWNLOAD_QUALITY to Synced(
            read = { value, local -> DownloadQuality.fromApi(value.text())?.let { local.copy(downloadQuality = it) } },
            write = { local, _ -> JsonPrimitive(local.downloadQuality.apiValue) },
        ),
    )

    val KEYS: Set<String> get() = synced.keys

    private val skippableChapters = mapOf(
        "recap" to ChapterKind.RECAP,
        "intro" to ChapterKind.INTRO,
        "credits" to ChapterKind.CREDITS,
        "preview" to ChapterKind.PREVIEW,
    )

    /**
     * [local] with every setting [account] holds applied, other than those in [except]; keys it lacks
     * or can't parse are left as they are.
     */
    fun applyToLocal(account: JsonObject, local: AppSettings, except: Set<String> = emptySet()): AppSettings =
        synced.entries.filterNot { it.key in except }.fold(local) { settings, (key, setting) ->
            account[key]?.let { setting.read(it, settings) } ?: settings
        }

    /**
     * The account's settings object with [keys] replaced by [local]'s values. The server replaces
     * `claims.settings` as a whole, so every other key, including ones this app doesn't know, is kept.
     */
    fun mergeIntoAccount(local: AppSettings, account: JsonObject?, keys: Collection<String>): JsonObject {
        val current = account.orEmpty()
        return JsonObject(current + keys.associateWith { synced.getValue(it).write(local, current[it]) })
    }

    /** The shared settings that differ between [before] and [after]. */
    fun changedKeys(before: AppSettings, after: AppSettings): Set<String> =
        synced.filterValues { it.write(before, null) != it.write(after, null) }.keys

    private fun readChapterSkip(account: JsonObject, local: AppSettings): AppSettings =
        skippableChapters.entries.fold(local) { settings, (name, chapter) ->
            val behavior = ChapterSkipBehavior.optionsFor(chapter).find { it.apiValue == account[name]?.text() }
            if (behavior == null) settings else settings.withSkipBehavior(chapter, behavior)
        }

    private fun JsonElement.text(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
