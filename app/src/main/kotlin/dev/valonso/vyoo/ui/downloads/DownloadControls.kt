package dev.valonso.vyoo.ui.downloads

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors

/**
 * The download button of one movie or episode. While the download is queued or running, it opens a
 * small menu next to it, rather than a dialog, that offers to cancel.
 */
@Composable
internal fun ItemDownloadButton(
    download: DownloadEntity?,
    action: String,
    onClick: () -> Unit,
    onCancel: () -> Unit,
    size: Dp,
) {
    val status = download?.status
    val isActive = status?.isActive == true
    // Starts over closed with each download, as one that ends takes its menu with it.
    var isMenuOpen by remember(isActive) { mutableStateOf(false) }
    Box {
        DownloadProgressButton(
            description = when (status) {
                DownloadState.COMPLETED -> stringResource(R.string.remove_completed_download)
                DownloadState.FAILED -> stringResource(R.string.retry_download)
                DownloadState.QUEUED, DownloadState.PREPARING, DownloadState.DOWNLOADING -> stringResource(R.string.download_options)
                null -> action
            },
            onClick = { if (isActive) isMenuOpen = true else onClick() },
            size = size,
            active = isActive,
            completed = status == DownloadState.COMPLETED,
            progress = download?.progressFraction ?: 0f,
        )
        CancelDownloadMenu(
            expanded = isActive && isMenuOpen,
            onDismiss = { isMenuOpen = false },
            onCancel = {
                isMenuOpen = false
                onCancel()
            },
        )
    }
}

@Composable
private fun CancelDownloadMenu(expanded: Boolean, onDismiss: () -> Unit, onCancel: () -> Unit) {
    if (!LocalIsTv.current) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.cancel_download)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_remove), contentDescription = null) },
                onClick = onCancel,
            )
        }
    } else if (expanded) {
        val focus = remember { FocusRequester() }
        Popup(
            popupPositionProvider = CancelDownloadPopupPosition,
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true),
        ) {
            LaunchedEffect(Unit) {
                withFrameNanos { }
                focus.requestFocus()
            }
            AdaptiveActionButton(
                text = stringResource(R.string.cancel_download),
                icon = R.drawable.ic_remove,
                onClick = onCancel,
                modifier = Modifier.focusRequester(focus),
            )
        }
    }
}

/** Below its anchor, or above it when there is no room, and always inside the window. */
private object CancelDownloadPopupPosition : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val left = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.left
        } else {
            anchorBounds.right - popupContentSize.width
        }
        val top = if (anchorBounds.bottom + popupContentSize.height <= windowSize.height) {
            anchorBounds.bottom
        } else {
            anchorBounds.top - popupContentSize.height
        }
        return IntOffset(
            left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            top.coerceAtLeast(0),
        )
    }
}

/** A download button whose border fills with [progress] or, while that is still unknown, goes round. */
@Composable
internal fun DownloadProgressButton(
    description: String,
    onClick: () -> Unit,
    size: Dp,
    active: Boolean = false,
    completed: Boolean = false,
    progress: Float = 0f,
    batchFinished: Boolean = false,
) {
    val fraction = animateFloatAsState(
        targetValue = if (completed || batchFinished) 1f else progress.coerceIn(0f, .99f),
        label = "Download progress",
    )
    var isFocused by remember { mutableStateOf(false) }
    Box(Modifier.size(size)) {
        AdaptiveIconCircleButton(
            icon = if (completed) R.drawable.ic_download_done else R.drawable.ic_download,
            contentDescription = description,
            onClick = onClick,
            modifier = Modifier.onFocusChanged { isFocused = it.isFocused },
            size = size,
            shape = RoundedCornerShape(6.dp),
            containerColor = if (completed) {
                VyooColors.AccentContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (completed) VyooColors.AccentHover else MaterialTheme.colorScheme.onSurface,
        )
        if (active || completed || batchFinished) {
            // A focused TV button is filled with the accent color, which would hide a border of the same.
            val onAccent = LocalIsTv.current && isFocused
            DownloadBorder(
                start = if (active && progress <= 0f) loopingFraction() else null,
                fraction = fraction,
                color = if (onAccent) VyooColors.AccentText else MaterialTheme.colorScheme.primary,
                trackColor = if (onAccent) {
                    VyooColors.AccentText.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            )
        }
    }
}

@Composable
private fun loopingFraction(): State<Float> =
    rememberInfiniteTransition(label = "Pending download").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "Download border",
    )

/**
 * A border drawn up to [fraction] of the way round, from the middle of the top. Given a [start], draws
 * a short piece of it from there instead.
 */
@Composable
private fun BoxScope.DownloadBorder(start: State<Float>?, fraction: State<Float>, color: Color, trackColor: Color) {
    Spacer(
        Modifier.matchParentSize().drawWithCache {
            val style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
            val outline = borderOutline(size, inset = style.width / 2, radius = 5.dp.toPx())
            val measure = PathMeasure().apply { setPath(outline, false) }
            val highlight = Path()
            onDrawBehind {
                drawPath(outline, trackColor, style = style)
                val from = (start?.value ?: 0f) * measure.length
                val to = from + (if (start != null) .24f else fraction.value) * measure.length
                highlight.reset()
                measure.getSegment(from, to.coerceAtMost(measure.length), highlight, true)
                if (to > measure.length) measure.getSegment(0f, to - measure.length, highlight, true)
                drawPath(highlight, color, style = style)
            }
        },
    )
}

/** A rounded rectangle that starts from the middle of its top, unlike the ones [Path] can add. */
private fun borderOutline(size: Size, inset: Float, radius: Float): Path = Path().apply {
    val right = size.width - inset
    val bottom = size.height - inset
    moveTo(size.width / 2f, inset)
    lineTo(right - radius, inset)
    quadraticTo(right, inset, right, inset + radius)
    lineTo(right, bottom - radius)
    quadraticTo(right, bottom, right - radius, bottom)
    lineTo(inset + radius, bottom)
    quadraticTo(inset, bottom, inset, bottom - radius)
    lineTo(inset, inset + radius)
    quadraticTo(inset, inset, inset + radius, inset)
    close()
}

@Composable
internal fun DownloadRemovalDialog(download: DownloadEntity, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val active = download.status.isActive
    ConfirmDialog(
        title = stringResource(if (active) R.string.cancel_this_download else R.string.remove_this_download),
        description = if (active) {
            stringResource(R.string.cancel_download_description, download.title)
        } else {
            stringResource(R.string.remove_download_description, download.title)
        },
        action = stringResource(if (active) R.string.cancel_download else R.string.remove),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        dismissLabel = stringResource(if (active) R.string.keep_downloading else R.string.keep_download),
    )
}

/** Asks, the first time a download starts, to show its progress in a notification. */
@Composable
internal fun rememberDownloadNotificationRequest(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember(context, launcher) {
        {
            val prefs = context.getSharedPreferences("download_notifications", Context.MODE_PRIVATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED &&
                !prefs.getBoolean("permission_requested", false)
            ) {
                prefs.edit { putBoolean("permission_requested", true) }
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
