package dev.valonso.vyoo.ui.settings

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Letters and digits in the code a TV shows, not counting its dash. */
internal const val DEVICE_CODE_LENGTH = 8

private const val DASH_POSITION = 4

/** Shows a code typed as `ABCDEFGH` as `ABCD-EFGH`, with the cursor stepping over the dash. */
internal object DeviceCodeVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val code = text.text.take(DEVICE_CODE_LENGTH)
        val formatted =
            if (code.length > DASH_POSITION) "${code.take(DASH_POSITION)}-${code.drop(DASH_POSITION)}" else code
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, code.length)
                return if (clamped > DASH_POSITION) clamped + 1 else clamped
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                return if (clamped > DASH_POSITION) clamped - 1 else clamped
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}
