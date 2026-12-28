package dev.valonso.vyoo.ui.settings

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceCodeVisualTransformationTest {
    @Test
    fun deviceCodeVisualTransformation_autoInsertsDashAndMapsOffsets() {
        val short = DeviceCodeVisualTransformation.filter(AnnotatedString("ABCD"))
        assertEquals("ABCD", short.text.text)
        assertEquals(4, short.offsetMapping.originalToTransformed(4))
        assertEquals(4, short.offsetMapping.transformedToOriginal(4))

        val partial = DeviceCodeVisualTransformation.filter(AnnotatedString("ABCDE"))
        assertEquals("ABCD-E", partial.text.text)
        assertEquals(4, partial.offsetMapping.originalToTransformed(4))
        assertEquals(6, partial.offsetMapping.originalToTransformed(5))
        assertEquals(4, partial.offsetMapping.transformedToOriginal(4))
        assertEquals(4, partial.offsetMapping.transformedToOriginal(5))
        assertEquals(5, partial.offsetMapping.transformedToOriginal(6))

        val full = DeviceCodeVisualTransformation.filter(AnnotatedString("ABCDEFGH"))
        assertEquals("ABCD-EFGH", full.text.text)
        assertEquals(9, full.offsetMapping.originalToTransformed(8))
        assertEquals(8, full.offsetMapping.transformedToOriginal(9))
    }
}
