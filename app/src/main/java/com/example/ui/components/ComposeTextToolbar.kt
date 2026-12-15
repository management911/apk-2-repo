package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.R
import com.example.util.appString
import kotlin.math.roundToInt

data class TextToolbarMenuState(
    val rect: Rect,
    val onCopyRequested: (() -> Unit)?,
    val onPasteRequested: (() -> Unit)?,
    val onCutRequested: (() -> Unit)?,
    val onSelectAllRequested: (() -> Unit)?,
)

class ComposeTextToolbar : TextToolbar {
    var menuState: TextToolbarMenuState? by mutableStateOf(null)
        private set

    override val status: TextToolbarStatus
        get() = if (menuState != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        menuState = TextToolbarMenuState(
            rect = rect,
            onCopyRequested = onCopyRequested,
            onPasteRequested = onPasteRequested,
            onCutRequested = onCutRequested,
            onSelectAllRequested = onSelectAllRequested,
        )
    }

    override fun hide() {
        menuState = null
    }
}

@Composable
fun ComposeTextToolbarPopup(toolbar: ComposeTextToolbar) {
    val state = toolbar.menuState ?: return
    val hasAnyAction = state.onCopyRequested != null ||
        state.onCutRequested != null ||
        state.onPasteRequested != null ||
        state.onSelectAllRequested != null
    if (!hasAnyAction) return

    val density = LocalDensity.current
    val verticalGapPx = with(density) { 52.dp.roundToPx() }
    val xOffset = state.rect.left.roundToInt().coerceAtLeast(16)
    val yOffset = (state.rect.top.roundToInt() - verticalGapPx).coerceAtLeast(24)

    Popup(
        offset = IntOffset(xOffset, yOffset),
        onDismissRequest = { toolbar.hide() },
        properties = PopupProperties(focusable = false),
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                state.onCutRequested?.let { onCut ->
                    TextButton(onClick = {
                        onCut()
                        toolbar.hide()
                    }) {
                        Text(appString(R.string.action_cut), style = MaterialTheme.typography.labelMedium)
                    }
                }
                state.onCopyRequested?.let { onCopy ->
                    TextButton(onClick = {
                        onCopy()
                        toolbar.hide()
                    }) {
                        Text(appString(R.string.action_copy), style = MaterialTheme.typography.labelMedium)
                    }
                }
                state.onPasteRequested?.let { onPaste ->
                    TextButton(onClick = {
                        onPaste()
                        toolbar.hide()
                    }) {
                        Text(appString(R.string.action_paste), style = MaterialTheme.typography.labelMedium)
                    }
                }
                state.onSelectAllRequested?.let { onSelectAll ->
                    TextButton(onClick = {
                        onSelectAll()
                    }) {
                        Text(appString(R.string.action_select_all), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
