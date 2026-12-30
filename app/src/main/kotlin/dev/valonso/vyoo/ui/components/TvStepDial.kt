package dev.valonso.vyoo.ui.components

import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_ENTER
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.theme.VyooColors

/**
 * A value to change with left and right while focused, by [stepLabel] each time. With [onReset], OK
 * goes back to the normal value.
 */
@Composable
internal fun TvStepDial(
    value: String,
    stepLabel: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onStep: (direction: Int) -> Unit,
    modifier: Modifier = Modifier,
    onReset: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) VyooColors.SurfaceRaised else Color.White.copy(alpha = 0.05f))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) VyooColors.Accent else VyooColors.Border,
                shape = shape,
            )
            .then(modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KEYCODE_DPAD_LEFT -> onStep(-1)
                    KEYCODE_DPAD_RIGHT -> onStep(1)
                    KEYCODE_DPAD_CENTER, KEYCODE_ENTER -> onReset?.invoke() ?: return@onPreviewKeyEvent false
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .padding(horizontal = 14.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        StepHint(focused, canDecrease) {
            StepArrow(R.drawable.ic_chevron_left, stringResource(R.string.decrease), focused)
            StepSize("−$stepLabel")
        }
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = VyooColors.TextOnMedia,
        )
        StepHint(focused, canIncrease) {
            StepSize("+$stepLabel")
            StepArrow(R.drawable.ic_chevron_right, stringResource(R.string.increase), focused)
        }
    }
}

@Composable
private fun StepHint(focused: Boolean, possible: Boolean, content: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.alpha(
            when {
                !possible -> 0.24f
                focused -> 0.92f
                else -> 0.55f
            },
        ),
    ) {
        content()
    }
}

@Composable
private fun StepArrow(@DrawableRes icon: Int, contentDescription: String, focused: Boolean) {
    Icon(
        painterResource(icon),
        contentDescription = contentDescription,
        tint = if (focused) VyooColors.AccentHover else VyooColors.TextPrimary,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
private fun StepSize(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = VyooColors.TextSecondary,
    )
}
