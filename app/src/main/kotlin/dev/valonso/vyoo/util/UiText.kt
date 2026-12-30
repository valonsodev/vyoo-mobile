package dev.valonso.vyoo.util

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalResources

/**
 * Text for the user made where there are no resources at hand, such as in a view model. It is only put
 * into words when shown, in the language the app has then. Its arguments can be other texts.
 */
@Immutable
sealed interface UiText {
    fun resolve(resources: Resources): String

    /** Text that is the same in every language: a title, or what a server says. */
    data class Literal(val value: String) : UiText {
        override fun resolve(resources: Resources): String = value
    }

    data class Resource(@param:StringRes val id: Int, val args: List<Any>) : UiText {
        override fun resolve(resources: Resources): String =
            if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args.resolved(resources))
    }

    data class Plural(@param:PluralsRes val id: Int, val count: Int, val args: List<Any>) : UiText {
        override fun resolve(resources: Resources): String =
            resources.getQuantityString(id, count, *args.resolved(resources))
    }

    data class Joined(val parts: List<UiText>, val separator: String) : UiText {
        override fun resolve(resources: Resources): String = parts.joinToString(separator) { it.resolve(resources) }
    }
}

private fun List<Any>.resolved(resources: Resources): Array<Any> =
    map { if (it is UiText) it.resolve(resources) else it }.toTypedArray()

fun textOf(@StringRes id: Int, vararg args: Any): UiText = UiText.Resource(id, args.asList())

/** Without [args], the text is given [count]. */
fun pluralOf(@PluralsRes id: Int, count: Int, vararg args: Any): UiText =
    UiText.Plural(id, count, if (args.isEmpty()) listOf(count) else args.asList())

fun String.asText(): UiText = UiText.Literal(this)

/** These texts one after the other, or null if there are none. */
fun List<UiText>.joinText(separator: String): UiText? = when (size) {
    0 -> null
    1 -> single()
    else -> UiText.Joined(this, separator)
}

fun UiText.followedBy(other: UiText?, separator: String): UiText =
    if (other == null) this else UiText.Joined(listOf(this, other), separator)

@Composable
@ReadOnlyComposable
fun UiText.asString(): String = resolve(LocalResources.current)

/** For logs and stack traces. */
internal fun UiText.forLog(): String = (this as? UiText.Literal)?.value ?: toString()

/** A failure that can say what went wrong in the user's language. */
interface UserError {
    val text: UiText
}

class UserException(override val text: UiText, cause: Throwable? = null) :
    IllegalStateException(text.forLog(), cause), UserError

/** Like [check], with a message for the user. */
inline fun checkForUser(value: Boolean, text: () -> UiText) {
    if (!value) throw UserException(text())
}

/** What to tell the user about a failure: its own message or, without one, [fallback]. */
fun Throwable.userMessage(fallback: UiText): UiText =
    (this as? UserError)?.text ?: message?.takeIf { it.isNotBlank() }?.asText() ?: fallback

fun Throwable.userMessage(@StringRes fallback: Int): UiText = userMessage(textOf(fallback))
