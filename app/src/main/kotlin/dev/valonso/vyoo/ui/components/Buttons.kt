package dev.valonso.vyoo.ui.components

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.tv.material3.Border
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.settings.icon
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.ui.theme.LocalIsTv

/** Vibrates on phones, for a [HapticFeedbackConstantsCompat] constant. Does nothing on TV. */
@Composable
fun rememberHapticAction(): (Int) -> Unit {
    val view = LocalView.current
    val isTv = LocalIsTv.current
    return remember(view, isTv) {
        { constant -> if (!isTv) ViewCompat.performHapticFeedback(view, constant) }
    }
}

/**
 * A button that says what it does. [progress] fills a line along its bottom, for one that takes up
 * something left halfway or that is about to press itself.
 */
@Composable
fun AdaptiveActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    primary: Boolean = true,
    enabled: Boolean = true,
    progress: Float? = null,
) {
    val isTv = LocalIsTv.current
    val haptic = rememberHapticAction()
    val handleClick = {
        haptic(HapticFeedbackConstants.CONTEXT_CLICK)
        onClick()
    }
    val shape = RoundedCornerShape(6.dp)
    if (isTv) {
        TvAccentButton(
            onClick = handleClick,
            shape = shape,
            containerColor = VyooColors.SurfaceRaised,
            contentColor = if (primary) VyooColors.AccentHover else VyooColors.TextPrimary,
            modifier = if (progress == null) modifier else modifier.clip(shape).progressLine(progress),
            enabled = enabled,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(19.dp))
                Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        Button(
            onClick = handleClick,
            // With a line, as tall as what takes touches: a smaller button would be centered in that, off the line.
            modifier = if (progress == null) modifier else modifier.heightIn(min = 48.dp).clip(shape).progressLine(progress),
            enabled = enabled,
            shape = shape,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            colors = if (primary) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        ) {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A line along the bottom, over the content, filled up to [fraction]. */
private fun Modifier.progressLine(fraction: Float): Modifier = drawWithContent {
    drawContent()
    val height = 4.dp.toPx()
    val topLeft = Offset(0f, size.height - height)
    drawRect(Color.Black.copy(alpha = 0.25f), topLeft, Size(size.width, height))
    drawRect(VyooColors.TextOnMedia, topLeft, Size(size.width * fraction.coerceIn(0f, 1f), height))
}

@Composable
fun AdaptiveChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes trailingIcon: Int? = null,
) {
    val isTv = LocalIsTv.current
    val haptic = rememberHapticAction()
    val handleClick = {
        haptic(HapticFeedbackConstants.CLOCK_TICK)
        onClick()
    }
    val shape = RoundedCornerShape(6.dp)
    val content = @Composable {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (isTv) 7.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected && trailingIcon == null) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(14.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            if (trailingIcon != null) {
                Icon(painterResource(trailingIcon), contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
    val chipModifier = modifier.semantics { this.selected = selected }
    if (isTv) {
        TvAccentButton(
            onClick = handleClick,
            shape = shape,
            containerColor = if (selected) VyooColors.AccentContainer else VyooColors.Surface,
            contentColor = if (selected) VyooColors.AccentHover else VyooColors.TextPrimary,
            modifier = chipModifier,
            border = Border(BorderStroke(1.dp, if (selected) VyooColors.Accent else VyooColors.Border), shape = shape),
            content = content,
        )
    } else {
        val colors = MaterialTheme.colorScheme
        Surface(
            onClick = handleClick,
            modifier = chipModifier,
            shape = shape,
            color = if (selected) colors.primaryContainer else colors.surfaceVariant,
            contentColor = if (selected) colors.primary else colors.onSurface,
            border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
            content = content,
        )
    }
}

/** An icon to press. While [loading], a spinner takes its place. */
@Composable
fun AdaptiveIconCircleButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = (size * 0.52f).coerceIn(16.dp, 22.dp),
    shape: Shape = CircleShape,
    containerColor: Color = VyooColors.SurfaceRaised.copy(alpha = 0.92f),
    contentColor: Color = VyooColors.TextOnMedia,
    loading: Boolean = false,
) {
    val haptic = rememberHapticAction()
    val handleClick = {
        haptic(HapticFeedbackConstants.CONTEXT_CLICK)
        onClick()
    }
    val content = @Composable {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(
                    color = LocalContentColor.current,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .size(iconSize)
                        .semantics { this.contentDescription = contentDescription },
                )
            } else {
                Icon(painterResource(icon), contentDescription = contentDescription, modifier = Modifier.size(iconSize))
            }
        }
    }
    if (LocalIsTv.current) {
        TvAccentButton(handleClick, shape, containerColor, contentColor, modifier.size(size), content = content)
    } else {
        Surface(
            onClick = handleClick,
            modifier = modifier.size(size),
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            content = content,
        )
    }
}

@Composable
fun AdaptiveDialogButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = true,
    destructive: Boolean = false,
    initialFocus: Boolean = false,
) {
    if (LocalIsTv.current) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(initialFocus) {
            if (initialFocus) {
                withFrameNanos { }
                runCatching { focus.requestFocus() }
            }
        }
        AdaptiveActionButton(
            text = text,
            onClick = onClick,
            enabled = enabled,
            primary = primary,
            modifier = Modifier.focusRequester(focus),
        )
    } else {
        TextButton(onClick = onClick, enabled = enabled) {
            if (destructive && enabled) Text(text, color = MaterialTheme.colorScheme.error)
            else Text(text)
        }
    }
}
