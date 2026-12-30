package dev.valonso.vyoo.player

import androidx.annotation.StringRes
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.model.ChapterKind
import dev.valonso.vyoo.data.prefs.ChapterSkipBehavior

/** Decides when to skip, or offer to skip, the intros, credits and such of one video. */
internal class ChapterSkipper(private val chapters: List<ChapterInfo>) {
    private val autoSkipped = hashSetOf<Int>()
    private var dismissed: Int? = null

    sealed interface Decision {
        data object None : Decision
        data class Offer(val prompt: SkipPrompt) : Decision
        data class Skip(val prompt: SkipPrompt, val chapter: ChapterKind) : Decision
    }

    fun decide(
        positionMs: Long,
        durationMs: Long,
        hasNext: Boolean,
        behaviorFor: (ChapterKind) -> ChapterSkipBehavior,
    ): Decision {
        val index = chapters.indexOfFirst { positionMs in it }
        if (index < 0 || index == dismissed || index in autoSkipped) return Decision.None
        val chapter = chapters[index]
        val behavior = behaviorFor(chapter.kind)
        if (behavior == ChapterSkipBehavior.DISABLED) return Decision.None

        val isCredits = chapter.kind == ChapterKind.CREDITS
        // Credits running to the end of the file lead to the next episode, not to its last second.
        val endsVideo = durationMs > 0L && chapter.endMs + END_TOLERANCE_MS >= durationMs
        val advances = isCredits && hasNext && endsVideo
        val prompt = SkipPrompt(
            chapterIndex = index,
            label = if (advances) R.string.next_episode else chapter.kind.skipLabel,
            targetPositionMs = chapter.endMs,
            advancesToNextEpisode = advances,
        )

        val skipsByItself = when (behavior) {
            ChapterSkipBehavior.AUTO_SKIP -> true
            ChapterSkipBehavior.AUTO_SKIP_EXCEPT_FIRST -> chapter.firstAppearance == false
            else -> false
        }
        // Give a moment to stay for the credits before they are skipped.
        val isGracePeriod = isCredits && positionMs < chapter.startMs + CREDITS_GRACE_MS
        if (!skipsByItself || isGracePeriod) return Decision.Offer(prompt)
        autoSkipped += index
        return Decision.Skip(prompt, chapter.kind)
    }

    /** Stops offering to skip this chapter, until another one is dismissed. */
    fun dismiss(prompt: SkipPrompt) {
        dismissed = prompt.chapterIndex
    }

    private companion object {
        const val END_TOLERANCE_MS = 3_000L
        const val CREDITS_GRACE_MS = 4_000L
    }
}

@get:StringRes
private val ChapterKind.skipLabel: Int
    get() = when (this) {
        ChapterKind.INTRO -> R.string.skip_intro
        ChapterKind.RECAP -> R.string.skip_recap
        ChapterKind.CREDITS -> R.string.skip_credits
        ChapterKind.PREVIEW -> R.string.skip_preview
        ChapterKind.CONTENT -> R.string.skip_chapter
    }

/** What to say once a chapter was skipped. */
@get:StringRes
internal val ChapterKind.skippedNotice: Int
    get() = when (this) {
        ChapterKind.INTRO -> R.string.skipped_intro
        ChapterKind.RECAP -> R.string.skipped_recap
        ChapterKind.CREDITS -> R.string.skipped_credits
        ChapterKind.PREVIEW -> R.string.skipped_preview
        ChapterKind.CONTENT -> R.string.skipped_chapter
    }
