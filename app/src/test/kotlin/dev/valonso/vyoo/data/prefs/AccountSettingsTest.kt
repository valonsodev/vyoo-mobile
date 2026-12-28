package dev.valonso.vyoo.data.prefs

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountSettingsTest {
    private fun obj(raw: String): JsonObject = Json.parseToJsonElement(raw).jsonObject

    @Test
    fun appliesTheAccountsSettingsAndKeepsWhatItLacks() {
        val local = AppSettings(seekBackSeconds = 30, preferredAudioLanguage = "eng", recapSkip = ChapterSkipBehavior.DISABLED)
        val applied = AccountSettings.applyToLocal(
            obj(
                """{"audioLanguage":"jpn","subtitleLanguage":null,"preferOriginal":"never","showCollectionItems":true,
                   "chapterSkip":{"intro":"autoSkipExceptFirstAppearance","recap":"autoSkipExceptFirstAppearance","credits":3}}""",
            ),
            local,
        )
        assertEquals("jpn", applied.preferredAudioLanguage)
        assertEquals("off", applied.preferredSubtitleLanguage)
        assertEquals(false, applied.preferOriginalArtwork)
        assertEquals(true, applied.showCollectionItems)
        assertEquals(ChapterSkipBehavior.AUTO_SKIP_EXCEPT_FIRST, applied.introSkip)
        // Not offered for recaps, as in the web app, so the local value stays; so does an invalid one.
        assertEquals(ChapterSkipBehavior.DISABLED, applied.recapSkip)
        assertEquals(ChapterSkipBehavior.SHOW_BUTTON, applied.creditsSkip)
        assertEquals(30, applied.seekBackSeconds)

        val untouched = AccountSettings.applyToLocal(obj("{}"), local)
        assertEquals(local, untouched)
    }

    @Test
    fun mergesTheChangedKeysAndKeepsUnknownOnes() {
        val account = obj("""{"audioLanguage":"jpn","futureKey":1,"preferOriginal":"always","defaultDownloadQuality":"ask"}""")
        val local = AppSettings(preferredSubtitleLanguage = "eng", preferredAudioLanguage = "fre")
        assertEquals(
            obj("""{"audioLanguage":"jpn","futureKey":1,"preferOriginal":"always","defaultDownloadQuality":"ask","subtitleLanguage":"eng"}"""),
            AccountSettings.mergeIntoAccount(local, account, listOf(AccountSettings.SUBTITLE_LANGUAGE)),
        )
        // The on/off switch keeps the account's "always", and maps off to "never".
        assertEquals(
            "\"always\"",
            AccountSettings.mergeIntoAccount(local, account, listOf(AccountSettings.PREFER_ORIGINAL))["preferOriginal"].toString(),
        )
        assertEquals(
            "\"never\"",
            AccountSettings.mergeIntoAccount(local.copy(preferOriginalArtwork = false), account, listOf(AccountSettings.PREFER_ORIGINAL))["preferOriginal"].toString(),
        )
        assertEquals(
            obj("""{"subtitleLanguage":null,"chapterSkip":{"recap":"showSkipButton","intro":"autoSkip","credits":"disabled","preview":"showSkipButton"}}"""),
            AccountSettings.mergeIntoAccount(
                AppSettings(preferredSubtitleLanguage = "off", introSkip = ChapterSkipBehavior.AUTO_SKIP, creditsSkip = ChapterSkipBehavior.DISABLED),
                null,
                listOf(AccountSettings.SUBTITLE_LANGUAGE, AccountSettings.CHAPTER_SKIP),
            ),
        )
    }

    @Test
    fun syncsTheDefaultDownloadQualityWithTheAccount() {
        val applied = AccountSettings.applyToLocal(Json.parseToJsonElement("""{"defaultDownloadQuality":"480p"}""").jsonObject, AppSettings())
        assertEquals(DownloadQuality.Q480, applied.downloadQuality)
        val ask = AccountSettings.mergeIntoAccount(AppSettings(downloadQuality = DownloadQuality.ASK), null, listOf(AccountSettings.DOWNLOAD_QUALITY))
        assertEquals("\"ask\"", ask["defaultDownloadQuality"].toString())
    }

    @Test
    fun knowsWhichSharedSettingsAnEditTouched() {
        val before = AppSettings()
        assertEquals(emptySet<String>(), AccountSettings.changedKeys(before, before.copy(seekBackSeconds = 30)))
        assertEquals(
            setOf(AccountSettings.CHAPTER_SKIP, AccountSettings.SUBTITLE_LANGUAGE),
            AccountSettings.changedKeys(
                before,
                before.copy(introSkip = ChapterSkipBehavior.AUTO_SKIP, preferredSubtitleLanguage = LanguagePreference.OFF),
            ),
        )
    }
}
