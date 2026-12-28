package dev.valonso.vyoo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.ui.components.TvAccentButton
import dev.valonso.vyoo.ui.theme.VyooColors

/** A slider for a remote control: a button at each end of a bar filled up to [fraction]. */
@Composable
internal fun TvStepSlider(
    fraction: Float,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    decreaseModifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StepButton("−", onDecrease, decreaseModifier)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(6.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        StepButton("+", onIncrease)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TvAccentButton(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        containerColor = VyooColors.SurfaceRaised,
        contentColor = VyooColors.TextPrimary,
        modifier = modifier,
    ) {
        Box(Modifier.size(width = 40.dp, height = 34.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}
