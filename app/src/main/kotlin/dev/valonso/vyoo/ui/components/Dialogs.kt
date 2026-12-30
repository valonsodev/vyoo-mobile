package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.runSuspendCatching

/**
 * Right-aligned modal side drawer for Android TV pickers, filters, and dialogs.
 * Always keeps safe margins from every screen edge so borders never clip off-screen.
 */
@Composable
fun TvSideSheet(
    onDismiss: () -> Unit,
    width: Dp = 380.dp,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                Modifier.matchParentSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = VyooColors.Surface,
                border = BorderStroke(1.dp, VyooColors.Border),
                modifier = Modifier
                    .padding(horizontal = 28.dp, vertical = 24.dp)
                    .width(width)
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                content()
            }
        }
    }
}

/**
 * A list under a title: a side sheet on TV, a bottom sheet on phones. It can't be closed while [busy].
 * On TV, [showCloseOnTv] false leaves the initial focus to [content] and closing to the Back button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListDialog(
    title: String,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
    showCloseOnTv: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val isTv = LocalIsTv.current
    val height = LocalWindowInfo.current.containerDpSize.height * 0.82f
    val dismiss = { if (!busy) onDismiss() }
    val body: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.fillMaxWidth().heightIn(max = height).padding(bottom = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(20.dp))
            HorizontalDivider(Modifier.padding(horizontal = 20.dp))
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false).padding(top = 8.dp),
                content = content,
            )
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
            if (!isTv || showCloseOnTv) {
                Box(Modifier.padding(start = 8.dp)) {
                    AdaptiveDialogButton(
                        stringResource(R.string.close),
                        onDismiss,
                        enabled = !busy,
                        primary = false,
                        initialFocus = true,
                    )
                }
            }
        }
    }
    if (isTv) {
        TvSideSheet(onDismiss = dismiss, width = 440.dp) {
            body(Modifier)
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            sheetGesturesEnabled = !busy,
            // The sheet would hide by itself, and not come back to show an error.
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !busy, shouldDismissOnClickOutside = !busy),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            body(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
internal fun ListDialogRow(label: String, onClick: () -> Unit, detail: String? = null, destructive: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    GroupRow(onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(label, color = if (destructive) colors.error else colors.onSurface)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** Asks before running [onConfirm]. It stays open, showing [busy] and [error], until the caller closes it. */
@Composable
internal fun ConfirmDialog(
    title: String,
    description: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
    dismissLabel: String = stringResource(R.string.cancel),
    destructive: Boolean = true,
    canDismiss: Boolean = !busy,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = canDismiss, dismissOnClickOutside = canDismiss),
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(description)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            AdaptiveDialogButton(action, onConfirm, enabled = !busy, destructive = destructive)
        },
        dismissButton = {
            AdaptiveDialogButton(dismissLabel, onDismiss, enabled = canDismiss, primary = false, initialFocus = true)
        },
    )
}

@Composable
internal fun DialogSearchField(query: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
internal fun DialogMessage(message: String) {
    Text(message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The result of [load], run again each time one of the [keys] changes. Null while it is loading. */
@Composable
internal fun <T> produceQuery(vararg keys: Any?, load: suspend () -> T): State<Result<T>?> =
    produceState<Result<T>?>(null, *keys) {
        // Don't leave the answer to the previous keys up in the meantime.
        value = null
        value = runSuspendCatching { load() }
    }
