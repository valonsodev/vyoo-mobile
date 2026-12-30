package dev.valonso.vyoo.ui.components

import android.widget.Toast
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import kotlinx.coroutines.launch

/** Opens a title at random, which [pick] asks the server for. */
@Composable
fun RandomTitleButton(pick: suspend () -> Show, onPicked: (Show) -> Unit, modifier: Modifier = Modifier, size: Dp = 42.dp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    var isPicking by remember { mutableStateOf(false) }
    AdaptiveIconCircleButton(
        icon = R.drawable.ic_casino,
        contentDescription = stringResource(R.string.random_title),
        onClick = {
            if (!isPicking) {
                isPicking = true
                scope.launch {
                    runSuspendCatching { pick() }.onSuccess(onPicked).onFailure {
                        Toast.makeText(
                            context,
                            it.userMessage(R.string.could_not_pick_a_title).resolve(resources),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                    isPicking = false
                }
            }
        },
        size = size,
        shape = RoundedCornerShape(8.dp),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}
